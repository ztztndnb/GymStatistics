package com.gymstatistics.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.gymstatistics.data.ExerciseRecord
import com.gymstatistics.data.PlannedExercise
import com.gymstatistics.data.SessionRecord
import com.gymstatistics.data.TrainingPlan
import com.gymstatistics.data.WorkoutMode
import com.gymstatistics.data.completedPlanExerciseIds
import com.gymstatistics.data.displayOrderForManualMode
import com.gymstatistics.data.planDayIndex
import java.time.LocalDate

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun WorkoutDayContent(
    date: LocalDate,
    sessions: List<SessionRecord>,
    modifier: Modifier = Modifier,
    onEdit: (ExerciseRecord) -> Unit,
    onDelete: (String) -> Unit,
    onOpenAction: (String) -> Unit,
    onReorder: (String, Int) -> Unit,
) {
    val session = sessions.firstOrNull { it.date == date.toString() }
    val dayExercises = displayOrderForManualMode(session?.exercises.orEmpty())
    val listState = rememberLazyListState()
    var activeDraggedId by remember(date) { mutableStateOf<String?>(null) }
    val fallbackRowHeightPx = with(LocalDensity.current) { 72.dp.toPx() }
    if (dayExercises.isEmpty()) {
        GymEmptyState(
            icon = Icons.Rounded.FitnessCenter,
            title = "这一天没有训练记录",
            subtitle = "点击下方“记录动作”记下今天的训练",
            modifier = modifier,
        )
    } else {
        Column(modifier = modifier) {
            session?.note?.takeIf { it.isNotBlank() }?.let { note ->
                Text(note, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.outline, fontSize = 13.sp)
            }
            val duplicateKeys = dayExercises
                .groupingBy { it.id.ifEmpty { it.name } }
                .eachCount()
                .filterValues { it > 1 }
                .keys
            LazyColumn(state = listState, modifier = Modifier.weight(1f)) {
                itemsIndexed(dayExercises, key = { index, exercise ->
                    val base = exercise.id.ifEmpty { exercise.name }
                    if (base in duplicateKeys) "$base#$index" else base
                }) { _, ex ->
                    ActionItemCard(
                        exercise = ex,
                        modifier = if (ex.id == activeDraggedId) Modifier else Modifier.animateItem(),
                        onEdit = { onEdit(ex) },
                        onDelete = { onDelete(ex.id) },
                        onOpenAction = { onOpenAction(ex.name) },
                        onMove = if (ex.plannedExerciseId == null) {
                            { direction ->
                                val currentIndex = dayExercises.indexOfFirst { it.id == ex.id }
                                val targetIndex = currentIndex + direction
                                val manualCount = dayExercises.count { it.plannedExerciseId == null }
                                if (currentIndex < 0 || targetIndex !in 0 until manualCount) {
                                    0f
                                } else {
                                    val movedDistance = listState.layoutInfo.visibleItemsInfo
                                        .firstOrNull { it.index == targetIndex }?.size?.toFloat()
                                        ?: fallbackRowHeightPx
                                    onReorder(ex.id, direction)
                                    movedDistance
                                }
                            }
                        } else {
                            null
                        },
                        onDraggingChanged = { dragging ->
                            activeDraggedId = if (dragging) ex.id else null
                        },
                    )
                }
            }
        }
    }
}

internal fun trainedDateKeys(sessions: List<SessionRecord>): Set<String> =
    sessions.asSequence()
        .filter { session -> session.date.isNotBlank() && session.exercises.any { it.name.isNotBlank() } }
        .map { it.date }
        .toSet()

internal fun formatDayTrainingSubtitle(exercises: List<ExerciseRecord>): String {
    if (exercises.isEmpty()) return "0 个动作"
    val totalSets = exercises.sumOf { (it.sets ?: 1).coerceAtLeast(0) }
    return "${exercises.size} 个动作 · $totalSets 组"
}

internal fun planProgressFraction(total: Int, completed: Int): Float =
    if (total <= 0) 0f else (completed.toFloat() / total.toFloat()).coerceIn(0f, 1f)

@Composable
internal fun DayModeContent(
    mode: WorkoutMode,
    onModeChange: (WorkoutMode) -> Unit,
    date: LocalDate,
    sessions: List<SessionRecord>,
    plan: TrainingPlan?,
    modifier: Modifier = Modifier,
    onEdit: (ExerciseRecord) -> Unit,
    onDelete: (String) -> Unit,
    onOpenAction: (String) -> Unit,
    onReorderManual: (String, Int) -> Unit,
    onCompletePlan: (String) -> Unit,
    onCancelComplete: (String) -> Unit,
    onOpenPlan: () -> Unit = {},
) {
    Column(modifier) {
        val exercises = sessions.firstOrNull { it.date == date.toString() }?.exercises.orEmpty()
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("当天训练", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(formatDayTrainingSubtitle(exercises), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = { onModeChange(if (mode == WorkoutMode.MANUAL) WorkoutMode.PLAN else WorkoutMode.MANUAL) }) {
                Text(if (mode == WorkoutMode.MANUAL) "手动模式" else "计划模式", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (mode == WorkoutMode.MANUAL) {
            WorkoutDayContent(
                date = date,
                sessions = sessions,
                modifier = Modifier.fillMaxWidth().weight(1f),
                onEdit = onEdit,
                onDelete = onDelete,
                onOpenAction = onOpenAction,
                onReorder = onReorderManual,
            )
        } else {
            PlannedDayContent(
                date = date,
                sessions = sessions,
                plan = plan,
                modifier = Modifier.fillMaxWidth().weight(1f),
                onComplete = onCompletePlan,
                onCancelComplete = onCancelComplete,
                onOpenPlan = onOpenPlan,
            )
        }
    }
}

@Composable
private fun PlannedDayContent(
    date: LocalDate,
    sessions: List<SessionRecord>,
    plan: TrainingPlan?,
    modifier: Modifier = Modifier,
    onComplete: (String) -> Unit,
    onCancelComplete: (String) -> Unit,
    onOpenPlan: () -> Unit = {},
) {
    val day = plan?.days?.firstOrNull { it.weekday == planDayIndex(date) }
    val completed = completedPlanExerciseIds(sessions.firstOrNull { it.date == date.toString() })
    val pendingExercises = day?.exercises?.filterNot { it.id in completed }.orEmpty()
    val completedExercises = day?.exercises?.filter { it.id in completed }.orEmpty()
    var completedExpanded by remember(date) { mutableStateOf(false) }
    if (day == null || (day.exercises.isEmpty() && !day.restDay)) {
        GymEmptyState(
            icon = Icons.Rounded.CalendarMonth,
            title = "这一天还没有训练计划",
            subtitle = "在训练计划页安排好每周动作后，即可按计划一键打卡",
            actionLabel = "去编辑训练计划",
            onAction = onOpenPlan,
            modifier = modifier,
        )
        return
    }
    Column(modifier = modifier) {
        val totalPlanned = day.exercises.size
        val completedCount = completedExercises.size
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                if (day.restDay) "${planWeekdayLabel(day.weekday)}（休息日）" else "${planWeekdayLabel(day.weekday)}（计划动作）",
                color = MaterialTheme.colorScheme.outline,
                fontSize = 13.sp,
            )
            if (!day.restDay && totalPlanned > 0) {
                Text(
                    "已完成 $completedCount / $totalPlanned",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        if (!day.restDay && totalPlanned > 0) {
            val progress by animateFloatAsState(
                targetValue = planProgressFraction(totalPlanned, completedCount),
                animationSpec = tween(260),
                label = "plan-progress",
            )
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 8.dp)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                strokeCap = StrokeCap.Round,
            )
        }
        LazyColumn(modifier = Modifier.weight(1f)) {
            itemsIndexed(pendingExercises, key = { index, exercise -> "pending-${exercise.id}#$index" }) { _, exercise ->
                PlannedExerciseCard(
                    exercise = exercise,
                    completed = false,
                    onComplete = { onComplete(exercise.id) },
                    onCancelComplete = { onCancelComplete(exercise.id) },
                )
            }
            if (completedExercises.isNotEmpty()) {
                item(key = "completed-plan-group") {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = gymCardColors(),
                    ) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { completedExpanded = !completedExpanded }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("已完成动作", fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${completedExercises.size} 个动作已收起",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.outline,
                                    )
                                }
                                Icon(
                                    if (completedExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                    contentDescription = if (completedExpanded) "收起已完成动作" else "展开已完成动作",
                                )
                            }
                            AnimatedVisibility(
                                visible = completedExpanded,
                                enter = expandVertically(),
                                exit = shrinkVertically(),
                            ) {
                                Column {
                                    completedExercises.forEach { exercise ->
                                        PlannedExerciseCard(
                                            exercise = exercise,
                                            completed = true,
                                            onComplete = { onComplete(exercise.id) },
                                            onCancelComplete = { onCancelComplete(exercise.id) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlannedExerciseCard(
    exercise: PlannedExercise,
    completed: Boolean,
    onComplete: () -> Unit,
    onCancelComplete: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
        shape = RoundedCornerShape(16.dp),
        colors = gymCardColors(),
    ) {
        if (completed) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("✓", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                Text(exercise.name, modifier = Modifier.weight(1f).padding(start = 8.dp), color = MaterialTheme.colorScheme.outline)
                Text("已完成", color = MaterialTheme.colorScheme.primary, fontSize = 12.sp)
                TextButton(onClick = onCancelComplete) { Text("取消完成") }
            }
        } else {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(exercise.name, fontWeight = FontWeight.SemiBold)
                    Text(
                        exerciseLine(exercise),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    exercise.note.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                    }
                }
                Button(onClick = onComplete) { Text("完成并记录") }
            }
        }
    }
}

@Composable
internal fun WorkoutModeSwitch(
    selected: WorkoutMode,
    onSelected: (WorkoutMode) -> Unit,
    horizontalPadding: Dp = 16.dp,
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 6.dp)
            .height(56.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Box(Modifier.fillMaxWidth().padding(4.dp)) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val segmentWidth = maxWidth / 2
                val selectedX by animateDpAsState(
                    targetValue = if (selected == WorkoutMode.MANUAL) 0.dp else segmentWidth,
                    animationSpec = tween(220),
                    label = "workout-mode-slider",
                )
                Box(
                    modifier = Modifier
                        .offset(x = selectedX)
                        .width(segmentWidth)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primary),
                )
                Row(modifier = Modifier.fillMaxSize()) {
                    TextButton(onClick = { onSelected(WorkoutMode.MANUAL) }, modifier = Modifier.weight(1f).fillMaxHeight()) {
                        Text("手动模式", color = if (selected == WorkoutMode.MANUAL) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { onSelected(WorkoutMode.PLAN) }, modifier = Modifier.weight(1f).fillMaxHeight()) {
                        Text("计划模式", color = if (selected == WorkoutMode.PLAN) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
internal fun Modifier.reorderHandle(
    onMove: (Int) -> Float,
    onDragOffsetChanged: (Float) -> Unit,
    onDraggingChanged: (Boolean) -> Unit,
): Modifier {
    val thresholdPx = with(LocalDensity.current) { 32.dp.toPx() }
    val currentOnMove by rememberUpdatedState(onMove)
    val currentOnDragOffsetChanged by rememberUpdatedState(onDragOffsetChanged)
    val currentOnDraggingChanged by rememberUpdatedState(onDraggingChanged)
    return pointerInput(Unit) {
        var accumulated = 0f
        var dragOffset = 0f
        detectDragGesturesAfterLongPress(
            onDragStart = {
                accumulated = 0f
                dragOffset = 0f
                currentOnDragOffsetChanged(0f)
                currentOnDraggingChanged(true)
            },
            onDragEnd = {
                currentOnDraggingChanged(false)
                accumulated = 0f
            },
            onDragCancel = {
                currentOnDraggingChanged(false)
                accumulated = 0f
            },
            onDrag = { change, amount ->
                change.consume()
                dragOffset += amount.y
                accumulated += amount.y
                currentOnDragOffsetChanged(dragOffset)
                if (accumulated >= thresholdPx) {
                    val movedDistance = currentOnMove(1)
                    dragOffset -= movedDistance
                    currentOnDragOffsetChanged(dragOffset)
                    accumulated -= thresholdPx
                } else if (accumulated <= -thresholdPx) {
                    val movedDistance = currentOnMove(-1)
                    dragOffset += movedDistance
                    currentOnDragOffsetChanged(dragOffset)
                    accumulated += thresholdPx
                }
            },
        )
    }
}

@Composable
internal fun DragHandle(
    onMove: (Int) -> Float,
    onDragOffsetChanged: (Float) -> Unit = {},
    onDraggingChanged: (Boolean) -> Unit = {},
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .reorderHandle(onMove, onDragOffsetChanged, onDraggingChanged)
            .semantics { contentDescription = "拖动排序" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.DragHandle, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
    }
}

@Composable
private fun ActionItemCard(
    exercise: ExerciseRecord,
    modifier: Modifier = Modifier,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onOpenAction: () -> Unit,
    onMove: ((Int) -> Float)? = null,
    onDraggingChanged: (Boolean) -> Unit = {},
) {
    var showActions by remember { mutableStateOf(false) }
    var isDragging by remember(exercise.id) { mutableStateOf(false) }
    var dragOffset by remember(exercise.id) { mutableFloatStateOf(0f) }
    val scale by animateFloatAsState(
        targetValue = if (isDragging) 1.04f else 1f,
        animationSpec = tween(140),
        label = "action-drag-scale",
    )
    val elevation by animateFloatAsState(
        targetValue = if (isDragging) 12f else 0f,
        animationSpec = tween(140),
        label = "action-drag-elevation",
    )
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 2.dp)
            .clickable(onClick = onEdit)
            .zIndex(if (isDragging) 1f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationY = if (isDragging) dragOffset else 0f
                shadowElevation = elevation
            },
        shape = RoundedCornerShape(if (isDragging) 16.dp else 12.dp),
        colors = if (isDragging) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 1f))
        } else {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        },
    ) {
        Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Icon(Icons.Rounded.FitnessCenter, null, Modifier.padding(9.dp).size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(exercise.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    if (exercise.plannedExerciseId != null) {
                        Text(
                            "计划",
                            modifier = Modifier.padding(start = 8.dp),
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 11.sp,
                        )
                    }
                }
                val summary = exerciseLine(exercise)
                if (summary.isNotBlank()) {
                    Text(
                        summary,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                if (exercise.muscles.isNotEmpty()) {
                    Text(
                        exercise.muscles.joinToString("、") { it.name },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                exercise.note.takeIf { it.isNotBlank() }?.let { note ->
                    Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                }
            }
            Box {
                IconButton(onClick = { showActions = true }, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Filled.MoreVert, "动作操作")
                }
                DropdownMenu(showActions, { showActions = false }) {
                    DropdownMenuItem(text = { Text("编辑") }, onClick = { showActions = false; onEdit() })
                    DropdownMenuItem(text = { Text("在动作库中查看") }, onClick = { showActions = false; onOpenAction() })
                    DropdownMenuItem(text = { Text("删除") }, onClick = { showActions = false; onDelete() })
                }
            }
            onMove?.let {
                DragHandle(
                    onMove = it,
                    onDragOffsetChanged = { dragOffset = it },
                    onDraggingChanged = {
                        isDragging = it
                        onDraggingChanged(it)
                    },
                )
            }
        }
    }
}
