package com.gamso.skullkingscore.ui.feature.play

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.gamso.skullkingscore.R
import com.gamso.skullkingscore.core.RoundWarning
import com.gamso.skullkingscore.domain.model.Player
import com.gamso.skullkingscore.domain.model.RoundPhase
import com.gamso.skullkingscore.domain.model.ScoredGame
import com.gamso.skullkingscore.domain.model.ScoredRound
import com.gamso.skullkingscore.domain.model.TrickDraft
import com.gamso.skullkingscore.domain.repository.GameRepository
import com.gamso.skullkingscore.domain.repository.setDealer
import com.gamso.skullkingscore.domain.scoring.GameScoreCalculator
import com.gamso.skullkingscore.domain.undo.UndoAction
import com.gamso.skullkingscore.domain.undo.UndoHistory
import com.gamso.skullkingscore.domain.undo.UndoKind
import com.gamso.skullkingscore.domain.usecase.EditRoundUseCase
import com.gamso.skullkingscore.domain.usecase.TrickEventIds
import com.gamso.skullkingscore.ui.components.ActionBar
import com.gamso.skullkingscore.ui.components.BidsReminder
import com.gamso.skullkingscore.ui.components.ConfirmWarningsDialog
import com.gamso.skullkingscore.ui.components.DealerLine
import com.gamso.skullkingscore.ui.components.KeepScreenOn
import com.gamso.skullkingscore.ui.components.LiveEventsPanel
import com.gamso.skullkingscore.ui.components.RoundMenu
import com.gamso.skullkingscore.ui.components.SectionTitle
import com.gamso.skullkingscore.ui.components.SkullScaffold
import com.gamso.skullkingscore.ui.components.TrickDialog
import com.gamso.skullkingscore.ui.components.TrickEvents
import com.gamso.skullkingscore.ui.components.UndoController
import com.gamso.skullkingscore.ui.components.UndoNotices
import com.gamso.skullkingscore.ui.components.UndoRedoActions
import com.gamso.skullkingscore.ui.components.WidthClass
import com.gamso.skullkingscore.ui.components.rememberWidthClass
import com.gamso.skullkingscore.ui.components.trickEventLines
import com.gamso.skullkingscore.ui.components.trickLabel
import com.gamso.skullkingscore.ui.navigation.Routes
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PlayUiState(val scored: ScoredGame, val round: ScoredRound, val warnings: List<RoundWarning>)

@HiltViewModel
class PlayViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val games: GameRepository,
    private val edit: EditRoundUseCase,
    history: UndoHistory,
) : ViewModel() {

    private val gameId: Long = checkNotNull(savedStateHandle.get<Long>(Routes.ARG_GAME_ID))
    private val roundId: Long = checkNotNull(savedStateHandle.get<Long>(Routes.ARG_ROUND_ID))

    val undoRedo = UndoController(history, gameId, viewModelScope)

    val state: StateFlow<PlayUiState?> = games.observeGame(gameId)
        .filterNotNull()
        .map { details ->
            val scored = GameScoreCalculator.calculate(details)
            scored.round(roundId)?.let {
                PlayUiState(scored, it, GameScoreCalculator.warnings(scored.game, it.details))
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun cancelLoot(id: Long) {
        viewModelScope.launch { edit.cancelLoot(gameId, id) }
    }

    fun cancelDavyJones(id: Long) {
        viewModelScope.launch { edit.cancelDavyJones(gameId, id) }
    }

    /**
     * Records trick [number] with the events played in it, in one transaction. Undo cancels those events with
     * the trick, redo records them again (under new identifiers, kept for the next undo).
     */
    fun recordTrick(number: Int, draft: TrickDraft, events: TrickEvents = TrickEvents()) {
        val before = state.value?.round?.details?.tricks?.firstOrNull { it.number == number }?.toDraft()
        viewModelScope.launch {
            val record: suspend () -> TrickEventIds = {
                edit.recordTrick(gameId, roundId, number, draft, events.lootPlayerIds, events.chests)
            }
            var created = record()
            undoRedo.record(
                UndoAction(
                    UndoKind.TRICK,
                    number.toString(),
                    undo = { edit.undoTrick(gameId, roundId, number, before, created) },
                    redo = { created = record() },
                ),
            )
        }
    }

    /** Changes a bid during play: a bid entered wrong can be fixed before the end of the round. */
    fun stepBid(playerId: Long, step: Int) {
        val name = state.value?.scored?.game?.players?.firstOrNull { it.id == playerId }?.name.orEmpty()
        viewModelScope.launch {
            val (before, after) = edit.stepBid(gameId, roundId, playerId, step) ?: return@launch
            if (before == after) return@launch
            undoRedo.record(
                UndoAction(
                    UndoKind.BID,
                    name,
                    undo = { edit.setBid(gameId, roundId, playerId, before) },
                    redo = { edit.setBid(gameId, roundId, playerId, after) },
                ),
            )
        }
    }

    fun setDealer(player: Player) {
        val game = state.value?.scored?.game ?: return
        val number = state.value?.round?.round?.number ?: return
        viewModelScope.launch { games.setDealer(game, number, player) }
    }

    /** Validates the round as is: the tricks entered live have already filled in the results. */
    fun validateRound(onDone: () -> Unit) {
        viewModelScope.launch {
            undoRedo.clear()
            edit.setPhase(gameId, roundId, RoundPhase.SCORED)
            onDone()
        }
    }

    fun deleteLastTrick() {
        val details = state.value?.round?.details ?: return
        val last = details.tricks.lastOrNull() ?: return
        val draft = last.toDraft()
        val events = TrickEventIds(
            lootIds = details.activeLoots.filter { it.trickNumber == last.number }.map { it.id },
            captureIds = details.activeCaptures.filter { it.trickNumber == last.number }.map { it.id },
        )
        viewModelScope.launch {
            edit.deleteLastTrick(gameId, roundId)
            undoRedo.record(
                UndoAction(
                    UndoKind.TRICK_DELETED,
                    last.number.toString(),
                    undo = { edit.restoreTrick(gameId, roundId, last.number, draft, events) },
                    redo = { edit.deleteLastTrick(gameId, roundId) },
                ),
            )
        }
    }
}

@Composable
fun PlayScreen(
    onBack: () -> Unit,
    onScoreboard: () -> Unit,
    onHelp: () -> Unit,
    onRoundValidated: () -> Unit,
    onGameFinished: () -> Unit,
    viewModel: PlayViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val undoState by viewModel.undoRedo.state.collectAsStateWithLifecycle()
    val current = state
    var confirmWarnings by rememberSaveable { mutableStateOf(false) }
    // Number of the trick open in the entry dialog (new trick or correction); null = closed.
    var editing by rememberSaveable { mutableStateOf<Int?>(null) }
    val snackbar = remember { SnackbarHostState() }
    // Once the bids are confirmed, the entry of the first trick opens right away.
    var firstTrickOpened by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(current != null) {
        val tricks = current?.round?.details?.tricks ?: return@LaunchedEffect
        if (!firstTrickOpened) {
            firstTrickOpened = true
            if (tricks.isEmpty()) editing = 1
        }
    }
    KeepScreenOn()
    UndoNotices(viewModel.undoRedo.notices, snackbar)

    SkullScaffold(
        title = if (current == null) {
            stringResource(R.string.app_name)
        } else {
            stringResource(
                if (current.round.round.isExtra) R.string.round_title_extra else R.string.round_title_plain,
                current.round.round.number,
            )
        },
        onBack = onBack,
        maxContentWidth = Dp.Unspecified,
        snackbarHost = { SnackbarHost(snackbar) },
        actions = {
            UndoRedoActions(undoState, onUndo = viewModel.undoRedo::undo, onRedo = viewModel.undoRedo::redo)
            IconButton(onClick = onScoreboard) {
                Icon(Icons.AutoMirrored.Filled.List, contentDescription = stringResource(R.string.scoreboard))
            }
            // The help is rarely opened during a round: it sits in the menu, the top bar keeps the entry actions.
            RoundMenu(onHelp = onHelp, onFinished = onGameFinished)
        },
        bottomBar = {
            val details = current?.round?.details
            // The main button enters the next trick, then validates the round once every trick is entered.
            if (current != null && details != null && details.tricks.size < details.round.cardsDealt) {
                ActionBar(
                    primaryText = stringResource(R.string.play_enter_trick, details.currentTrickNumber),
                    onPrimary = { editing = details.currentTrickNumber },
                )
            } else {
                ActionBar(
                    primaryText = stringResource(R.string.play_validate_round),
                    primaryEnabled = current != null,
                    onPrimary = {
                        if (current?.warnings.isNullOrEmpty()) {
                            viewModel.validateRound(onRoundValidated)
                        } else {
                            confirmWarnings = true
                        }
                    },
                )
            }
        },
    ) { padding ->
        if (current == null) return@SkullScaffold
        PlayContent(current, viewModel, onEditTrick = { editing = it }, Modifier.padding(padding))
    }

    val details = current?.round?.details
    val number = editing
    if (current != null && details != null && number != null) {
        val game = current.scored.game
        val existing = details.tricks.firstOrNull { it.number == number }
        val cards = details.round.cardsDealt
        // One screen per trick: validating goes straight to the next one, back returns to the previous one.
        key(number) {
            TrickDialog(
                trickNumber = number,
                players = game.players,
                expansion = game.expansionCards,
                initial = existing?.toDraft(),
                isLastTrick = number == cards,
                lootsPlayed = details.activeLoots.size,
                chestsPlayed = details.activeCaptures.size,
                eventPlayerIds = details.eventPlayerIds(number),
                chestPlayerIds = details.chestPlayerIds(number),
                recordedEvents = trickEventLines(details, number, game.players.associate { it.id to it.name }),
                roundState = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        BidsReminder(game.players, details, onStepBid = viewModel::stepBid)
                        RoundProgress(current, viewModel, onEditTrick = { editing = it }, inDialog = true)
                    }
                },
                onConfirm = { draft, events ->
                    viewModel.recordTrick(number, draft, events)
                    editing = (number + 1).takeIf { it <= cards }
                },
                onPrevious = if (number > 1) {
                    { editing = number - 1 }
                } else {
                    null
                },
                onDismiss = { editing = null },
                onScoreboard = onScoreboard,
            )
        }
    }

    if (confirmWarnings && current != null) {
        ConfirmWarningsDialog(
            warnings = current.warnings,
            onConfirm = {
                confirmWarnings = false
                viewModel.validateRound(onRoundValidated)
            },
            onDismiss = { confirmWarnings = false },
        )
    }
}

@Composable
private fun PlayContent(
    state: PlayUiState,
    viewModel: PlayViewModel,
    onEditTrick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val game = state.scored.game
    val details = state.round.details

    val wide = rememberWidthClass() != WidthClass.COMPACT
    val reminder: @Composable ColumnScope.() -> Unit = {
        DealerLine(game, details.round.number, onChoose = viewModel::setDealer)
        BidsReminder(game.players, details, onStepBid = viewModel::stepBid)
    }
    val tricksAndEvents: @Composable ColumnScope.() -> Unit = {
        RoundProgress(state, viewModel, onEditTrick)
    }
    if (wide) {
        Row(
            modifier = modifier
                .fillMaxSize()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = reminder,
            )
            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = tricksAndEvents,
            )
        }
    } else {
        Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            reminder()
            tricksAndEvents()
        }
    }
}

/** Progress of the round: tricks entered (tap one to correct it) and the log of the events played. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoundProgress(
    state: PlayUiState,
    viewModel: PlayViewModel,
    onEditTrick: (Int) -> Unit,
    /** In the round state dialog: only the event log scrolls. */
    inDialog: Boolean = false,
) {
    val game = state.scored.game
    val details = state.round.details
    val totalTricks = details.round.cardsDealt
    val allRecorded = details.tricks.size >= totalTricks
    val hasEvents = details.loots.isNotEmpty() || details.captures.isNotEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (allRecorded) {
                    stringResource(R.string.play_all_tricks_done)
                } else {
                    stringResource(R.string.play_trick_progress, details.currentTrickNumber, totalTricks)
                },
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            if (details.tricks.isNotEmpty()) {
                TextButton(onClick = viewModel::deleteLastTrick) {
                    Text(stringResource(R.string.play_undo_last_trick))
                }
            }
        }
        if (details.tricks.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                details.tricks.forEach { trick ->
                    SuggestionChip(
                        onClick = { onEditTrick(trick.number) },
                        label = { Text(trickLabel(trick, game.players.associate { it.id to it.name })) },
                    )
                }
            }
        }

        // Loot and Davy Jones are entered in the trick screen: only the log stays here.
        if (hasEvents) {
            if (!inDialog) SectionTitle(stringResource(R.string.play_live_events))
            LiveEventsPanel(
                game = game,
                round = details,
                onCancelLoot = viewModel::cancelLoot,
                onCancelDavyJones = viewModel::cancelDavyJones,
                logMaxHeight = if (inDialog) LOG_MAX_HEIGHT else null,
            )
        }
    }
}

private val LOG_MAX_HEIGHT = 200.dp
