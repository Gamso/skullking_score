package com.gamso.skullkingscore.ui.feature.scoreboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gamso.skullkingscore.R
import com.gamso.skullkingscore.core.ExpansionCard
import com.gamso.skullkingscore.core.HouseRules
import com.gamso.skullkingscore.core.ScoringMode
import com.gamso.skullkingscore.domain.model.Game
import com.gamso.skullkingscore.domain.repository.CustomRuleSet
import com.gamso.skullkingscore.domain.repository.SettingsRepository
import com.gamso.skullkingscore.domain.usecase.ChangeModeUseCase
import com.gamso.skullkingscore.ui.components.SectionTitle
import com.gamso.skullkingscore.ui.descriptionRes
import com.gamso.skullkingscore.ui.labelRes
import com.gamso.skullkingscore.ui.navigation.Routes
import com.gamso.skullkingscore.ui.rulesSummary
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.launch

@HiltViewModel
class ChangeModeViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val changeMode: ChangeModeUseCase,
    settings: SettingsRepository,
) : ViewModel() {

    private val gameId: Long = checkNotNull(savedStateHandle.get<Long>(Routes.ARG_GAME_ID))

    /** The sets of custom rules saved in the settings. */
    val ruleSets: List<CustomRuleSet> = settings.settings.value.ruleSets

    /** [rules] `null` keeps the rules of the game, [expansion] `null` keeps its expansion. */
    fun change(mode: ScoringMode, rules: CustomRuleSet?, official: Boolean, expansion: Set<ExpansionCard>?) {
        viewModelScope.launch {
            when {
                official -> changeMode(gameId, mode, HouseRules.OFFICIAL, null, expansion)
                rules != null -> changeMode(gameId, mode, rules.rules, rules.name, expansion)
                else -> changeMode(gameId, mode, expansion = expansion)
            }
        }
    }
}

private const val KEEP = "keep"
private const val OFFICIAL = "official"

/**
 * Changes the scoring mode and the rules of the game in progress, when the wrong ones were picked at the start. The
 * scores of the rounds already played are recomputed with them. A game with custom rules can keep its copy of them.
 */
@Composable
fun ChangeModeDialog(game: Game, onDismiss: () -> Unit, viewModel: ChangeModeViewModel = hiltViewModel()) {
    var selected by rememberSaveable { mutableStateOf(game.mode) }
    // KEEP, OFFICIAL or the id of a saved set.
    val initial = if (game.rules.isOfficial) OFFICIAL else KEEP
    var rules by rememberSaveable { mutableStateOf(initial) }
    // The expansion, on or off. Turned on, it plays with the cards of the game, or all those available for the
    // number of players when the game had none.
    var expansionOn by rememberSaveable { mutableStateOf(game.expansionCards.isNotEmpty()) }
    val expansion = when {
        !expansionOn -> emptySet()
        game.expansionCards.isNotEmpty() -> game.expansionCards
        else -> ExpansionCard.entries.filter { it.availableFor(game.players.size) }.toSet()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.mode_change_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    stringResource(R.string.mode_change_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ScoringMode.entries.forEach { mode ->
                    Choice(
                        title = stringResource(mode.labelRes()),
                        summary = stringResource(mode.descriptionRes()),
                        selected = selected == mode,
                        onClick = { selected = mode },
                    )
                }
                SectionTitle(stringResource(R.string.setup_rules))
                if (!game.rules.isOfficial) {
                    Choice(
                        title = stringResource(R.string.mode_change_keep_rules, game.rulesName.orEmpty()),
                        summary = rulesSummary(game.rules, selected),
                        selected = rules == KEEP,
                        onClick = { rules = KEEP },
                    )
                }
                Choice(
                    title = stringResource(R.string.rules_official),
                    summary = null,
                    selected = rules == OFFICIAL,
                    onClick = { rules = OFFICIAL },
                )
                viewModel.ruleSets.forEach { set ->
                    Choice(
                        title = set.name,
                        summary = rulesSummary(set.rules, selected),
                        selected = rules == set.id,
                        onClick = { rules = set.id },
                    )
                }
                SectionTitle(stringResource(R.string.setup_expansion))
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { expansionOn = !expansionOn },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.setup_expansion_switch),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Switch(checked = expansionOn, onCheckedChange = { expansionOn = it })
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    viewModel.change(
                        mode = selected,
                        rules = viewModel.ruleSets.firstOrNull { it.id == rules },
                        official = rules == OFFICIAL && !game.rules.isOfficial,
                        expansion = expansion.takeIf { it != game.expansionCards },
                    )
                    onDismiss()
                },
                enabled = selected != game.mode || rules != initial || expansion != game.expansionCards,
            ) { Text(stringResource(R.string.mode_change_confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun Choice(title: String, summary: String?, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall)
            summary?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
