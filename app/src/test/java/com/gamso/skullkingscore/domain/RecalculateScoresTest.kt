package com.gamso.skullkingscore.domain

import com.gamso.skullkingscore.core.ScoringMode
import com.gamso.skullkingscore.domain.repository.ScoreUpdate
import com.gamso.skullkingscore.domain.usecase.EditRoundUseCase
import com.gamso.skullkingscore.domain.usecase.RecalculateScoresUseCase
import com.gamso.skullkingscore.fakes.FakeGameRepository
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Test

/** The whole game is recomputed after each entry, but only the scores that changed are written. */
class RecalculateScoresTest {

    private val repo = FakeGameRepository()
    private val recalculate = RecalculateScoresUseCase(repo)
    private val edit = EditRoundUseCase(repo, recalculate)
    private val ann = repo.addPlayer("Ann")
    private val bob = repo.addPlayer("Bob")

    @Test
    fun onlyTheScoresThatChangedAreWritten() = runBlocking {
        val gameId = repo.createGame(listOf(ann, bob), ScoringMode.CLASSIC, emptySet())
        val first = repo.addRound(gameId, 1, 1, false)
        recalculate(gameId)
        // Both bid 0 and won nothing: +10 each.
        assertEquals(setOf(ann, bob), repo.lastScoreUpdates.map { it.playerId }.toSet())

        val second = repo.addRound(gameId, 2, 2, false)
        recalculate(gameId)
        assertEquals(setOf(second), repo.lastScoreUpdates.map { it.roundId }.toSet())

        // Ann takes a trick on a bid of 0 in the first round: her score alone changes.
        edit.updateEntry(gameId, first, ann) { it.copy(tricks = 1) }
        assertEquals(listOf(ScoreUpdate(first, ann, -10.0)), repo.lastScoreUpdates)

        recalculate(gameId)
        assertTrue(repo.lastScoreUpdates.isEmpty())
    }
}
