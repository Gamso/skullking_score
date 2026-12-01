package com.gamso.skullkingscore.domain

import com.gamso.skullkingscore.core.ScoringMode
import com.gamso.skullkingscore.domain.model.RoundPhase
import com.gamso.skullkingscore.domain.usecase.ChooseDealerUseCase
import com.gamso.skullkingscore.fakes.FakeGameRepository
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlinx.coroutines.runBlocking
import org.junit.Test

/** The dealer can be fixed during a game: the round in progress gets it, and the rotation follows. */
class ChooseDealerUseCaseTest {

    private val repo = FakeGameRepository()
    private val choose = ChooseDealerUseCase(repo)
    private val ann = repo.addPlayer("Ann")
    private val bob = repo.addPlayer("Bob")
    private val cid = repo.addPlayer("Cid")
    private val gameId = runBlocking { repo.createGame(listOf(ann, bob, cid), ScoringMode.CLASSIC, emptySet()) }

    private fun game() = assertNotNull(runBlocking { repo.getGame(gameId) }).game

    @Test
    fun `the round in progress gets the dealer chosen, and the next round the next player`() = runBlocking {
        val first = repo.addRound(gameId, 1, 1, false)
        repo.updateRound(first) { it.copy(phase = RoundPhase.SCORED) }
        repo.addRound(gameId, 2, 2, false)

        choose(gameId, cid)

        assertEquals(cid, game().dealerFor(2)?.id)
        assertEquals(ann, game().dealerFor(3)?.id)
    }

    @Test
    fun `between two rounds, the next round gets the dealer chosen`() = runBlocking {
        val first = repo.addRound(gameId, 1, 1, false)
        repo.updateRound(first) { it.copy(phase = RoundPhase.SCORED) }

        choose(gameId, bob)

        assertEquals(bob, game().dealerFor(2)?.id)
    }
}
