package com.gamso.skullkingscore.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.gamso.skullkingscore.R
import com.gamso.skullkingscore.core.ExpansionCard
import com.gamso.skullkingscore.ui.labelRes

/**
 * The expansion: a switch, then a switch per card when it is on. With [playerCount], the cards removed at two
 * players are greyed.
 */
@Composable
fun ExpansionChoice(
    enabled: Boolean,
    cards: Set<ExpansionCard>,
    onEnabled: (Boolean) -> Unit,
    onCard: (ExpansionCard, Boolean) -> Unit,
    playerCount: Int? = null,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().clickable { onEnabled(!enabled) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.setup_expansion_switch),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall,
            )
            Switch(checked = enabled, onCheckedChange = onEnabled)
        }
        if (enabled) {
            ExpansionCard.entries.forEach { card ->
                val available = playerCount == null || card.availableFor(playerCount)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = available) { onCard(card, card !in cards) }
                        .padding(start = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(card.labelRes()), style = MaterialTheme.typography.bodyMedium)
                        if (!available) {
                            Text(
                                stringResource(R.string.setup_card_removed_two_players),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Switch(
                        checked = available && card in cards,
                        enabled = available,
                        onCheckedChange = { onCard(card, it) },
                    )
                }
            }
        }
    }
}
