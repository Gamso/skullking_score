package com.gamso.skullkingscore.domain

import com.gamso.skullkingscore.core.Bonus
import com.gamso.skullkingscore.core.ScoringMode
import com.gamso.skullkingscore.domain.model.PlayerRound
import com.gamso.skullkingscore.domain.model.RoundPhase
import com.gamso.skullkingscore.domain.model.TrickDraft
import com.gamso.skullkingscore.domain.usecase.EditRoundUseCase
import com.gamso.skullkingscore.domain.usecase.RecalculateScoresUseCase
import com.gamso.skullkingscore.fakes.FakeGameRepository
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Test

/** Results corrected by hand in a round entered trick by trick: the other changes of the round keep them. */
class ManualCorrectionTest {

    private val repo = FakeGameRepository()
    private val edit = EditRoundUseCase(repo, RecalculateScoresUseCase(repo))
    private val ann = repo.addPlayer("Ann")
    private val bob = repo.addPlayer("Bob")
    private val gameId = runBlocking { repo.createGame(listOf(ann, bob), ScoringMode.CLASSIC, emptySet()) }
    private val roundId = runBlocking { repo.addRound(gameId, 1, 3, false) }
    private val corrected = Bonus(black14 = 1)

    private fun entry(playerId: Long): PlayerRound =
        assertNotNull(runBlocking { repo.getGame(gameId) }?.rounds?.single()?.entry(playerId))

    /** Ann wins the tricks 1 and 3, Bob the trick 2, then Ann's results are corrected by hand. */
    @Before
    fun setUp() = runBlocking {
        listOf(ann, bob, ann).forEachIndexed { index, winner ->
            edit.recordTrick(gameId, roundId, index + 1, TrickDraft(winnerId = winner))
        }
        edit.setPhase(gameId, roundId, RoundPhase.SCORED)
        edit.updateEntry(gameId, roundId, ann) { it.copy(tricks = 1, bonus = corrected, rascalWager = 10) }
        Unit
    }

    private fun assertCorrectionKept() {
        assertEquals(1, entry(ann).tricks)
        assertEquals(corrected, entry(ann).bonus)
        assertEquals(10, entry(ann).rascalWager)
    }

    @Test
    fun `changing a bid keeps the corrections of every player`() = runBlocking {
        edit.stepBid(gameId, roundId, bob, 1)
        edit.stepBid(gameId, roundId, ann, 1)

        assertEquals(1, entry(bob).bid)
        assertEquals(1, entry(ann).bid)
        assertCorrectionKept()
    }

    @Test
    fun `changing the Harry the Giant adjustment only changes the final bid`() = runBlocking {
        edit.recordTrick(gameId, roundId, 1, TrickDraft(winnerId = ann, bidAdjustment = 1))

        assertEquals(1, entry(ann).finalBid)
        assertCorrectionKept()
    }

    @Test
    fun `correcting a trick updates what it changes and nothing else`() = runBlocking {
        edit.recordTrick(gameId, roundId, 2, TrickDraft(winnerId = bob, bonus = Bonus(colored14 = 1)))

        assertEquals(Bonus(colored14 = 1), entry(bob).bonus)
        assertCorrectionKept()

        // Ann loses the trick 3: her tricks are counted again, her other corrections stay.
        edit.recordTrick(gameId, roundId, 3, TrickDraft(winnerId = bob))

        assertEquals(2, entry(bob).tricks)
        assertEquals(1, entry(ann).tricks)
        assertEquals(corrected, entry(ann).bonus)
    }
}
