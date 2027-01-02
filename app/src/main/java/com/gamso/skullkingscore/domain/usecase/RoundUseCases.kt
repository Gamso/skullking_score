package com.gamso.skullkingscore.domain.usecase

import com.gamso.skullkingscore.core.Bonus
import com.gamso.skullkingscore.core.DeckRules
import com.gamso.skullkingscore.core.ExpansionCard
import com.gamso.skullkingscore.core.HouseRules
import com.gamso.skullkingscore.core.ScoringMode
import com.gamso.skullkingscore.core.SeaMonster
import com.gamso.skullkingscore.domain.model.GameDetails
import com.gamso.skullkingscore.domain.model.PlayerRound
import com.gamso.skullkingscore.domain.model.Round
import com.gamso.skullkingscore.domain.model.RoundPhase
import com.gamso.skullkingscore.domain.model.Trick
import com.gamso.skullkingscore.domain.model.TrickDraft
import com.gamso.skullkingscore.domain.model.currentRoundNumber
import com.gamso.skullkingscore.domain.repository.EntryChange
import com.gamso.skullkingscore.domain.repository.GameRepository
import com.gamso.skullkingscore.domain.repository.ScoreUpdate
import com.gamso.skullkingscore.domain.repository.setDealer
import com.gamso.skullkingscore.domain.scoring.GameScoreCalculator
import com.gamso.skullkingscore.domain.scoring.PlayerTrickTotals
import com.gamso.skullkingscore.domain.scoring.TrickAggregator
import javax.inject.Inject

/** Recomputes the whole game and updates the cached scores that changed. */
class RecalculateScoresUseCase @Inject constructor(private val games: GameRepository) {
    suspend operator fun invoke(gameId: Long) {
        val details = games.getGame(gameId) ?: return
        val scored = GameScoreCalculator.calculate(details)
        val updates = scored.rounds.flatMap { round ->
            round.breakdowns
                .filter { (playerId, breakdown) -> round.details.entry(playerId)?.score != breakdown.total }
                .map { (playerId, breakdown) -> ScoreUpdate(round.round.id, playerId, breakdown.total) }
        }
        games.updateScores(updates)
    }
}

/** Number of cards suggested for the next round, based on the previous one. */
fun GameDetails.suggestedCards(): Int {
    val number = rounds.size + 1
    return DeckRules.suggestedCards(
        number,
        rounds.lastOrNull()?.round?.cardsDealt,
        game.players.size,
        game.expansionCards,
    )
}

class StartRoundUseCase @Inject constructor(private val games: GameRepository) {
    /**
     * Creates the next round (bidding in progress) and returns its identifier. If the last round is not scored
     * yet (a second tap while the first one was already starting it), no round is created and the identifier of
     * that pending round is returned instead.
     */
    suspend operator fun invoke(gameId: Long, cardsDealt: Int): Long {
        val details = checkNotNull(games.getGame(gameId)) { "Game not found" }
        details.rounds.lastOrNull()?.round?.takeIf { it.phase != RoundPhase.SCORED }?.let { return it.id }
        val number = details.rounds.size + 1
        return games.addRound(
            gameId = gameId,
            number = number,
            cardsDealt = cardsDealt.coerceIn(1, DeckRules.MAX_CARDS_PER_ROUND),
            isExtra = number > DeckRules.PLANNED_ROUNDS,
        )
    }
}

/** Identifiers of the Loots and Davy Jones captures recorded with a trick: undoing the trick cancels them. */
data class TrickEventIds(val lootIds: List<Long> = emptyList(), val captureIds: List<Long> = emptyList())

/**
 * Every entry goes through here: one write transaction holding the change and the recomputation of the
 * cached scores, so the screens never observe a half-written entry.
 */
class EditRoundUseCase @Inject constructor(
    private val games: GameRepository,
    private val recalculate: RecalculateScoresUseCase,
) {
    /** Runs [block] then recomputes the scores, in one transaction. */
    private suspend fun <R> write(gameId: Long, block: suspend () -> R): R = games.inTransaction {
        val result = block()
        recalculate(gameId)
        result
    }

    /**
     * [transform] is applied to the stored entry, inside the transaction: an increment computed from it counts
     * even if the screen has not shown the previous one yet. Returns the entry before and after the change.
     */
    suspend fun updateEntry(
        gameId: Long,
        roundId: Long,
        playerId: Long,
        transform: (PlayerRound) -> PlayerRound,
    ): EntryChange? = write(gameId) { games.updateEntry(roundId, playerId, transform) }

    suspend fun updateRound(gameId: Long, roundId: Long, transform: (Round) -> Round) =
        write(gameId) { games.updateRound(roundId, transform) }

    /**
     * Puts back a bid made during the bids (undo / redo). The number of cards may have been lowered since: the bid
     * never goes above it.
     */
    suspend fun restoreBid(gameId: Long, roundId: Long, playerId: Long, bid: Int, finalBid: Int?) =
        write<Unit>(gameId) {
            val cards = games.getGame(gameId)?.rounds?.firstOrNull { it.round.id == roundId }?.round?.cardsDealt
                ?: return@write
            games.updateEntry(roundId, playerId) {
                it.copy(bid = bid.coerceAtMost(cards), finalBid = finalBid?.coerceAtMost(cards))
            }
        }

    /**
     * Adds [step] to the number of cards of a round, during the bids, when it was wrong or the players change
     * their mind. Kept between 1 and the maximum. A bid now above the number of cards is brought back to it.
     * The step is applied to the stored value: a second tap made before the screen is refreshed still counts.
     */
    suspend fun stepCardsDealt(gameId: Long, roundId: Long, step: Int) = write(gameId) {
        games.updateRound(roundId) {
            it.copy(cardsDealt = (it.cardsDealt + step).coerceIn(1, DeckRules.MAX_CARDS_PER_ROUND))
        }
        val round = games.getGame(gameId)?.rounds?.firstOrNull { it.round.id == roundId } ?: return@write
        val cards = round.round.cardsDealt
        round.entries.filter { it.bid > cards || (it.finalBid ?: 0) > cards }.forEach { entry ->
            games.updateEntry(roundId, entry.playerId) {
                it.copy(bid = it.bid.coerceAtMost(cards), finalBid = it.finalBid?.coerceAtMost(cards))
            }
        }
    }

    /**
     * Changes the bid of a player during play, by [step] on the stored bid (fast taps all count). The bid adjusted
     * by Harry the Giant in the tricks already entered follows the new bid, the rest of the entry does not change.
     * Returns the bid before and after.
     */
    suspend fun stepBid(gameId: Long, roundId: Long, playerId: Long, step: Int): Pair<Int, Int>? = write(gameId) {
        val round = games.getGame(gameId)?.rounds?.firstOrNull { it.round.id == roundId } ?: return@write null
        val cards = round.round.cardsDealt
        val change = games.updateEntry(roundId, playerId) {
            it.withBid((it.bid + step).coerceIn(0, cards), round.tricks, cards)
        } ?: return@write null
        change.before.bid to change.after.bid
    }

    /** Sets the bid of a player during play, keeping the Harry the Giant adjustment (undo / redo). */
    suspend fun setBid(gameId: Long, roundId: Long, playerId: Long, bid: Int) = write<Unit>(gameId) {
        val round = games.getGame(gameId)?.rounds?.firstOrNull { it.round.id == roundId } ?: return@write
        games.updateEntry(roundId, playerId) { it.withBid(bid, round.tricks, round.round.cardsDealt) }
    }

    /** The entry with a new bid, adjusted by Harry the Giant in the [tricks] of the round. */
    private fun PlayerRound.withBid(bid: Int, tricks: List<Trick>, cards: Int): PlayerRound {
        val adjustment = TrickAggregator.aggregate(tricks).perPlayer[playerId]?.bidAdjustment ?: 0
        return copy(bid = bid, finalBid = adjustedBid(bid, adjustment, cards))
    }

    /** The final bid after Harry the Giant, or `null` when he changed nothing. */
    private fun adjustedBid(bid: Int, adjustment: Int, cards: Int): Int? =
        if (adjustment == 0) null else (bid + adjustment).coerceIn(0, cards)

    suspend fun setPhase(gameId: Long, roundId: Long, phase: RoundPhase) =
        updateRound(gameId, roundId) { it.copy(phase = phase) }

    /** [trickWinnerId] is `null` during play: the winner is filled in when trick [trickNumber] is entered. */
    suspend fun addLoot(
        gameId: Long,
        roundId: Long,
        lootPlayerId: Long,
        trickWinnerId: Long?,
        trickNumber: Int? = null,
    ): Long = write(gameId) { games.addLoot(roundId, lootPlayerId, trickWinnerId, trickNumber) }

    suspend fun addDavyJones(
        gameId: Long,
        roundId: Long,
        playerId: Long,
        creatures: Set<SeaMonster>,
        trickNumber: Int? = null,
    ): Long = write(gameId) { games.addDavyJones(roundId, playerId, creatures, trickNumber) }

    /**
     * Records (or corrects) a live trick, then copies into the round the tricks won, the cards
     * captured, the Rascal wager, the bid adjusted by Harry the Giant and the destroyed tricks; the results
     * screen shows them pre-filled. Everything, with the events played in the trick, is one transaction.
     *
     * The events go first: recording the trick then gives its winner to the Loots of that trick.
     *
     * @param draft the trick entered; `bidAdjustment` (-1, 0, +1) is Harry the Giant's adjustment for the winner
     * @param lootPlayerIds players who played a Loot in this trick
     * @param chests Davy Jones' Lockers opened in this trick: player and creatures
     * @return the identifiers of the events created
     */
    suspend fun recordTrick(
        gameId: Long,
        roundId: Long,
        number: Int,
        draft: TrickDraft,
        lootPlayerIds: List<Long> = emptyList(),
        chests: List<Pair<Long, Set<SeaMonster>>> = emptyList(),
    ): TrickEventIds = write(gameId) {
        val before = tricksOf(gameId, roundId)
        val ids = TrickEventIds(
            lootIds = lootPlayerIds.map { games.addLoot(roundId, it, null, number) },
            captureIds = chests.map { (playerId, creatures) ->
                games.addDavyJones(roundId, playerId, creatures, number)
            },
        )
        games.upsertTrick(roundId, number, draft)
        games.setLootWinner(roundId, number, draft.winnerId)
        syncFromTricks(gameId, roundId, before)
        ids
    }

    /**
     * Undoes [recordTrick]: cancels the events recorded with the trick, then restores the previous version of
     * the trick ([before]), or deletes it if it was new. One transaction.
     */
    suspend fun undoTrick(gameId: Long, roundId: Long, number: Int, before: TrickDraft?, events: TrickEventIds) =
        write(gameId) {
            val tricksBefore = tricksOf(gameId, roundId)
            events.lootIds.forEach { games.cancelLoot(it) }
            events.captureIds.forEach { games.cancelDavyJones(it) }
            if (before == null) {
                games.deleteTrick(roundId, number)
            } else {
                games.upsertTrick(roundId, number, before)
            }
            games.setLootWinner(roundId, number, before?.winnerId)
            syncFromTricks(gameId, roundId, tricksBefore)
        }

    /**
     * Undoes [deleteLastTrick]: records the trick again and brings back the [events] cancelled with it, under the
     * same identifiers, so that the earlier undo entries still apply to them. One transaction.
     */
    suspend fun restoreTrick(gameId: Long, roundId: Long, number: Int, draft: TrickDraft, events: TrickEventIds) =
        write<Unit>(gameId) {
            events.lootIds.forEach { games.cancelLoot(it, cancelled = false) }
            events.captureIds.forEach { games.cancelDavyJones(it, cancelled = false) }
            recordTrick(gameId, roundId, number, draft)
        }

    /** Deletes the last trick entered, and cancels the events played in it. */
    suspend fun deleteLastTrick(gameId: Long, roundId: Long) = write(gameId) {
        val round = games.getGame(gameId)?.rounds?.firstOrNull { it.round.id == roundId } ?: return@write
        val last = round.tricks.lastOrNull() ?: return@write
        round.activeLoots.filter { it.trickNumber == last.number }.forEach { games.cancelLoot(it.id) }
        round.activeCaptures.filter { it.trickNumber == last.number }.forEach { games.cancelDavyJones(it.id) }
        games.deleteTrick(roundId, last.number)
        games.setLootWinner(roundId, last.number, null)
        syncFromTricks(gameId, roundId, round.tricks)
    }

    private suspend fun tricksOf(gameId: Long, roundId: Long): List<Trick> =
        games.getGame(gameId)?.rounds?.firstOrNull { it.round.id == roundId }?.tricks.orEmpty()

    /**
     * Copies into the entries and the round what changed in the tricks since [before], and only that: the values
     * corrected by hand in the results of the round stay. The first trick of a round fills in everything. Called
     * inside the transaction of the caller.
     */
    private suspend fun syncFromTricks(gameId: Long, roundId: Long, before: List<Trick>) {
        val details = games.getGame(gameId) ?: return
        val round = details.rounds.firstOrNull { it.round.id == roundId } ?: return
        val first = before.isEmpty()
        val old = TrickAggregator.aggregate(before)
        val new = TrickAggregator.aggregate(round.tricks)

        fun <V> updated(current: V, was: V, now: V): V = if (first || was != now) now else current
        details.game.players.forEach { player ->
            val was = old.perPlayer[player.id] ?: NO_TRICK
            val now = new.perPlayer[player.id] ?: NO_TRICK
            if (!first && was == now) return@forEach
            games.updateEntry(roundId, player.id) {
                it.copy(
                    tricks = updated(it.tricks, was.tricks, now.tricks),
                    bonus = updated(it.bonus, was.bonus, now.bonus),
                    rascalWager = updated(it.rascalWager, was.rascalWager, now.rascalWager),
                    finalBid = if (first || was.bidAdjustment != now.bidAdjustment) {
                        adjustedBid(it.bid, now.bidAdjustment, round.round.cardsDealt)
                    } else {
                        it.finalBid
                    },
                )
            }
        }
        if (first || old.destroyed != new.destroyed) {
            games.updateRound(roundId) { it.copy(discardedTricks = new.destroyed) }
        }
    }

    suspend fun cancelLoot(gameId: Long, lootId: Long) = write(gameId) { games.cancelLoot(lootId) }

    suspend fun cancelDavyJones(gameId: Long, captureId: Long) = write(gameId) { games.cancelDavyJones(captureId) }

    /** "Undo the last action": reopens the last validated round to correct its results. */
    suspend fun reopenLastRound(gameId: Long): Long? {
        val last = games.getGame(gameId)?.rounds?.lastOrNull()?.round ?: return null
        if (last.phase != RoundPhase.SCORED) return null
        setPhase(gameId, last.id, RoundPhase.PLAYING)
        return last.id
    }

    private companion object {
        /** Totals of a player who won no trick. */
        val NO_TRICK = PlayerTrickTotals(0, Bonus.NONE)
    }
}

/** Changes the scoring mode of a game in progress, when the wrong one was picked or it was not changed. */
class ChangeModeUseCase @Inject constructor(
    private val games: GameRepository,
    private val recalculate: RecalculateScoresUseCase,
) {
    /**
     * Changes the mode, the rules when [rules] is given (`rulesName` `null` for the official rules) and the
     * expansion cards when [expansion] is given (empty: no expansion), then recomputes with them the scores of the
     * rounds already played. One transaction.
     */
    suspend operator fun invoke(
        gameId: Long,
        mode: ScoringMode,
        rules: HouseRules? = null,
        rulesName: String? = null,
        expansion: Set<ExpansionCard>? = null,
    ) = games.inTransaction {
        games.setMode(gameId, mode)
        games.setOptions(gameId, rules, rulesName, expansion)
        recalculate(gameId)
    }
}

/** Changes the order of the players of a game in progress, when it was wrong at the start. */
class ReorderPlayersUseCase @Inject constructor(private val games: GameRepository) {
    /**
     * Seats the players in the order of [playerIds]. The dealer of the round in progress (or of the next round)
     * stays the same player, so the game goes on from where it is: the new order applies to the rotation that
     * follows. Nothing changes if [playerIds] are not exactly the players of the game. One transaction.
     */
    suspend operator fun invoke(gameId: Long, playerIds: List<Long>) = games.inTransaction {
        val details = games.getGame(gameId) ?: return@inTransaction
        if (playerIds.size != details.game.players.size ||
            playerIds.toSet() != details.game.players.map { it.id }.toSet()
        ) {
            return@inTransaction
        }
        val current = details.currentRoundNumber()
        val dealer = details.game.dealerFor(current)
        games.reorderPlayers(gameId, playerIds)
        val reordered = games.getGame(gameId)?.game
        if (dealer != null && reordered != null) games.setDealer(reordered, current, dealer)
    }
}

/** Changes the dealer of the round in progress (or of the next one), when it was wrong: the rotation follows. */
class ChooseDealerUseCase @Inject constructor(private val games: GameRepository) {
    suspend operator fun invoke(gameId: Long, playerId: Long) = games.inTransaction {
        val details = games.getGame(gameId) ?: return@inTransaction
        val player = details.game.players.firstOrNull { it.id == playerId } ?: return@inTransaction
        games.setDealer(details.game, details.currentRoundNumber(), player)
    }
}

class FinishGameUseCase @Inject constructor(private val games: GameRepository) {
    suspend operator fun invoke(gameId: Long) = games.finishGame(gameId)
}
