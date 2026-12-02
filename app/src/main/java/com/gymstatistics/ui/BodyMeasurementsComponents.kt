package com.gymstatistics.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymstatistics.data.*
import java.math.BigDecimal
import java.time.LocalDate

internal fun bodyNumber(value: Double): String = BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()

internal fun bodySummary(body: BodyData, record: BodyDayRecord): String = body.metrics.mapNotNull { metric ->
    record.values[metric.id]?.let { "${metric.name} ${bodyNumber(it)} ${metric.unit}" }
}.joinToString("，")

@Composable
internal fun BodyDaySummary(data: BodyData?, date: LocalDate, loaded: Boolean, onOpen: () -> Unit) {
    val body = data ?: BodyData()
    val record = body.records.find { it.date == date.toString() }
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp),
        shape = RoundedCornerShape(14.dp),
        colors = gymCardColors(),
    ) {
        Row(
            Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text("身体数据", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    if (!loaded) "正在读取…" else record?.let { bodySummary(body, it) } ?: "这一天尚未记录",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(
                onClick = onOpen,
                enabled = loaded,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(if (record == null) "记录身体数据" else "编辑身体数据", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
internal fun BodyChangesCard(body: BodyData?, today: LocalDate, showDivider: Boolean = false) {
    val data = body ?: BodyData()
    var metricId by remember { mutableStateOf("weight") }
    val metric = data.metrics.find { it.id == metricId } ?: data.metrics.firstOrNull()
    var range by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    val points = remember(data, metric, range, today) { bodyPoints(data, metric?.id.orEmpty(), listOf(30, 90, null)[range], today) }
    val all = remember(data, metric, today) { bodyPoints(data, metric?.id.orEmpty(), null, today) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("身体变化", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text("按实际测量日期展示；未记录日期不补零。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box {
            FilledTonalButton(
                onClick = { menu = true },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = MaterialTheme.colorScheme.surfaceContainer, contentColor = MaterialTheme.colorScheme.onSurface),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Text(metric?.let { "${it.name}（${it.unit}）" } ?: "选择指标", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.width(6.dp))
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                data.metrics.forEach { option ->
                    DropdownMenuItem(text = { Text("${option.name}（${option.unit}）" + if (option.enabled) "" else "（已停用）") }, onClick = { metricId = option.id; menu = false })
                }
            }
        }
        val latest = all.lastOrNull()
        if (latest != null) {
            Text(buildAnnotatedString {
                append("最新 ")
                withStyle(SpanStyle(fontSize = 38.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)) {
                    append(bodyNumber(latest.value))
                }
                append(" ${metric?.unit.orEmpty()}（${latest.date}）")
            }, style = MaterialTheme.typography.bodySmall.copy(lineHeight = 46.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            val previous = all.dropLast(1).lastOrNull()
            Text(if (previous == null) "尚无上次测量可比较" else {
                val difference = BigDecimal.valueOf(latest.value).subtract(BigDecimal.valueOf(previous.value))
                "较上次（${previous.date}） ${if (difference.signum() > 0) "+" else ""}${difference.stripTrailingZeros().toPlainString()} ${metric?.unit.orEmpty()}"
            }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        GymOptionRow(options = listOf("近30天", "近90天", "全部"), selected = range, onSelect = { range = it })
        BodyTrendChart(points, metric?.unit.orEmpty())
        if (showDivider) {
            HorizontalDivider(Modifier.padding(top = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
private fun BodyTrendChart(points: List<BodyPoint>, unit: String) {
    val chartPoints = remember(points) { points.map { ChartPoint(it.date, it.value) } }
    val min = points.minOfOrNull { it.value } ?: 0.0
    val max = points.maxOfOrNull { it.value } ?: 0.0
    InteractiveLineChart(
        points = chartPoints,
        unit = unit,
        headerLabel = "${bodyNumber(min)} – ${bodyNumber(max)} $unit",
        emptyText = "这段时间没有身体测量记录",
        chartHeight = 150.dp,
        emptyHeight = 140.dp,
        contentDescriptionText = "${points.size}个测量日，最低${bodyNumber(min)}，最高${bodyNumber(max)} $unit",
        formatValue = ::bodyNumber,
        formatYAxis = ::chartAxisNumber,
        formatXAxisDate = { it.toString() },
    )
}
