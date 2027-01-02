package com.gamso.skullkingscore.domain

import com.gamso.skullkingscore.core.Bonus
import com.gamso.skullkingscore.core.BonusType
import com.gamso.skullkingscore.core.ScoringMode
import com.gamso.skullkingscore.domain.model.RoundPhase
import com.gamso.skullkingscore.domain.stats.CaptureStats
import com.gamso.skullkingscore.domain.stats.CardStatsCalculator
import com.gamso.skullkingscore.domain.stats.StatsCalculator
import com.gamso.skullkingscore.domain.stats.StatsFilter
import com.gamso.skullkingscore.fakes.FakeGameRepository
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.Test

/** Rascal scoring: a bid missed by one keeps half of the bonuses, in the score and in the statistics alike. */
class RascalBonusStatsTest {

    @Test
    fun theHalfBonusOfABidMissedByOneIsCounted() = runBlocking {
        val repo = FakeGameRepository()
        val ann = repo.addPlayer("Ann")
        val bob = repo.addPlayer("Bob")
        val gameId = repo.createGame(listOf(ann, bob), ScoringMode.RASCAL, emptySet())
        val roundId = repo.addRound(gameId, 1, 3, false)
        repo.updateEntry(roundId, ann) { it.copy(bid = 1, tricks = 2, bonus = Bonus(black14 = 1)) }
        repo.updateRound(roundId) { it.copy(phase = RoundPhase.SCORED) }
        repo.finishGame(gameId)

        val scored = StatsCalculator.select(repo.getAllGames(), StatsFilter(ScoringMode.RASCAL))
        val stats = StatsCalculator.computeFrom(scored).single { it.player.id == ann }
        val cards = CardStatsCalculator.compute(scored)

        assertEquals(10.0, stats.bonusPoints[BonusType.BLACK_14])
        assertEquals(CaptureStats(1, 10.0), cards.captures[BonusType.BLACK_14])
        assertEquals(10.0, cards.bonusPoints)
    }
}
