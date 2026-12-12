package com.gamso.skullkingscore.ui.feature.scoreboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gamso.skullkingscore.R
import com.gamso.skullkingscore.domain.model.Player
import com.gamso.skullkingscore.domain.model.ScoredGame
import com.gamso.skullkingscore.domain.model.ScoredRound
import com.gamso.skullkingscore.ui.components.ChartSeries
import com.gamso.skullkingscore.ui.components.LineChart
import com.gamso.skullkingscore.ui.components.PlayerAvatar
import com.gamso.skullkingscore.ui.components.formatPoints
import com.gamso.skullkingscore.ui.components.formatScore
import com.gamso.skullkingscore.ui.theme.ScoreNegative

/** Player colors are light: they are darkened so they read well on the chart background. */
fun Player.chartColor(): Color = lerp(Color(color), Color.Black, CHART_DARKEN)

private const val CHART_DARKEN = 0.35f

/**
 * Cumulative score round by round, one curve per player, or the rank of each player after every round.
 * Tapping a round shows its values in detail.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ScoreCurve(scored: ScoredGame, modifier: Modifier = Modifier) {
    val rounds = scored.rounds.filter { it.isScored }
    var hidden by rememberSaveable { mutableStateOf(setOf<Long>()) }
    var byRank by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Int?>(null) }
    val players = scored.game.players

    if (rounds.isEmpty()) {
        Text(
            stringResource(R.string.curve_empty),
            modifier = modifier.padding(16.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val ranks = scored.rankHistory
    val series = players.filter { it.id !in hidden }.map { player ->
        ChartSeries(
            label = player.name,
            color = player.chartColor(),
            values = if (byRank) {
                ranks.map { (it[player.id] ?: players.size).toFloat() }
            } else {
                rounds.map { (it.cumulative[player.id] ?: 0).toFloat() }
            },
        )
    }
    val resources = LocalResources.current
    val summary = scored.ranking.joinToString(". ") { entry ->
        if (byRank) {
            resources.getString(R.string.curve_rank_summary_line, entry.player.name, entry.rank, rounds.size)
        } else {
            resources.getString(R.string.curve_summary_line, entry.player.name, formatScore(entry.total), rounds.size)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            listOf(R.string.curve_mode_score, R.string.curve_mode_rank).forEachIndexed { index, label ->
                SegmentedButton(
                    selected = byRank == (index == 1),
                    onClick = { byRank = index == 1 },
                    shape = SegmentedButtonDefaults.itemShape(index, 2),
                    label = { Text(stringResource(label)) },
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            players.forEach { player ->
                FilterChip(
                    selected = player.id !in hidden,
                    onClick = { hidden = if (player.id in hidden) hidden - player.id else hidden + player.id },
                    label = { Text(player.name) },
                    leadingIcon = { PlayerAvatar(player, size = 22.dp) },
                )
            }
        }
        LineChart(
            series = series,
            description = summary,
            selectedIndex = selected,
            onSelect = { selected = it },
            rankCount = if (byRank) players.size else null,
        )
        Text(
            stringResource(if (byRank) R.string.curve_rank_axis else R.string.curve_axis_rounds, rounds.size),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val index = selected
        if (index != null && index in rounds.indices) {
            val round = rounds[index]
            Text(
                stringResource(R.string.curve_round_detail, round.round.number, round.round.cardsDealt),
                style = MaterialTheme.typography.titleMedium,
            )
            if (byRank) {
                RankDetail(players, round, ranks[index], ranks.getOrNull(index - 1))
            } else {
                ScoreDetail(players, round)
            }
        } else {
            Text(
                stringResource(R.string.curve_tap_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ScoreDetail(players: List<Player>, round: ScoredRound) {
    players.sortedByDescending { round.cumulative[it.id] ?: 0.0 }.forEach { player ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(player.name)
            Text(
                stringResource(
                    R.string.curve_round_line,
                    formatPoints(round.breakdowns[player.id]?.total ?: 0.0),
                    formatScore(round.cumulative[player.id] ?: 0.0),
                ),
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

/** Rank of each player after the round, with the places won or lost since the round before. */
@Composable
private fun RankDetail(players: List<Player>, round: ScoredRound, ranks: Map<Long, Int>, previous: Map<Long, Int>?) {
    players.sortedBy { ranks[it.id] ?: players.size }.forEach { player ->
        val rank = ranks[player.id] ?: players.size
        val change = previous?.get(player.id)?.let { it - rank } ?: 0
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.curve_rank_position, rank, player.name), modifier = Modifier.weight(1f))
            if (change != 0) {
                val description = if (change > 0) {
                    stringResource(R.string.curve_rank_up, change)
                } else {
                    stringResource(R.string.curve_rank_down, -change)
                }
                Text(
                    if (change > 0) "▲ $change" else "▼ ${-change}",
                    color = if (change > 0) MaterialTheme.colorScheme.primary else ScoreNegative,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.semantics { contentDescription = description },
                )
            }
            Text(
                stringResource(R.string.curve_rank_total, formatScore(round.cumulative[player.id] ?: 0.0)),
                fontWeight = FontWeight.Medium,
            )
        }
    }
}
