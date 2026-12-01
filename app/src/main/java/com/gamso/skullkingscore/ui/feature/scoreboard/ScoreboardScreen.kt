package com.gamso.skullkingscore.ui.feature.scoreboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.gamso.skullkingscore.R
import com.gamso.skullkingscore.core.DeckRules
import com.gamso.skullkingscore.core.HouseRules
import com.gamso.skullkingscore.core.ScoringMode
import com.gamso.skullkingscore.data.backup.AutoBackupManager
import com.gamso.skullkingscore.domain.model.Game
import com.gamso.skullkingscore.domain.model.GameStatus
import com.gamso.skullkingscore.domain.model.Player
import com.gamso.skullkingscore.domain.model.ScoredGame
import com.gamso.skullkingscore.domain.model.ScoredRound
import com.gamso.skullkingscore.domain.model.currentRoundNumber
import com.gamso.skullkingscore.domain.model.nextStep
import com.gamso.skullkingscore.domain.repository.GameRepository
import com.gamso.skullkingscore.domain.scoring.GameScoreCalculator
import com.gamso.skullkingscore.domain.usecase.EditRoundUseCase
import com.gamso.skullkingscore.domain.usecase.FinishGameUseCase
import com.gamso.skullkingscore.ui.components.ActionBar
import com.gamso.skullkingscore.ui.components.KeepScreenOn
import com.gamso.skullkingscore.ui.components.PlayerAvatar
import com.gamso.skullkingscore.ui.components.SkullScaffold
import com.gamso.skullkingscore.ui.components.WidthClass
import com.gamso.skullkingscore.ui.components.formatPoints
import com.gamso.skullkingscore.ui.components.formatScore
import com.gamso.skullkingscore.ui.components.rememberWidthClass
import com.gamso.skullkingscore.ui.labelRes
import com.gamso.skullkingscore.ui.navigation.Routes
import com.gamso.skullkingscore.ui.rulesSummary
import com.gamso.skullkingscore.ui.theme.ScoreNegative
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class ScoreboardViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    games: GameRepository,
    private val edit: EditRoundUseCase,
    private val finishGame: FinishGameUseCase,
    private val autoBackup: AutoBackupManager,
) : ViewModel() {

    private val gameId: Long = checkNotNull(savedStateHandle.get<Long>(Routes.ARG_GAME_ID))

    val state: StateFlow<ScoredGame?> = games.observeGame(gameId)
        .filterNotNull()
        .map { GameScoreCalculator.calculate(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun finish(onDone: () -> Unit) {
        viewModelScope.launch {
            finishGame(gameId)
            // The end screen opens right away. The backup (slow on a cloud folder) goes on in the background.
            autoBackup.runInBackground()
            onDone()
        }
    }

    /** Reopens the last validated round to correct its results. */
    fun reopenLastRound(onReopened: (roundId: Long) -> Unit) {
        viewModelScope.launch {
            edit.reopenLastRound(gameId)?.let(onReopened)
        }
    }
}

private val NAME_COLUMN_WIDTH = 116.dp
private val TOTAL_COLUMN_WIDTH = 52.dp
private val ROUND_COLUMN_WIDTH = 48.dp
private val DETAIL_PANEL_WIDTH = 340.dp

/** Round and player of a cell, found from their [ids], or null when there is no such cell. */
private fun ScoredGame.cell(ids: Pair<Long, Long>?): Pair<ScoredRound, Player>? {
    val (roundId, playerId) = ids ?: return null
    val round = rounds.firstOrNull { it.round.id == roundId } ?: return null
    val player = game.players.firstOrNull { it.id == playerId } ?: return null
    return round to player
}

@Composable
fun ScoreboardScreen(
    onBack: () -> Unit,
    onHelp: () -> Unit,
    onNavigate: (route: String) -> Unit,
    onEditRound: (roundId: Long) -> Unit,
    onFinished: () -> Unit,
    onShare: () -> Unit,
    viewModel: ScoreboardViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scored = state
    // Round and player ids of the cell shown in detail, saveable: the detail survives a rotation.
    var selectedIds by rememberSaveable { mutableStateOf<Pair<Long, Long>?>(null) }
    val selected = scored?.cell(selectedIds)
    var confirmFinish by rememberSaveable { mutableStateOf(false) }
    // The correction dialog open, if any.
    var correction by rememberSaveable { mutableStateOf<Correction?>(null) }
    // Ranking first: it is what the players look for between two rounds.
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val sidePanel = rememberWidthClass() == WidthClass.EXPANDED

    val game = scored?.game
    val inProgress = game?.status == GameStatus.IN_PROGRESS
    if (inProgress) KeepScreenOn()
    val lastRound = scored?.rounds?.lastOrNull()
    val hasPendingRound = lastRound != null && !lastRound.isScored

    SkullScaffold(
        title = stringResource(R.string.scoreboard),
        onBack = onBack,
        maxContentWidth = Dp.Unspecified,
        actions = {
            if (!inProgress && game != null) {
                IconButton(onClick = onShare) {
                    Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.share_action))
                }
            }
            IconButton(onClick = onHelp) { Icon(Icons.Filled.Info, contentDescription = stringResource(R.string.help)) }
            if (inProgress) {
                GameMenu(
                    canReopen = lastRound?.isScored == true,
                    onReopen = { viewModel.reopenLastRound(onEditRound) },
                    onCorrection = { correction = it },
                    onFinish = { confirmFinish = true },
                )
            }
        },
        bottomBar = {
            if (scored != null && game != null) {
                when {
                    !inProgress -> ActionBar(
                        primaryText = stringResource(R.string.scoreboard_see_podium),
                        onPrimary = { onNavigate(Routes.end(game.id)) },
                    )

                    hasPendingRound -> ActionBar(
                        primaryText = stringResource(R.string.scoreboard_resume_round, lastRound.round.number),
                        onPrimary = { onNavigate(Routes.forStep(game.id, scored.details.nextStep())) },
                    )

                    scored.rounds.size >= DeckRules.PLANNED_ROUNDS -> ActionBar(
                        primaryText = stringResource(R.string.scoreboard_extra_round),
                        onPrimary = { onNavigate(Routes.prepare(game.id)) },
                        secondary = {
                            OutlinedButton(onClick = { confirmFinish = true }, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.scoreboard_finish))
                            }
                        },
                    )

                    else -> ActionBar(
                        primaryText = stringResource(R.string.scoreboard_next_round),
                        onPrimary = { onNavigate(Routes.prepare(game.id)) },
                    )
                }
            }
        },
    ) { padding ->
        if (scored == null) return@SkullScaffold
        Row(modifier = Modifier.fillMaxSize().padding(padding)) {
            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                scored.game.rulesName?.let { CustomRulesLine(it, scored.game.rules, scored.game.mode) }
                PrimaryTabRow(selectedTabIndex = tab) {
                    listOf(R.string.tab_ranking, R.string.tab_table, R.string.tab_curve).forEachIndexed {
                            index,
                            label,
                        ->
                        Tab(selected = tab == index, onClick = { tab = index }, text = { Text(stringResource(label)) })
                    }
                }
                ScoreboardTab(tab, scored, onCell = { round, player -> selectedIds = round.round.id to player.id })
            }
            val detail = selected
            if (sidePanel && detail != null) {
                RoundDetailPanel(
                    round = detail.first,
                    player = detail.second,
                    rulesName = scored.game.rulesName,
                    canEdit = game?.status == GameStatus.IN_PROGRESS,
                    onCorrect = {
                        selectedIds = null
                        onEditRound(detail.first.round.id)
                    },
                    onDismiss = { selectedIds = null },
                    modifier = Modifier
                        .width(DETAIL_PANEL_WIDTH)
                        .padding(8.dp)
                        .verticalScroll(rememberScrollState()),
                )
            }
        }
    }

    selected?.takeIf { !sidePanel }?.let { (round, player) ->
        RoundDetailDialog(
            round = round,
            player = player,
            rulesName = scored.game.rulesName,
            canEdit = game?.status == GameStatus.IN_PROGRESS,
            onCorrect = {
                selectedIds = null
                onEditRound(round.round.id)
            },
            onDismiss = { selectedIds = null },
        )
    }

    CorrectionDialog(correction, scored.takeIf { inProgress }, onDismiss = { correction = null })

    if (confirmFinish) {
        FinishDialog(
            onConfirm = {
                confirmFinish = false
                viewModel.finish(onFinished)
            },
            onDismiss = { confirmFinish = false },
        )
    }
}

/** The corrections of a game in progress, from the menu of the scoreboard. */
private enum class Correction { MODE, ORDER, DEALER }

@Composable
private fun CorrectionDialog(correction: Correction?, scored: ScoredGame?, onDismiss: () -> Unit) {
    if (correction == null || scored == null) return
    val game = scored.game
    when (correction) {
        Correction.MODE -> ChangeModeDialog(game = game, onDismiss = onDismiss)
        Correction.ORDER -> PlayerOrderDialog(players = game.players, onDismiss = onDismiss)
        Correction.DEALER -> DealerDialog(game, scored.details.currentRoundNumber(), onDismiss = onDismiss)
    }
}

@Composable
private fun FinishDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.scoreboard_finish_title)) },
        text = { Text(stringResource(R.string.scoreboard_finish_message)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.scoreboard_finish)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** The menu of a game in progress: corrections of the game, and its end. */
@Composable
private fun GameMenu(
    canReopen: Boolean,
    onReopen: () -> Unit,
    onCorrection: (Correction) -> Unit,
    onFinish: () -> Unit,
) {
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    IconButton(onClick = { menuOpen = true }) {
        Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.more))
    }
    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
        if (canReopen) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.scoreboard_reopen_last)) },
                onClick = {
                    menuOpen = false
                    onReopen()
                },
            )
        }
        DropdownMenuItem(
            text = { Text(stringResource(R.string.scoreboard_change_mode)) },
            onClick = {
                menuOpen = false
                onCorrection(Correction.MODE)
            },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.scoreboard_edit_order)) },
            onClick = {
                menuOpen = false
                onCorrection(Correction.ORDER)
            },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.scoreboard_choose_dealer)) },
            onClick = {
                menuOpen = false
                onCorrection(Correction.DEALER)
            },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.scoreboard_finish)) },
            onClick = {
                menuOpen = false
                onFinish()
            },
        )
    }
}

@Composable
private fun ScoreboardTab(tab: Int, scored: ScoredGame, onCell: (ScoredRound, Player) -> Unit) {
    when (tab) {
        0 -> RankingTab(scored)
        1 -> ScoreTable(scored, onCell)
        else -> ScoreCurve(scored)
    }
}

/** Current ranking: who leads, by how much, and how the last round went. */
@Composable
private fun RankingTab(scored: ScoredGame) {
    val leader = scored.ranking.firstOrNull()?.total ?: 0.0
    val last = scored.rounds.lastOrNull { it.isScored }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        scored.ranking.forEach { entry ->
            val gap = leader - entry.total
            val lastPoints = last?.breakdowns?.get(entry.player.id)?.total
            RankRow(
                entry,
                subtitle = stringResource(R.string.ranking_gap, formatScore(gap)).takeIf { gap > 0 },
                dense = true,
                lastRoundPoints = lastPoints,
            )
        }
    }
}

/**
 * One line per player (phones are tall, players are few), one column per round. The players are sorted by
 * rank; name and total stay visible while the rounds scroll horizontally.
 */
@Composable
private fun ScoreTable(scored: ScoredGame, onCell: (ScoredRound, Player) -> Unit) {
    val horizontal = rememberScrollState()
    val bestTotal = scored.totals.values.maxOrNull()
    val rounds = scored.rounds

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val roundWidth = maxOf(
            ROUND_COLUMN_WIDTH,
            (maxWidth - NAME_COLUMN_WIDTH - TOTAL_COLUMN_WIDTH) / rounds.size.coerceAtLeast(1),
        )
        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            // Header: round number and cards dealt.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(NAME_COLUMN_WIDTH))
                Text(
                    stringResource(R.string.table_total),
                    modifier = Modifier.width(TOTAL_COLUMN_WIDTH),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
                Row(modifier = Modifier.horizontalScroll(horizontal)) {
                    rounds.forEach { round ->
                        Column(
                            modifier = Modifier.width(roundWidth).padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(round.round.number.toString(), fontWeight = FontWeight.Bold)
                            Text(
                                stringResource(R.string.table_cards_short, round.round.cardsDealt) +
                                    if (round.round.isExtra) " +" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            HorizontalDivider(thickness = 2.dp)
            scored.ranking.forEachIndexed { index, ranked ->
                val player = ranked.player
                Row(
                    modifier = Modifier.background(
                        if (index % 2 == 1) {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        } else {
                            Color.Transparent
                        },
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.width(NAME_COLUMN_WIDTH).padding(start = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${ranked.rank}",
                            modifier = Modifier.width(18.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        PlayerAvatar(player, size = 24.dp)
                        Text(
                            player.name,
                            modifier = Modifier.padding(start = 6.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    Text(
                        text = formatScore(ranked.total),
                        modifier = Modifier.width(TOTAL_COLUMN_WIDTH),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (ranked.total == bestTotal) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                    Row(modifier = Modifier.horizontalScroll(horizontal)) {
                        rounds.forEach { round -> ScoreCell(round, player, roundWidth, onCell) }
                    }
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun ScoreCell(round: ScoredRound, player: Player, width: Dp, onCell: (ScoredRound, Player) -> Unit) {
    val breakdown = round.breakdowns[player.id]
    val description = if (round.isScored && breakdown != null) {
        stringResource(
            R.string.a11y_score_cell,
            player.name,
            round.round.number,
            formatPoints(breakdown.total),
            formatScore(round.cumulative[player.id] ?: 0.0),
        )
    } else {
        stringResource(R.string.a11y_score_cell_pending, player.name, round.round.number)
    }
    Column(
        modifier = Modifier
            .width(width)
            .heightIn(min = 48.dp)
            .clearAndSetSemantics { contentDescription = description }
            .clickable(enabled = round.isScored) { onCell(round, player) },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (round.isScored && breakdown != null) {
            Text(
                formatPoints(breakdown.total),
                fontWeight = FontWeight.Bold,
                color = if (breakdown.success) MaterialTheme.colorScheme.onSurface else ScoreNegative,
            )
            Text(
                formatScore(round.cumulative[player.id] ?: 0.0),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text("…", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Calculation detail when a cell is tapped, with access to the correction of the round. */
@Composable
private fun RoundDetailDialog(
    round: ScoredRound,
    player: Player,
    rulesName: String?,
    canEdit: Boolean,
    onCorrect: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.detail_title, player.name, round.round.number)) },
        text = { RoundBreakdownBody(round, player, rulesName) },
        confirmButton = {
            if (canEdit) {
                TextButton(onClick = onCorrect) { Text(stringResource(R.string.detail_correct)) }
            } else {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
            }
        },
        dismissButton = {
            if (canEdit) TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        },
    )
}

/** Same detail, shown in a panel next to the table on tablets. */
@Composable
private fun RoundDetailPanel(
    round: ScoredRound,
    player: Player,
    rulesName: String?,
    canEdit: Boolean,
    onCorrect: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.detail_title, player.name, round.round.number),
                style = MaterialTheme.typography.titleMedium,
            )
            RoundBreakdownBody(round, player, rulesName)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
                if (canEdit) TextButton(onClick = onCorrect) { Text(stringResource(R.string.detail_correct)) }
            }
        }
    }
}

@Composable
private fun RoundBreakdownBody(round: ScoredRound, player: Player, rulesName: String?) {
    val entry = round.details.entry(player.id)
    val breakdown = round.breakdowns[player.id]
    if (entry != null && breakdown != null) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stringResource(R.string.detail_bid_tricks, entry.bid, entry.effectiveBid, entry.tricks),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (entry.cannonball) {
                Text(
                    "💣 " + stringResource(R.string.detail_cannonball),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            DetailRow(
                label = stringResource(
                    if (breakdown.success) R.string.detail_base_success else R.string.detail_base_failure,
                ),
                value = formatPoints(breakdown.base),
            )
            breakdown.bonusLines.forEach { line ->
                DetailRow(
                    label = "${stringResource(line.type.labelRes())} × ${line.count}",
                    value = formatPoints(line.points),
                    struck = breakdown.bonusDiscarded,
                )
            }
            if (breakdown.bonusDiscarded && breakdown.bonusApplied != 0.0) {
                // Rascal, off by one: half of the bonuses are kept.
                DetailRow(stringResource(R.string.detail_bonus_halved), formatPoints(breakdown.bonusApplied))
            } else if (breakdown.bonusDiscarded) {
                Text(
                    stringResource(R.string.detail_bonus_lost),
                    style = MaterialTheme.typography.bodySmall,
                    color = ScoreNegative,
                )
            }
            if (breakdown.rascalPoints != 0) {
                DetailRow(stringResource(R.string.detail_rascal), formatPoints(breakdown.rascalPoints))
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            DetailRow(stringResource(R.string.detail_total), formatPoints(breakdown.total), bold = true)
            // The score follows the rules of the game: say so when they are not the official ones.
            rulesName?.let {
                Text(
                    stringResource(R.string.rules_in_game, it),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Above the scoreboard of a game with custom rules: their name and what they do not apply in its mode. */
@Composable
private fun CustomRulesLine(name: String, rules: HouseRules, mode: ScoringMode) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        Text(
            stringResource(R.string.rules_in_game, name),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.tertiary,
        )
        Text(
            rulesSummary(rules, mode),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String, struck: Boolean = false, bold: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            label,
            textDecoration = if (struck) TextDecoration.LineThrough else null,
            fontWeight = if (bold) FontWeight.Bold else null,
            color = if (struck) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        )
        Text(
            value,
            textDecoration = if (struck) TextDecoration.LineThrough else null,
            fontWeight = if (bold) FontWeight.Bold else null,
            color = if (struck) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        )
    }
}
