package com.gamso.skullkingscore.ui.feature.rules

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.gamso.skullkingscore.R
import com.gamso.skullkingscore.core.ExpansionCard
import com.gamso.skullkingscore.core.HouseRules
import com.gamso.skullkingscore.core.RuleGroup
import com.gamso.skullkingscore.core.RulePoint
import com.gamso.skullkingscore.domain.repository.CustomRuleSet
import com.gamso.skullkingscore.domain.repository.SettingsRepository
import com.gamso.skullkingscore.ui.components.ExpansionChoice
import com.gamso.skullkingscore.ui.components.SkullScaffold
import com.gamso.skullkingscore.ui.ruleLabel
import com.gamso.skullkingscore.ui.rulesSummary
import com.gamso.skullkingscore.ui.titleRes
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** The sets of custom rules saved on the phone. Every change is saved at once. */
@HiltViewModel
class CustomRulesViewModel @Inject constructor(private val settings: SettingsRepository) : ViewModel() {

    val sets: StateFlow<List<CustomRuleSet>> = settings.settings.map { it.ruleSets }
        .stateIn(viewModelScope, SharingStarted.Eagerly, settings.settings.value.ruleSets)

    /** Creates a set with the official rules (every point checked) and returns its id, or null when full. */
    fun create(name: String): String? {
        if (sets.value.size >= CustomRuleSet.MAX) return null
        val set = CustomRuleSet(UUID.randomUUID().toString(), name, HouseRules.OFFICIAL)
        settings.update { it.copy(ruleSets = it.ruleSets + set) }
        return set.id
    }

    fun rename(id: String, name: String) = change(id) { it.copy(name = name) }

    /** Checks or unchecks [point]: unchecked, the official rule point no longer applies. */
    fun setOn(id: String, point: RulePoint, on: Boolean) = change(id) {
        val disabled = if (on) it.rules.disabled - point else it.rules.disabled + point
        it.copy(rules = HouseRules(disabled))
    }

    /** Turns the expansion of the set on (all its cards the first time) or off. */
    fun setExpansionOn(id: String, on: Boolean) = change(id) {
        it.copy(expansion = if (on) ExpansionCard.entries.toSet() else emptySet())
    }

    fun setCard(id: String, card: ExpansionCard, on: Boolean) = change(id) {
        val cards = if (on) it.expansion + card else it.expansion - card
        // The last card turned off turns the expansion off: a set says on or off, with at least one card when on.
        it.copy(expansion = cards)
    }

    /** The games already played with it keep their copy of the rules. */
    fun delete(id: String) = settings.update { current ->
        current.copy(
            ruleSets = current.ruleSets.filter { it.id != id },
            lastSetup = current.lastSetup?.let { if (it.rulesId == id) it.copy(rulesId = null) else it },
        )
    }

    private fun change(id: String, transform: (CustomRuleSet) -> CustomRuleSet) = settings.update { current ->
        current.copy(ruleSets = current.ruleSets.map { if (it.id == id) transform(it) else it })
    }
}

/** Settings → custom rules: the list of the sets, and the editor of one set. */
@Composable
fun CustomRulesScreen(onBack: () -> Unit, viewModel: CustomRulesViewModel = hiltViewModel()) {
    val sets by viewModel.sets.collectAsStateWithLifecycle()
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    val current = sets.firstOrNull { it.id == editing }
    if (current == null) {
        RuleSetList(
            sets = sets,
            onBack = onBack,
            onOpen = { editing = it.id },
            onCreate = { name -> viewModel.create(name)?.let { editing = it } },
            onDelete = { viewModel.delete(it.id) },
        )
    } else {
        BackHandler { editing = null }
        RuleSetEditor(current, viewModel, onBack = { editing = null })
    }
}

@Composable
private fun RuleSetList(
    sets: List<CustomRuleSet>,
    onBack: () -> Unit,
    onOpen: (CustomRuleSet) -> Unit,
    onCreate: (String) -> Unit,
    onDelete: (CustomRuleSet) -> Unit,
) {
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    // The first number no set uses yet: "My rules 3" is not given twice after a deletion.
    val names = sets.map { it.name }.toSet()
    val defaultNames = (1..CustomRuleSet.MAX + 1).map { stringResource(R.string.rules_default_name, it) }
    val newName = defaultNames.first { it !in names }
    SkullScaffold(title = stringResource(R.string.rules_title), onBack = onBack) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Text(
                    stringResource(R.string.rules_intro, CustomRuleSet.MAX),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(sets, key = { it.id }) { set ->
                Card(modifier = Modifier.fillMaxWidth().clickable { onOpen(set) }) {
                    Row(
                        modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(vertical = 8.dp)) {
                            Text(set.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                rulesSummary(set.rules),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                expansionSummary(set),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { deleting = set.id }) {
                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.rules_delete))
                        }
                    }
                }
            }
            if (sets.size < CustomRuleSet.MAX) {
                item {
                    OutlinedButton(onClick = { onCreate(newName) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Text(stringResource(R.string.rules_new), modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
    }
    sets.firstOrNull { it.id == deleting }?.let { set ->
        ConfirmDeleteDialog(
            set = set,
            onConfirm = {
                deleting = null
                onDelete(set)
            },
            onDismiss = { deleting = null },
        )
    }
}

/** Deleting a set never changes the games already played with it: the dialog says so. */
@Composable
private fun ConfirmDeleteDialog(set: CustomRuleSet, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rules_delete_title, set.name)) },
        text = { Text(stringResource(R.string.rules_delete_message)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.rules_delete)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/**
 * One set: its name, then every official rule point grouped by rules, each with a checkbox. A point that depends
 * on another is indented, and greyed while that one is unchecked: two choices never contradict each other.
 */
@Composable
private fun RuleSetEditor(set: CustomRuleSet, viewModel: CustomRulesViewModel, onBack: () -> Unit) {
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    // Three tabs: the rules of the modes, of the special cards, then the capture bonuses (the longest list).
    var tab by rememberSaveable { mutableIntStateOf(0) }
    SkullScaffold(
        title = set.name.ifBlank { stringResource(R.string.rules_title) },
        onBack = onBack,
        actions = {
            IconButton(onClick = { confirmDelete = true }) {
                Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.rules_delete))
            }
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)) {
                OutlinedTextField(
                    value = set.name,
                    onValueChange = { viewModel.rename(set.id, it.take(MAX_NAME_LENGTH)) },
                    label = { Text(stringResource(R.string.rules_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    stringResource(R.string.rules_editor_hint),
                    modifier = Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // Scrollable: four tabs, each title on one line.
            PrimaryScrollableTabRow(selectedTabIndex = tab, edgePadding = 8.dp) {
                EDITOR_TABS.forEachIndexed { index, groups ->
                    // The number of points off in the tab, to see at a glance where the set differs.
                    val off = RulePoint.entries.count { it.group in groups && !set.rules.isOn(it) }
                    val title = stringResource(EDITOR_TAB_TITLES[index])
                    Tab(
                        selected = tab == index,
                        onClick = { tab = index },
                        text = { Text(if (off > 0) "$title ($off)" else title) },
                    )
                }
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // The expansion tab: the switch and the cards, as in the game setup.
                if (EDITOR_TABS[tab].isEmpty()) {
                    item {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                ExpansionChoice(
                                    enabled = set.expansion.isNotEmpty(),
                                    cards = set.expansion,
                                    onEnabled = { viewModel.setExpansionOn(set.id, it) },
                                    onCard = { card, on -> viewModel.setCard(set.id, card, on) },
                                )
                                Text(
                                    stringResource(R.string.rules_expansion_hint),
                                    modifier = Modifier.padding(top = 8.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                // One card per rule: the sections stand apart. The captures tab is one rule, its title would repeat
                // the tab.
                items(EDITOR_TABS[tab], key = { it.name }) { group ->
                    RuleGroupCard(
                        title = stringResource(group.titleRes()).takeIf { EDITOR_TABS[tab].size > 1 },
                        points = RulePoint.entries.filter { it.group == group },
                        rules = set.rules,
                        onChange = { point, on -> viewModel.setOn(set.id, point, on) },
                    )
                }
            }
        }
    }
    if (confirmDelete) {
        ConfirmDeleteDialog(
            set = set,
            onConfirm = {
                confirmDelete = false
                onBack()
                viewModel.delete(set.id)
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun RuleGroupCard(
    title: String?,
    points: List<RulePoint>,
    rules: HouseRules,
    onChange: (RulePoint, Boolean) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            title?.let {
                Text(
                    it,
                    modifier = Modifier.padding(top = 4.dp, bottom = 4.dp),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            points.forEachIndexed { index, point ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                RulePointRow(point, rules, onChange = { onChange(point, it) })
            }
        }
    }
}

@Composable
private fun RulePointRow(point: RulePoint, rules: HouseRules, onChange: (Boolean) -> Unit) {
    // Off only when the point itself is off: a point under one that is off keeps its switch, greyed.
    val checked = point !in rules.disabled
    val enabled = point.parent?.let { rules.isOn(it) } ?: true
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onChange(!checked) }
            .padding(start = if (point.parent != null) INDENT.dp else 0.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            ruleLabel(point),
            modifier = Modifier.weight(1f).padding(end = 12.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = when {
                !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = DISABLED_ALPHA)
                !checked -> MaterialTheme.colorScheme.error
                else -> MaterialTheme.colorScheme.onSurface
            },
        )
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

/** The groups of each tab of the editor: the modes, the special cards, then the capture bonuses. */
private val EDITOR_TABS = listOf(
    listOf(RuleGroup.CLASSIC, RuleGroup.RASCAL),
    listOf(RuleGroup.LOOT, RuleGroup.RASCAL_WAGER),
    listOf(RuleGroup.CAPTURES),
    // The expansion: no rule point, its own content.
    emptyList(),
)

private val EDITOR_TAB_TITLES = listOf(
    R.string.rules_tab_modes,
    R.string.rules_tab_cards,
    R.string.rules_tab_captures,
    R.string.rules_tab_expansion,
)

/** "With the expansion (8 cards)" or "Without the expansion". */
@Composable
private fun expansionSummary(set: CustomRuleSet): String = if (set.expansion.isEmpty()) {
    stringResource(R.string.rules_expansion_off)
} else {
    pluralStringResource(R.plurals.rules_expansion_on, set.expansion.size, set.expansion.size)
}

private const val MAX_NAME_LENGTH = 30
private const val INDENT = 32
private const val DISABLED_ALPHA = 0.38f
