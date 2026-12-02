package com.gymstatistics.ui

import android.icu.text.Transliterator
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymstatistics.data.ActionPersonalRecords
import com.gymstatistics.data.ActionRecord
import com.gymstatistics.data.ActionRecordSort
import com.gymstatistics.data.ActionSummary
import com.gymstatistics.data.ChartSeries
import com.gymstatistics.data.MuscleSelection
import com.gymstatistics.data.PrRecord
import com.gymstatistics.data.WorkoutData
import com.gymstatistics.data.actionComparator
import com.gymstatistics.data.buildActions
import com.gymstatistics.data.computeActionPrs
import com.gymstatistics.data.fatigueWarningsFor
import com.gymstatistics.data.formatPrNumber
import com.gymstatistics.data.normalizeActionName
import java.text.Normalizer
import java.time.LocalDate
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HistoryScreen(
    data: WorkoutData,
    selectedName: String?,
    onSelectedNameChange: (String?) -> Unit,
    onOpenStatistics: (String) -> Unit,
    onSetFatigueSuppressed: (String, Boolean) -> Unit,
    onEditMuscles: (String, List<MuscleSelection>) -> Unit,
    onRenameOrMergeAction: (String, String) -> String?,
    onBack: () -> Unit,
    onPickFill: (name: String, record: ActionRecord) -> Unit,
) {
    val actions = remember(data) { buildActions(data.sessions) }
    var searchQuery by remember { mutableStateOf("") }
    var editingMusclesFor by remember { mutableStateOf<String?>(null) }
    var renamingAction by remember { mutableStateOf<String?>(null) }
    val filteredActions = actions.filter { actionMatchesQuery(it.name, searchQuery, it.muscles) }
    val selected = actions.firstOrNull { it.name == selectedName }
    val editingAction = actions.firstOrNull { it.name == editingMusclesFor }
    val today = LocalDate.now()

    BackHandler { if (selected != null) onSelectedNameChange(null) else onBack() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(selected?.name ?: "动作库", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    if (selected != null) {
                        IconButton(onClick = { onSelectedNameChange(null) }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    }
                },
                actions = {
                    if (selected != null) {
                        TextButton(onClick = { renamingAction = selected.name }) {
                            Text("重命名/合并")
                        }
                    }
                },
            )
        },
    ) { padding ->
        AnimatedContent(
            targetState = selected?.name,
            transitionSpec = {
                (slideInVertically { it / 3 } + fadeIn()) togetherWith (slideOutVertically { -it / 3 } + fadeOut())
            },
            label = "detail",
        ) { name ->
            val act = name?.let { n -> actions.firstOrNull { it.name == n } }
            if (act == null) {
                if (actions.isEmpty()) {
                    GymEmptyState(
                        icon = Icons.Rounded.FitnessCenter,
                        title = "暂无已添加的动作",
                        subtitle = "记录第一条训练动作后，这里会自动汇总历史与最佳记录",
                        modifier = Modifier.fillMaxSize().padding(padding),
                    )
                } else {
                    LazyColumn(modifier = Modifier.padding(padding).fillMaxSize()) {
                        item {
                            GymSearchField(searchQuery, { searchQuery = it }, "搜索动作或肌群")
                        }
                        if (filteredActions.isEmpty()) {
                            item {
                                Text(
                                    "没有匹配的动作",
                                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                                    color = MaterialTheme.colorScheme.outline,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        } else {
                            items(filteredActions, key = { it.name }) { a ->
                                ActionRow(
                                    a = a,
                                    fatigueInfo = fatigueInfoOf(a, actions, today, data.suppressedFatigue),
                                    onClick = { onSelectedNameChange(a.name) },
                                )
                            }
                        }
                    }
                }
            } else {
                var recordSort by remember(act.name) { mutableStateOf(ActionRecordSort.TIME) }
                var sortDescending by remember(act.name) { mutableStateOf(true) }
                val sortedRecords = remember(act.records, recordSort, sortDescending) {
                    act.records.sortedWith(actionComparator(recordSort, sortDescending))
                }
                Column(
                    modifier = Modifier
                        .padding(padding)
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        "共添加 ${act.addedCount} 次；点某条记录可填入添加页",
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        color = MaterialTheme.colorScheme.outline,
                        fontSize = 13.sp,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            if (act.muscles.isEmpty()) "锻炼肌群：未选择"
                            else "锻炼肌群：${act.muscles.joinToString("、") { it.name }}",
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 13.sp,
                        )
                        TextButton(onClick = {
                            editingMusclesFor = act.name
                        }) { Text("编辑锻炼肌群") }
                    }

                    // fatigue warning toggle (can be turned off per action)
                    val suppressed = data.suppressedFatigue.contains(act.name)
                    Surface(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("疲劳预警", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    if (suppressed) "已关闭" else "最近不足 3 天训练过的肌群会显示提醒",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.outline,
                                )
                            }
                            Switch(
                                checked = !suppressed,
                                onCheckedChange = { onSetFatigueSuppressed(act.name, !it) },
                            )
                        }
                    }
                    if (!suppressed) {
                        fatigueInfoOf(act, actions, today, emptySet())?.let { info ->
                            Text(
                                info,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.tertiary,
                            )
                        }
                    }

                    val prs = remember(act.records) { computeActionPrs(act.records) }
                    if (prs.hasAny) {
                        ActionPersonalRecordsCard(prs)
                    }

                    TextButton(
                        onClick = { onOpenStatistics(act.name) },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
                            .clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    ) {
                        Icon(Icons.Rounded.BarChart, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("查看该动作统计")
                        Spacer(Modifier.weight(1f))
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
                    }
                    Text("历史记录", Modifier.padding(horizontal = 20.dp, vertical = 10.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    HistoryRecordSortControls(
                        sortBy = recordSort,
                        descending = sortDescending,
                        onSortChanged = {
                            recordSort = it
                            sortDescending = true
                        },
                        onToggleDirection = { sortDescending = !sortDescending },
                    )

                    sortedRecords.forEach { r ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                .clickable { onPickFill(act.name, r) },
                        ) {
                            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    r.date,
                                    modifier = Modifier.width(84.dp),
                                    color = MaterialTheme.colorScheme.outline,
                                    fontSize = 12.sp,
                                )
                                Text(recordLine(r), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End)
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }

                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }

    editingAction?.let { action ->
        MusclePickerDemo(
            initialMuscles = action.muscles,
            onSelectionChanged = { onEditMuscles(action.name, it) },
            onDismiss = {
                editingMusclesFor = null
            },
        )
    }

    renamingAction?.let { sourceName ->
        RenameOrMergeActionDialog(
            sourceName = sourceName,
            otherActionNames = actions.map { it.name }.filter { it != sourceName },
            onDismiss = { renamingAction = null },
            onConfirm = { targetName ->
                val resolved = onRenameOrMergeAction(sourceName, targetName)
                if (resolved != null) {
                    renamingAction = null
                    onSelectedNameChange(resolved)
                }
            },
        )
    }
}

@Composable
private fun ActionPersonalRecordsCard(prs: ActionPersonalRecords) {
    val cards = buildList<Pair<String, PrRecord>> {
        prs.maxWeight?.let { add((if (it.unit == "kg") "最高重量" else "最高数值") to it) }
        prs.maxVolume?.let { add("最高容量" to it) }
        prs.maxTotalCount?.let { add("最高总次数" to it) }
        prs.estimated1RmKg?.let { add("估算 1RM" to it) }
    }
    if (cards.isEmpty()) return
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("个人最佳记录 (PR)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                Text("重量统一换算为 kg", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
            }
            cards.chunked(2).forEach { rowItems ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    rowItems.forEach { (label, pr) ->
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    "${formatPrNumber(pr.value)}${if (pr.unit.isNotEmpty()) " ${pr.unit}" else ""}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    "${pr.date}${if (pr.detail.isNotBlank()) " · ${pr.detail}" else ""}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.outline,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    if (rowItems.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun RenameOrMergeActionDialog(
    sourceName: String,
    otherActionNames: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var input by remember(sourceName) { mutableStateOf(sourceName) }
    val normalized = normalizeActionName(input)
    val isMerge = normalized.isNotBlank() && normalized != sourceName && normalized in otherActionNames
    val canConfirm = normalized.isNotBlank() && normalized != sourceName
    val suggestions = remember(otherActionNames, input) {
        if (input.isBlank() || input == sourceName) otherActionNames.take(20)
        else otherActionNames.filter { actionMatchesQuery(it, input) }.take(20)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("重命名或合并动作") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("当前动作：$sourceName", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("新名称或目标动作") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    if (isMerge) "目标动作「$normalized」已存在，确认后将合并两者的全部历史记录与肌群，并同步更新训练计划。"
                    else "输入新名称可重命名；点击下方已有动作可将其合并，避免记录分散。",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isMerge) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (suggestions.isNotEmpty()) {
                    Text("合并到已有动作：", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                    LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp)) {
                        items(suggestions, key = { it }) { candidate ->
                            TextButton(
                                onClick = { input = candidate },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(candidate, modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = canConfirm, onClick = { onConfirm(normalized) }) {
                Text(if (isMerge) "确认合并" else "确认重命名")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
private fun HistoryRecordSortControls(
    sortBy: ActionRecordSort,
    descending: Boolean,
    onSortChanged: (ActionRecordSort) -> Unit,
    onToggleDirection: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                TextButton(onClick = { menuExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("排序：${sortBy.label}")
                    Icon(Icons.Filled.ExpandMore, contentDescription = null)
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    ActionRecordSort.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option.label) },
                            onClick = {
                                if (option != sortBy) onSortChanged(option)
                                menuExpanded = false
                            },
                        )
                    }
                }
            }
            TextButton(onClick = onToggleDirection, modifier = Modifier.weight(1f)) {
                Text(
                    if (sortBy == ActionRecordSort.TIME) {
                        if (descending) "最新在前" else "最早在前"
                    } else {
                        if (descending) "从大到小" else "从小到大"
                    },
                )
            }
        }
        if (sortBy == ActionRecordSort.WEIGHT_COEFFICIENT) {
            Text(
                "重量系数 = 数值 × 个数 × 组数；未填组数按 1 组计算",
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private val hanLatinTransliterator: Transliterator by lazy { Transliterator.getInstance("Han-Latin") }

internal fun actionMatchesQuery(
    name: String,
    rawQuery: String,
    muscles: List<MuscleSelection> = emptyList(),
): Boolean {
    val query = normalizeSearchText(rawQuery)
    if (query.isEmpty()) return true
    return searchFieldMatches(name, rawQuery, query) ||
        muscles.any { muscle -> searchFieldMatches(muscle.name, rawQuery, query) }
}

private fun searchFieldMatches(name: String, rawQuery: String, query: String): Boolean {
    val pinyin = normalizeSearchText(hanLatinTransliterator.transliterate(name))
    return normalizeSearchText(name).contains(query) ||
        pinyin.contains(query) ||
        fuzzyMatches(name, rawQuery.trim()) ||
        fuzzyMatches(pinyin, query) ||
        fuzzyMatches(pinyinInitials(name), query)
}

internal fun normalizeSearchText(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD).filter { it.isLetterOrDigit() }.lowercase()

private fun fuzzyMatches(name: String, query: String): Boolean {
    var index = 0
    return query.all { char -> name.indexOf(char, index, ignoreCase = true).also { index = it + 1 } >= 0 }
}

private fun pinyinInitials(name: String): String =
    hanLatinTransliterator.transliterate(name).split(Regex("\\s+")).joinToString("") { it.firstOrNull()?.toString().orEmpty() }

/** Formats recent matching muscle groups and the actions that trained them. */
private fun fatigueInfoOf(
    a: ActionSummary,
    allActions: List<ActionSummary>,
    today: LocalDate,
    suppressed: Set<String>,
): String? {
    if (a.name in suppressed) return null
    return fatigueWarningsFor(a, allActions, today)
        .takeIf { it.isNotEmpty() }
        ?.joinToString("\n") { warning ->
            "${warning.muscle.name}：${warning.actions.joinToString("、") { "${it.name}（${it.whenText}）" }}"
        }
}

internal fun formatActionPreviewBadge(summary: ActionSummary): String? {
    val prs = computeActionPrs(summary.records)
    val weightPr = prs.maxWeight
    if (weightPr != null) {
        val unitText = if (weightPr.unit.isNotEmpty()) weightPr.unit else ""
        return "PR ${formatPrNumber(weightPr.value)}$unitText"
    }
    val countPr = prs.maxTotalCount
    if (countPr != null) {
        return "PR ${formatPrNumber(countPr.value)}个"
    }
    return null
}

internal fun formatActionLatestMeta(summary: ActionSummary): String {
    val latest = summary.records.firstOrNull()
    val latestLine = latest?.let(::recordLine).orEmpty()
    return if (latestLine.isNotBlank()) {
        "${summary.addedCount} 条记录 · 最近 $latestLine"
    } else {
        "${summary.addedCount} 条记录"
    }
}

@Composable
internal fun ActionRow(a: ActionSummary, fatigueInfo: String?, onClick: () -> Unit) {
    val prBadge = remember(a) { formatActionPreviewBadge(a) }
    val metaText = remember(a) { formatActionLatestMeta(a) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Icon(Icons.Rounded.FitnessCenter, null, Modifier.padding(10.dp).size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        a.name,
                        modifier = Modifier.weight(1f, fill = false),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (prBadge != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Text(
                                prBadge,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                            )
                        }
                    }
                }
                if (a.muscles.isNotEmpty()) {
                    Text(
                        a.muscles.joinToString("、") { it.name },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    metaText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (fatigueInfo != null) {
                    Text(
                        "相关肌群近期训练过",
                        color = MaterialTheme.colorScheme.tertiary,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.semantics { contentDescription = "疲劳预警：$fatigueInfo" },
                    )
                }
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

private fun recordLine(r: ActionRecord): String {
    val data = buildString {
        r.data?.let { append(fmtNum(it)) }
        append(r.unit)
    }
    val parts = mutableListOf<String>()
    if (data.isNotBlank()) parts += data
    val c = r.count
    val s = r.sets
    if (c != null) parts += if (s == null || s <= 1) "${c}个" else "${c} × ${s}组"
    return parts.joinToString("，")
}

private val chartColors = listOf(
    Color(0xFF1E88E5), Color(0xFF43A047), Color(0xFFE53935),
    Color(0xFFFB8C00), Color(0xFF8E24AA), Color(0xFF00ACC1),
)

@Composable
private fun TrendChart(title: String, series: List<ChartSeries>, yAxisLabel: String) {
    val nonEmpty = series.filter { it.points.isNotEmpty() }
    val textMeasurer = rememberTextMeasurer()
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            if (nonEmpty.isEmpty()) {
                Text("暂无数据", color = MaterialTheme.colorScheme.outline, fontSize = 13.sp)
            } else {
                Canvas(modifier = Modifier.fillMaxWidth().height(200.dp)) {
                    val labelH = 20.dp.toPx()
                    val chartH = size.height - labelH
                    val axisStyle = TextStyle(fontSize = 10.sp, color = Color(0xFF9AA2B1))
                    val gridColor = Color(0xFFE9EDF4)
                    val allDates = nonEmpty.flatMap { it.points.map { p -> p.first } }.distinct().sorted()
                    val dateIndex = allDates.mapIndexed { i, d -> d to i }.toMap()
                    val allY = nonEmpty.flatMap { it.points.map { p -> p.second } }
                    val yMin = allY.minOrNull()!!
                    val yMax = allY.maxOrNull()!!
                    val ySpan = (yMax - yMin).takeIf { it > 0 } ?: 1.0

                    // nice y-axis ticks
                    val rawStep = ySpan / 4.0
                    val mag = 10.0.pow(floor(log10(rawStep)))
                    val norm = rawStep / mag
                    val step = when {
                        norm <= 1 -> mag
                        norm <= 2 -> mag * 2
                        norm <= 5 -> mag * 5
                        else -> mag * 10
                    }
                    val start = floor(yMin / step) * step
                    val ticks = mutableListOf<Double>()
                    var tv = start
                    while (tv <= yMax + step / 1e6 && ticks.size <= 6) {
                        ticks.add(tv)
                        tv += step
                    }
                    val tickMeasured = ticks.map { textMeasurer.measure(fmtTick(it), axisStyle) }
                    val maxTickW = (tickMeasured.maxOfOrNull { it.size.width } ?: 0).toFloat()

                    val unitBand = 24.dp.toPx()
                    val plotLeft = unitBand + maxTickW + 6f
                    val innerW = size.width - plotLeft

                    fun xOf(date: String): Float {
                        val idx = dateIndex[date] ?: 0
                        return if (allDates.size <= 1) plotLeft + innerW / 2f
                        else plotLeft + innerW * idx / (allDates.size - 1).toFloat()
                    }
                    fun yOf(v: Double): Float = (chartH * (1.0 - (v - yMin) / ySpan)).toFloat()

                    // unit label (horizontal, centered over the y-axis number band, at top)
                    val unitStyle = TextStyle(fontSize = 11.sp, color = Color(0xFF9AA2B1))
                    val um = textMeasurer.measure(yAxisLabel, unitStyle)
                    drawText(um, topLeft = Offset((unitBand + plotLeft) / 2f - um.size.width / 2f, 2f))

                    // horizontal grid lines + y-axis numbers
                    ticks.forEachIndexed { i, v ->
                        val y = yOf(v)
                        drawLine(color = gridColor, start = Offset(plotLeft, y), end = Offset(size.width, y), strokeWidth = 1f)
                        val m = tickMeasured[i]
                        val nx = (plotLeft - m.size.width - 4f).coerceAtLeast(unitBand)
                        drawText(m, topLeft = Offset(nx, y - m.size.height / 2f))
                    }

                    nonEmpty.forEachIndexed { si, s ->
                        val color = chartColors[si % chartColors.size]
                        val path = Path()
                        s.points.forEachIndexed { i, p ->
                            val x = xOf(p.first)
                            val y = yOf(p.second)
                            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(path = path, color = color, style = Stroke(width = 3f))
                        s.points.forEach { p ->
                            drawCircle(color = color, radius = 4f, center = Offset(xOf(p.first), yOf(p.second)))
                        }
                    }

                    // baseline + date labels
                    drawLine(color = Color(0xFFE1E4EC), start = Offset(plotLeft, chartH), end = Offset(size.width, chartH), strokeWidth = 1f)
                    allDates.forEach { d ->
                        val label = shortDate(d)
                        val m = textMeasurer.measure(label, axisStyle)
                        val cx = xOf(d)
                        val w = m.size.width.toFloat()
                        val tx = (cx - w / 2f).coerceIn(plotLeft, size.width - w)
                        drawText(m, topLeft = Offset(tx, chartH + 4f))
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(top = 6.dp),
                ) {
                    nonEmpty.forEachIndexed { si, s ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).background(chartColors[si % chartColors.size], CircleShape))
                            Spacer(Modifier.width(4.dp))
                            Text(s.label, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

/** "2026-09-01" -> "9/1" */
private fun shortDate(d: String): String {
    val p = d.split("-")
    return if (p.size == 3) "${p[1].toIntOrNull() ?: p[1]}/${p[2].toIntOrNull() ?: p[2]}" else d
}

/** Axis tick label: up to 1 decimal, trailing ".0" trimmed. */
private fun fmtTick(v: Double): String {
    val r = (v * 10).roundToInt() / 10.0
    return if (r % 1.0 == 0.0) r.toInt().toString() else r.toString()
}
