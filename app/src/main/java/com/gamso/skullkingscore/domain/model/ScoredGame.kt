package com.gamso.skullkingscore.domain.model

import com.gamso.skullkingscore.core.ScoreBreakdown
import com.gamso.skullkingscore.core.ScoringMode

data class ScoredRound(
    val details: RoundDetails,
    /** Calculation detail per player (computed even for a round in progress, for the live preview). */
    val breakdowns: Map<Long, ScoreBreakdown>,
    /** Cumulative total after this round; unchanged for an unfinished round. */
    val cumulative: Map<Long, Double>,
) {
    val round: Round get() = details.round
    val isScored: Boolean get() = round.phase == RoundPhase.SCORED
}

data class RankedPlayer(val player: Player, val total: Double, val rank: Int)

data class ScoredGame(
    val details: GameDetails,
    val mode: ScoringMode,
    val rounds: List<ScoredRound>,
    val totals: Map<Long, Double>,
) {
    val game: Game get() = details.game

    /** Ranking by descending total; ties share the same rank. */
    val ranking: List<RankedPlayer>
        get() = rank(game.players, totals)

    /** Rank of each player after every scored round, in order: the ranking curve. Ties share the same rank. */
    val rankHistory: List<Map<Long, Int>>
        get() = rounds.filter { it.isScored }.map { round ->
            rank(game.players, round.cumulative).associate { it.player.id to it.rank }
        }

    fun round(roundId: Long): ScoredRound? = rounds.firstOrNull { it.round.id == roundId }
}

private fun rank(players: List<Player>, totals: Map<Long, Double>): List<RankedPlayer> {
    val sorted = players.sortedByDescending { totals[it.id] ?: 0.0 }
    var rank = 0
    var previous: Double? = null
    return sorted.mapIndexed { index, player ->
        val total = totals[player.id] ?: 0.0
        if (total != previous) rank = index + 1
        previous = total
        RankedPlayer(player, total, rank)
    }
}
