package com.gymstatistics.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import kotlin.math.abs

internal data class ChartPoint(
    val date: LocalDate,
    val value: Double,
)

/** Computes horizontal pixel positions proportional to epoch day span. */
internal fun chartPointXPositions(
    epochDays: List<Long>,
    widthPx: Float,
    insetPx: Float,
): List<Float> {
    if (epochDays.isEmpty()) return emptyList()
    if (epochDays.size == 1) return listOf(widthPx / 2f)
    val usableWidth = (widthPx - insetPx * 2f).coerceAtLeast(1f)
    val first = epochDays.first()
    val daySpan = (epochDays.last() - first).coerceAtLeast(1L)
    return epochDays.map { day ->
        insetPx + usableWidth * ((day - first).toDouble() / daySpan).toFloat()
    }
}

/** Finds the nearest data point index for a horizontal touch coordinate (ties prefer the newer point). */
internal fun nearestChartPointIndex(
    touchX: Float,
    xPositions: List<Float>,
): Int? {
    if (xPositions.isEmpty()) return null
    var bestIndex = 0
    var bestDistance = abs(xPositions[0] - touchX)
    for (index in 1 until xPositions.size) {
        val distance = abs(xPositions[index] - touchX)
        if (distance <= bestDistance) {
            bestDistance = distance
            bestIndex = index
        }
    }
    return bestIndex
}

@Composable
internal fun InteractiveLineChart(
    points: List<ChartPoint>,
    unit: String,
    headerLabel: String,
    emptyText: String,
    chartHeight: Dp,
    emptyHeight: Dp,
    contentDescriptionText: String,
    formatValue: (Double) -> String,
    formatYAxis: (Double) -> String = formatValue,
    formatXAxisDate: (LocalDate) -> String,
    onOpenDate: ((LocalDate) -> Unit)? = null,
) {
    if (points.isEmpty()) {
        Box(Modifier.fillMaxWidth().height(emptyHeight), contentAlignment = Alignment.Center) {
            Text(emptyText, style = MaterialTheme.typography.bodyMedium)
        }
        return
    }

    val min = points.minOf { it.value }
    val max = points.maxOf { it.value }
    val span = (max - min).takeIf { it > 0.0 } ?: max.coerceAtLeast(1.0)
    val chartColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val surfaceColor = MaterialTheme.colorScheme.surface
    val axisLineHeight = MaterialTheme.typography.labelSmall.lineHeight
    val insetPx = with(LocalDensity.current) { axisLineHeight.toPx() / 2f }
    val epochDays = remember(points) { points.map { it.date.toEpochDay() } }
    var selectedIndex by remember(points) { mutableStateOf<Int?>(null) }
    val selectedPoint = selectedIndex?.let { points.getOrNull(it) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 30.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (selectedPoint != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    val unitSuffix = if (unit.isEmpty()) "" else " $unit"
                    Text(
                        text = "${selectedPoint.date} · ${formatValue(selectedPoint.value)}$unitSuffix",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (onOpenDate != null) {
                    TextButton(
                        onClick = { onOpenDate(selectedPoint.date) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier.height(30.dp),
                    ) {
                        Text("查看当天", style = MaterialTheme.typography.labelMedium)
                    }
                }
            } else {
                Text(
                    headerLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "点击或拖动查看数值",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChartYAxis(min, max, chartHeight, formatYAxis)
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(chartHeight)
                    .semantics { contentDescription = contentDescriptionText }
                    .pointerInput(epochDays, insetPx) {
                        detectTapGestures { offset ->
                            val xPositions = chartPointXPositions(epochDays, size.width.toFloat(), insetPx)
                            val hit = nearestChartPointIndex(offset.x, xPositions)
                            selectedIndex = if (hit == selectedIndex) null else hit
                        }
                    }
                    .pointerInput(epochDays, insetPx) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                val xPositions = chartPointXPositions(epochDays, size.width.toFloat(), insetPx)
                                selectedIndex = nearestChartPointIndex(offset.x, xPositions)
                            },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                val xPositions = chartPointXPositions(epochDays, size.width.toFloat(), insetPx)
                                selectedIndex = nearestChartPointIndex(change.position.x, xPositions)
                            },
                        )
                    },
            ) {
                val inset = insetPx
                val height = (size.height - inset * 2f).coerceAtLeast(1f)
                chartAxisValues(min, max).forEachIndexed { index, _ ->
                    val y = inset + height * if (max == min) .5f else index / 3f
                    drawLine(gridColor, Offset(inset, y), Offset(size.width - inset, y), 1.dp.toPx())
                }
                val xPositions = chartPointXPositions(epochDays, size.width, inset)
                val locations = points.mapIndexed { index, point ->
                    Offset(
                        x = xPositions[index],
                        y = inset + height * (if (max == min) .5f else ((max - point.value) / span).toFloat()),
                    )
                }
                if (locations.size >= 2) {
                    val fillPath = Path().apply {
                        moveTo(locations.first().x, size.height - inset)
                        locations.forEach { lineTo(it.x, it.y) }
                        lineTo(locations.last().x, size.height - inset)
                        close()
                    }
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(chartColor.copy(alpha = 0.16f), Color.Transparent),
                            startY = inset,
                            endY = size.height - inset,
                        ),
                    )
                }
                val linePath = Path().apply {
                    locations.forEachIndexed { index, point ->
                        if (index == 0) moveTo(point.x, point.y) else lineTo(point.x, point.y)
                    }
                }
                drawPath(
                    path = linePath,
                    color = chartColor,
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                locations.forEach { drawCircle(chartColor, 3.dp.toPx(), it) }
                val active = selectedIndex?.let { locations.getOrNull(it) }
                if (active != null) {
                    drawLine(
                        color = chartColor.copy(alpha = 0.45f),
                        start = Offset(active.x, inset),
                        end = Offset(active.x, size.height - inset),
                        strokeWidth = 1.25.dp.toPx(),
                    )
                    drawCircle(chartColor.copy(alpha = 0.22f), 8.dp.toPx(), active)
                    drawCircle(surfaceColor, 5.dp.toPx(), active)
                    drawCircle(chartColor, 3.5.dp.toPx(), active)
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatXAxisDate(points.first().date), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (points.size > 1) {
                Text(formatXAxisDate(points.last().date), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
