package com.gamso.skullkingscore.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/** A line: one value per x position (round or game). */
data class ChartSeries(
    val label: String,
    val color: Color,
    val values: List<Float>,
    /** Drawn as a dashed line, without dots: for an average or a reference. */
    val dashed: Boolean = false,
)

private const val GRID_LINES = 4
private const val DASH_ON = 8f
private const val DASH_OFF = 6f
private const val LABEL_WIDTH_DP = 44f

/** In a ranking chart, lines are shifted apart by this much so players tied on a rank stay visible. */
private const val TIE_SPREAD_DP = 2f

/**
 * Charts drawn in Compose, with no external library. A tap selects the nearest x position;
 * [description] summarizes the trend for TalkBack.
 *
 * With [rankCount], values are ranks: the y axis goes from 1 at the top down to [rankCount].
 */
@Composable
fun LineChart(
    series: List<ChartSeries>,
    description: String,
    modifier: Modifier = Modifier,
    selectedIndex: Int? = null,
    onSelect: (Int) -> Unit = {},
    rankCount: Int? = null,
) {
    val measurer = rememberTextMeasurer()
    val grid = MaterialTheme.colorScheme.outlineVariant
    val axis = MaterialTheme.colorScheme.outline
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val labelStyle = TextStyle(fontSize = 11.sp, color = labelColor)
    val count = series.maxOfOrNull { it.values.size } ?: 0
    val scale = if (rankCount != null) RankScale(rankCount) else PointScale(series.flatMap { it.values })

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(220.dp)
            .semantics { contentDescription = description }
            .pointerInput(count) {
                detectTapGestures { tap ->
                    if (count > 0) {
                        val left = LABEL_WIDTH_DP.dp.toPx()
                        val step = if (count > 1) (size.width - left) / (count - 1) else 0f
                        val index = if (step == 0f) 0 else ((tap.x - left) / step).roundToInt()
                        onSelect(index.coerceIn(0, count - 1))
                    }
                }
            },
    ) {
        val left = LABEL_WIDTH_DP.dp.toPx()
        val top = 8.dp.toPx()
        val bottom = size.height - 8.dp.toPx()
        val width = size.width - left
        fun x(index: Int) = left + if (count > 1) width * index / (count - 1) else width / 2
        fun y(value: Float) = top + scale.fromTop(value) * (bottom - top)

        scale.gridValues.forEach { value ->
            val yy = y(value)
            drawLine(grid, Offset(left, yy), Offset(size.width, yy), strokeWidth = 1.dp.toPx())
            val label = measurer.measure(value.roundToInt().toString(), labelStyle)
            drawText(label, topLeft = Offset(left - label.size.width - 6.dp.toPx(), yy - label.size.height / 2f))
        }
        if (scale is PointScale) {
            drawLine(axis, Offset(left, y(0f)), Offset(size.width, y(0f)), strokeWidth = 1.5.dp.toPx())
        }

        selectedIndex?.takeIf { it in 0 until count }?.let { index ->
            drawLine(axis, Offset(x(index), top), Offset(x(index), bottom), strokeWidth = 1.dp.toPx())
        }

        series.forEachIndexed { seriesIndex, s ->
            val shift = if (scale is RankScale) (seriesIndex - (series.size - 1) / 2f) * TIE_SPREAD_DP.dp.toPx() else 0f
            drawSeries(s.values.mapIndexed { index, value -> Offset(x(index), y(value) + shift) }, s, selectedIndex)
        }
        // Outline drawn when there is nothing to plot.
        if (count == 0) drawRect(grid, Offset(left, top), Size(width, bottom - top), style = Stroke(1.dp.toPx()))
    }
}

private fun DrawScope.drawSeries(points: List<Offset>, s: ChartSeries, selectedIndex: Int?) {
    val path = Path()
    points.forEachIndexed { index, p -> if (index == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y) }
    val dash = if (s.dashed) {
        PathEffect.dashPathEffect(floatArrayOf(DASH_ON.dp.toPx(), DASH_OFF.dp.toPx()))
    } else {
        null
    }
    drawPath(path, s.color, style = Stroke(width = 2.5.dp.toPx(), pathEffect = dash))
    if (s.dashed) return
    points.forEachIndexed { index, p ->
        drawCircle(s.color, radius = if (index == selectedIndex) 5.dp.toPx() else 3.dp.toPx(), center = p)
    }
}

/** Where a value sits on the y axis, and which values get a grid line. */
private sealed interface ValueScale {
    val gridValues: List<Float>

    /** 0 at the top of the plot, 1 at the bottom. */
    fun fromTop(value: Float): Float
}

/** Points: zero is always shown, the highest value at the top. */
private class PointScale(values: List<Float>) : ValueScale {
    private val low = minOf(values.minOrNull() ?: 0f, 0f)
    private val high = maxOf(values.maxOrNull() ?: 0f, 0f).let { if (it == low) low + 1f else it }
    override val gridValues = (0..GRID_LINES).map { low + (high - low) * it / GRID_LINES }
    override fun fromTop(value: Float) = (high - value) / (high - low)
}

/** Ranks: first at the top, one grid line per rank. */
private class RankScale(private val count: Int) : ValueScale {
    override val gridValues = (1..count).map { it.toFloat() }
    override fun fromTop(value: Float) = if (count > 1) (value - 1f) / (count - 1) else 0.5f
}
