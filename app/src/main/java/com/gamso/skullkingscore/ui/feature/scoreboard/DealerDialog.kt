package com.gamso.skullkingscore.ui.feature.scoreboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import com.gamso.skullkingscore.domain.model.Game
import com.gamso.skullkingscore.domain.usecase.ChooseDealerUseCase
import com.gamso.skullkingscore.ui.components.PlayerAvatar
import com.gamso.skullkingscore.ui.navigation.Routes
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.launch

@HiltViewModel
class DealerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val chooseDealer: ChooseDealerUseCase,
) : ViewModel() {

    private val gameId: Long = checkNotNull(savedStateHandle.get<Long>(Routes.ARG_GAME_ID))

    fun choose(playerId: Long) {
        viewModelScope.launch { chooseDealer(gameId, playerId) }
    }
}

/** Chooses the dealer of the round in progress (or of the next round), when it was wrong. */
@Composable
fun DealerDialog(game: Game, roundNumber: Int, onDismiss: () -> Unit, viewModel: DealerViewModel = hiltViewModel()) {
    val current = game.dealerFor(roundNumber)?.id ?: -1L
    var selected by rememberSaveable { mutableLongStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.dealer_title, roundNumber)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    stringResource(R.string.dealer_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                game.players.forEach { player ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { selected = player.id },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selected == player.id, onClick = { selected = player.id })
                        PlayerAvatar(player, size = 24.dp)
                        Text(player.name, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    viewModel.choose(selected)
                    onDismiss()
                },
                enabled = selected != current,
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
