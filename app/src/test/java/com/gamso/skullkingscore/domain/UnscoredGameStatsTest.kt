package com.gamso.skullkingscore.domain

import com.gamso.skullkingscore.core.ScoringMode
import com.gamso.skullkingscore.domain.model.RoundPhase
import com.gamso.skullkingscore.domain.stats.StatsCalculator
import com.gamso.skullkingscore.domain.stats.StatsFilter
import com.gamso.skullkingscore.fakes.FakeGameRepository
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Test

/** A game finished before its first scored round has no winner: the statistics leave it out. */
class UnscoredGameStatsTest {

    private val repo = FakeGameRepository()
    private val seats = listOf(repo.addPlayer("Ann"), repo.addPlayer("Bob"))

    private suspend fun finishedGame(phase: RoundPhase?) {
        val gameId = repo.createGame(seats, ScoringMode.CLASSIC, emptySet())
        if (phase != null) {
            val roundId = repo.addRound(gameId, 1, 1, false)
            repo.updateRound(roundId) { it.copy(phase = phase) }
        }
        repo.finishGame(gameId)
    }

    @Test
    fun gamesWithoutAScoredRoundAreLeftOut() = runBlocking {
        finishedGame(null)
        finishedGame(RoundPhase.BIDDING)
        finishedGame(RoundPhase.PLAYING)

        assertTrue(StatsCalculator.compute(repo.getAllGames(), StatsFilter()).isEmpty())
    }

    @Test
    fun aGameWithAScoredRoundStillCounts() = runBlocking {
        finishedGame(RoundPhase.BIDDING)
        finishedGame(RoundPhase.SCORED)

        val stats = StatsCalculator.compute(repo.getAllGames(), StatsFilter())

        assertEquals(listOf(1, 1), stats.map { it.gamesPlayed })
    }
}
