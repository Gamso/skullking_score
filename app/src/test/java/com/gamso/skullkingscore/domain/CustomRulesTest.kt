package com.gamso.skullkingscore.domain

import androidx.lifecycle.SavedStateHandle
import com.gamso.skullkingscore.core.Bonus
import com.gamso.skullkingscore.core.ExpansionCard
import com.gamso.skullkingscore.core.HouseRules
import com.gamso.skullkingscore.core.RulePoint
import com.gamso.skullkingscore.core.ScoringMode
import com.gamso.skullkingscore.domain.model.Game
import com.gamso.skullkingscore.domain.model.GameDetails
import com.gamso.skullkingscore.domain.model.GameStatus
import com.gamso.skullkingscore.domain.model.Player
import com.gamso.skullkingscore.domain.model.PlayerRound
import com.gamso.skullkingscore.domain.model.Round
import com.gamso.skullkingscore.domain.model.RoundDetails
import com.gamso.skullkingscore.domain.model.RoundPhase
import com.gamso.skullkingscore.domain.repository.AppSettings
import com.gamso.skullkingscore.domain.repository.CustomRuleSet
import com.gamso.skullkingscore.domain.repository.SavedSetup
import com.gamso.skullkingscore.domain.scoring.GameScoreCalculator
import com.gamso.skullkingscore.domain.stats.RulesFilter
import com.gamso.skullkingscore.domain.stats.StatsCalculator
import com.gamso.skullkingscore.domain.stats.StatsFilter
import com.gamso.skullkingscore.domain.usecase.ChangeModeUseCase
import com.gamso.skullkingscore.domain.usecase.EditRoundUseCase
import com.gamso.skullkingscore.domain.usecase.RecalculateScoresUseCase
import com.gamso.skullkingscore.fakes.FakeGameRepository
import com.gamso.skullkingscore.fakes.FakePlayerRepository
import com.gamso.skullkingscore.fakes.FakeSettingsRepository
import com.gamso.skullkingscore.ui.feature.rules.CustomRulesViewModel
import com.gamso.skullkingscore.ui.feature.setup.SetupViewModel
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

/** Sets of custom rules: saved in the settings, copied into a game, changed during a game, filtered in the stats. */
@OptIn(ExperimentalCoroutinesApi::class)
class CustomRulesTest {

    private val ann = Player(1, "u1", "Ann", 0, 0)
    private val bob = Player(2, "u2", "Bob", 0, 0)
    private val noHalfBonus = HouseRules(setOf(RulePoint.RASCAL_GLANCING_HALF_BONUS))

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `at most three sets can be saved, and a deleted set is no longer the last choice`() {
        val settings = FakeSettingsRepository()
        val viewModel = CustomRulesViewModel(settings)
        val ids = (1..4).map { viewModel.create("Rules $it") }
        assertEquals(3, settings.settings.value.ruleSets.size)
        assertNull(ids.last())

        val first = checkNotNull(ids.first())
        viewModel.setOn(first, RulePoint.RASCAL_GLANCING_HALF_BONUS, on = false)
        viewModel.rename(first, "Office")
        val set = settings.settings.value.ruleSets.first()
        assertEquals("Office", set.name)
        assertEquals(noHalfBonus, set.rules)

        settings.update { it.copy(lastSetup = SavedSetup(ScoringMode.RASCAL, false, emptySet(), rulesId = first)) }
        viewModel.delete(first)
        assertEquals(2, settings.settings.value.ruleSets.size)
        assertNull(settings.settings.value.lastSetup?.rulesId)
    }

    @Test
    fun `a game created with a set keeps a copy of its rules`() = runTest {
        val set = CustomRuleSet("s1", "Office", noHalfBonus)
        val settings = FakeSettingsRepository(AppSettings(ruleSets = listOf(set)))
        val games = FakeGameRepository(listOf(ann, bob))
        val viewModel = SetupViewModel(SavedStateHandle(), FakePlayerRepository(listOf(ann, bob)), games, settings)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        listOf(ann, bob).forEach(viewModel::addPlayer)
        viewModel.setRules("s1")

        var gameId = 0L
        viewModel.start { gameId = it }

        val game = assertNotNull(games.getGame(gameId)).game
        assertEquals(noHalfBonus, game.rules)
        assertEquals("Office", game.rulesName)
        assertEquals("s1", settings.settings.value.lastSetup?.rulesId)
        // Editing the set later does not change the game.
        settings.update { it.copy(ruleSets = listOf(set.copy(rules = HouseRules.OFFICIAL))) }
        assertEquals(noHalfBonus, assertNotNull(games.getGame(gameId)).game.rules)
    }

    @Test
    fun `the rules of a game in progress can be changed, and its scores are recomputed`() = runBlocking {
        val repo = FakeGameRepository(listOf(ann, bob))
        val recalculate = RecalculateScoresUseCase(repo)
        val edit = EditRoundUseCase(repo, recalculate)
        val gameId = repo.createGame(listOf(ann.id, bob.id), ScoringMode.RASCAL, emptySet())
        val roundId = repo.addRound(gameId, 1, 4, false)
        // Ann misses by one with two pirates captured: a glancing blow, 5 x 4 and half of 60.
        edit.updateEntry(gameId, roundId, ann.id) {
            it.copy(bid = 2, tricks = 1, bonus = Bonus(piratesBySkullKing = 2))
        }
        edit.setPhase(gameId, roundId, RoundPhase.SCORED)
        fun annScore() = assertNotNull(runBlocking { repo.getGame(gameId) }).rounds.single().entry(ann.id)!!.score
        assertEquals(50.0, annScore())

        ChangeModeUseCase(repo, recalculate)(gameId, ScoringMode.RASCAL, noHalfBonus, "Office")
        assertEquals(20.0, annScore())
        assertEquals("Office", assertNotNull(repo.getGame(gameId)).game.rulesName)

        // Back to the official rules: no name kept.
        ChangeModeUseCase(repo, recalculate)(gameId, ScoringMode.RASCAL, HouseRules.OFFICIAL, "Office")
        assertEquals(50.0, annScore())
        assertNull(assertNotNull(repo.getGame(gameId)).game.rulesName)
    }

    private fun finished(id: Long, rules: HouseRules): GameDetails {
        val game = Game(
            id, "g$id", id, null, ScoringMode.RASCAL, emptySet(), GameStatus.FINISHED, listOf(ann, bob),
            rules = rules, rulesName = "Office".takeUnless { rules.isOfficial },
        )
        val roundId = id * 10
        val entries = listOf(
            PlayerRound(roundId, ann.id, 2, null, 1, false, 0, Bonus(piratesBySkullKing = 2), 0.0),
            PlayerRound(roundId, bob.id, 0, null, 0, false, 0, Bonus.NONE, 0.0),
        )
        return GameDetails(
            game,
            listOf(
                RoundDetails(Round(roundId, id, 1, 4, false, 0, RoundPhase.SCORED), entries, emptyList(), emptyList()),
            ),
        )
    }

    @Test
    fun `the statistics filter the games by rules and say when their points mix rules`() {
        val all = listOf(finished(1, HouseRules.OFFICIAL), finished(2, noHalfBonus))
        val mixed = StatsCalculator.select(all, StatsFilter(mode = ScoringMode.RASCAL))
        assertEquals(2, mixed.size)
        assertTrue(StatsCalculator.mixesRules(mixed))

        val official = StatsCalculator.select(all, StatsFilter(mode = ScoringMode.RASCAL, rules = RulesFilter.OFFICIAL))
        assertEquals(listOf(1L), official.map { it.game.id })
        assertFalse(StatsCalculator.mixesRules(official))
        val custom = StatsCalculator.select(all, StatsFilter(mode = ScoringMode.RASCAL, rules = RulesFilter.CUSTOM))
        assertEquals(listOf(2L), custom.map { it.game.id })
        // Each game is scored with its own rules.
        assertEquals(50.0, GameScoreCalculator.calculate(all[0]).totals[ann.id])
        assertEquals(20.0, GameScoreCalculator.calculate(all[1]).totals[ann.id])
    }

    @Test
    fun `a set brings its expansion to the game setup`() = runTest {
        val withSevens = CustomRuleSet("s1", "Sevens", HouseRules.OFFICIAL, expansion = setOf(ExpansionCard.SEVENS))
        val without = CustomRuleSet("s2", "Base", HouseRules.OFFICIAL)
        val settings = FakeSettingsRepository(AppSettings(ruleSets = listOf(withSevens, without)))
        val games = FakeGameRepository(listOf(ann, bob))
        val viewModel = SetupViewModel(SavedStateHandle(), FakePlayerRepository(listOf(ann, bob)), games, settings)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }

        viewModel.setRules("s1")
        assertTrue(viewModel.state.value.expansionEnabled)
        assertEquals(setOf(ExpansionCard.SEVENS), viewModel.state.value.chosenCards)

        viewModel.setRules("s2")
        assertFalse(viewModel.state.value.expansionEnabled)
    }

    @Test
    fun `the expansion of a set is turned on with all its cards, and saved`() {
        val settings = FakeSettingsRepository()
        val viewModel = CustomRulesViewModel(settings)
        val id = checkNotNull(viewModel.create("Rules"))
        viewModel.setExpansionOn(id, on = true)
        viewModel.setCard(id, ExpansionCard.SEVENS, on = false)
        val expected = ExpansionCard.entries.toSet() - ExpansionCard.SEVENS
        assertEquals(expected, settings.settings.value.ruleSets.single().expansion)
        viewModel.setExpansionOn(id, on = false)
        assertTrue(settings.settings.value.ruleSets.single().expansion.isEmpty())
    }
}
