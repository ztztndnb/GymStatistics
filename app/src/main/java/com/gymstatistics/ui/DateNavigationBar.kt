package com.gymstatistics.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

internal val weekdayLabels = listOf("一", "二", "三", "四", "五", "六", "日")

private fun dateHeaderLabel(date: LocalDate): String =
    if (date == LocalDate.now()) "今天"
    else "${date.year}年${date.monthValue}月${date.dayOfMonth}日"

@Composable
internal fun DatePickerHeader(selectedDate: LocalDate, visibleWeekStart: LocalDate, onOpenCalendar: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenCalendar)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        Column(Modifier.weight(1f)) {
            Text("${selectedDate.year}年${selectedDate.monthValue}月", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                dateHeaderLabel(selectedDate),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.width(4.dp))
        Text("▾", color = MaterialTheme.colorScheme.outline, fontSize = 14.sp)
    }
    Text(
        weekRangeLabel(visibleWeekStart),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        color = MaterialTheme.colorScheme.outline,
        fontSize = 12.sp,
    )
}

private fun weekRangeLabel(date: LocalDate): String {
    val start = weekStart(date)
    val end = start.plusDays(6)
    return "${start.monthValue}月${start.dayOfMonth}日 - ${end.monthValue}月${end.dayOfMonth}日"
}

@Composable
internal fun WeekDayBar(
    selectedDate: LocalDate,
    visibleWeekStart: LocalDate,
    revision: Long,
    trainedDates: Set<String> = emptySet(),
    onSelect: (LocalDate) -> Unit,
    onPage: (Long, Int) -> Unit,
) {
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var dragDirection by remember { mutableStateOf(0) }
    var isSettling by remember { mutableStateOf(false) }
    val settleOffset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val currentOnPage by rememberUpdatedState(onPage)
    val currentRevision by rememberUpdatedState(revision)
    val selectDate: (LocalDate) -> Unit = { date ->
        if (isSettling) {
            isSettling = false
            dragOffset = 0f
            dragDirection = 0
        }
        onSelect(date)
    }
    BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).clipToBounds()) {
        val pageWidth = with(LocalDensity.current) { maxWidth.toPx() }
        val offset = if (isSettling) settleOffset.value else dragOffset
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(pageWidth) {
                    val velocityTracker = VelocityTracker()
                    var dragStartedRevision = currentRevision
                    detectHorizontalDragGestures(
                        onDragStart = {
                            dragOffset = 0f
                            dragDirection = 0
                            dragStartedRevision = currentRevision
                            velocityTracker.resetTracking()
                        },
                        onDragEnd = {
                            val direction = dragDirection
                            val expectedRevision = dragStartedRevision
                            val forwardDistance = -dragOffset * direction
                            val forwardVelocity = -velocityTracker.calculateVelocity().x * direction
                            val commit = direction != 0 &&
                                forwardVelocity > -MIN_FLING_VELOCITY &&
                                (forwardDistance >= pageWidth * 0.25f || forwardVelocity >= MIN_FLING_VELOCITY)
                            val target = if (commit) -direction * pageWidth else 0f
                            velocityTracker.resetTracking()
                            scope.launch {
                                isSettling = true
                                settleOffset.snapTo(dragOffset)
                                settleOffset.animateTo(target, tween(220))
                                if (commit) currentOnPage(expectedRevision, direction)
                                dragOffset = 0f
                                dragDirection = 0
                                settleOffset.snapTo(0f)
                                isSettling = false
                            }
                        },
                        onDragCancel = {
                            velocityTracker.resetTracking()
                            scope.launch {
                                isSettling = true
                                settleOffset.snapTo(dragOffset)
                                settleOffset.animateTo(0f, tween(220))
                                dragOffset = 0f
                                dragDirection = 0
                                settleOffset.snapTo(0f)
                                isSettling = false
                            }
                        },
                    ) { change, amount ->
                        change.consume()
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        dragOffset = (dragOffset + amount).coerceIn(-pageWidth, pageWidth)
                        if (dragOffset != 0f) dragDirection = if (dragOffset < 0f) 1 else -1
                    }
                },
        ) {
            if (dragDirection != 0) {
                WeekDateCells(
                    start = visibleWeekStart.plusWeeks(dragDirection.toLong()),
                    selectedDate = selectedDate,
                    trainedDates = trainedDates,
                    onSelect = selectDate,
                    modifier = Modifier.fillMaxWidth().graphicsLayer { translationX = offset + pageWidth * dragDirection },
                )
            }
            WeekDateCells(
                start = visibleWeekStart,
                selectedDate = selectedDate,
                trainedDates = trainedDates,
                onSelect = selectDate,
                modifier = Modifier.fillMaxWidth().graphicsLayer { translationX = offset },
            )
        }
    }
}

@Composable
private fun WeekDateCells(
    start: LocalDate,
    selectedDate: LocalDate,
    trainedDates: Set<String> = emptySet(),
    onSelect: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val today = LocalDate.now()
    val selectedIndex = ChronoUnit.DAYS.between(start, selectedDate).toInt()
    Column(modifier = modifier) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val cellWidth = maxWidth / 7
            if (selectedIndex in 0..6) {
                val highlightX = (cellWidth - 34.dp) / 2 + cellWidth * selectedIndex
                val animatedHighlightX by animateDpAsState(
                    targetValue = highlightX,
                    animationSpec = tween(durationMillis = 260),
                    label = "selected date highlight",
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .offset(x = animatedHighlightX)
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                repeat(7) { i ->
                    val d = start.plusDays(i.toLong())
                    val isSelected = d == selectedDate
                    val isToday = d == today
                    Column(
                        modifier = Modifier.weight(1f).clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onSelect(d) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            weekdayLabels[i],
                            fontSize = 12.sp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outline,
                        )
                        Spacer(Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(if (isToday && !isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                d.dayOfMonth.toString(),
                                color = when {
                                    isSelected -> MaterialTheme.colorScheme.onPrimary
                                    isToday -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 14.sp,
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(3.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            repeat(7) { i ->
                val d = start.plusDays(i.toLong())
                val hasWorkout = d.toString() in trainedDates
                val isSelected = d == selectedDate
                Box(
                    modifier = Modifier.weight(1f).height(5.dp).clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onSelect(d) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (hasWorkout) {
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                                ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun MonthCalendarDialog(
    initial: LocalDate,
    onDismiss: () -> Unit,
    onSelect: (LocalDate) -> Unit,
) {
    var ym by remember { mutableStateOf(YearMonth.from(initial)) }
    val today = LocalDate.now()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { ym = ym.minusMonths(1) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "上个月")
                }
                Text(
                    "${ym.year}年${ym.monthValue}月",
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                )
                IconButton(onClick = { ym = ym.plusMonths(1) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "下个月")
                }
            }
        },
        text = {
            Column {
                Row(modifier = Modifier.fillMaxWidth()) {
                    weekdayLabels.forEach {
                        Text(
                            it,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.outline,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))

                val first = ym.atDay(1)
                val leading = first.dayOfWeek.value - 1
                val total = ym.lengthOfMonth()
                val cellCount = ((leading + total + 6) / 7) * 7

                for (r in 0 until cellCount / 7) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        for (c in 0 until 7) {
                            val idx = r * 7 + c
                            val dayNum = idx - leading + 1
                            Box(
                                modifier = Modifier.weight(1f).aspectRatio(1f).padding(2.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (dayNum in 1..total) {
                                    val d = ym.atDay(dayNum)
                                    val isSelected = d == initial
                                    val isToday = d == today
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(
                                                when {
                                                    isSelected -> MaterialTheme.colorScheme.primary
                                                    isToday -> MaterialTheme.colorScheme.primaryContainer
                                                    else -> Color.Transparent
                                                }
                                            )
                                            .clickable { onSelect(d) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            dayNum.toString(),
                                            color = when {
                                                isSelected -> MaterialTheme.colorScheme.onPrimary
                                                isToday -> MaterialTheme.colorScheme.primary
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                                            fontSize = 14.sp,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("选中日期更新下方记录", fontSize = 12.sp, color = MaterialTheme.colorScheme.outline)
                    TextButton(onClick = { ym = YearMonth.now() }) { Text("回今天") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
