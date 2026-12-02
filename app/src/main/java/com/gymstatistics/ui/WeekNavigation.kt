package com.gymstatistics.ui

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import java.time.LocalDate

/** The viewed week can move independently of the date whose workout is displayed. */
internal data class WeekNavigation(
    val selectedDate: LocalDate,
    val visibleWeekStart: LocalDate = weekStart(selectedDate),
    val revision: Long = 0L,
) {
    val isSelectedVisible: Boolean
        get() = !selectedDate.isBefore(visibleWeekStart) && selectedDate.isBefore(visibleWeekStart.plusWeeks(1))

    fun page(weeks: Int): WeekNavigation = copy(
        visibleWeekStart = visibleWeekStart.plusWeeks(weeks.toLong()),
        revision = revision + 1,
    )

    fun pageIfRevision(expectedRevision: Long, weeks: Int): WeekNavigation =
        if (revision == expectedRevision) page(weeks) else this

    fun select(date: LocalDate): WeekNavigation = WeekNavigation(date, revision = revision + 1)
}

/** Monday-based start of the week containing [date]. */
internal fun weekStart(date: LocalDate): LocalDate = date.minusDays((date.dayOfWeek.value - 1).toLong())

internal fun encodeWeekNavigation(state: WeekNavigation): List<Long> =
    listOf(state.selectedDate.toEpochDay(), state.visibleWeekStart.toEpochDay(), state.revision)

internal fun decodeWeekNavigation(
    saved: List<Any?>,
    fallbackDate: LocalDate = LocalDate.now(),
): WeekNavigation {
    val selectedEpoch = (saved.getOrNull(0) as? Number)?.toLong() ?: return WeekNavigation(fallbackDate)
    val selectedDate = LocalDate.ofEpochDay(selectedEpoch)
    val visibleWeekStart = (saved.getOrNull(1) as? Number)?.toLong()?.let(LocalDate::ofEpochDay) ?: weekStart(selectedDate)
    val revision = (saved.getOrNull(2) as? Number)?.toLong() ?: 0L
    return WeekNavigation(selectedDate = selectedDate, visibleWeekStart = visibleWeekStart, revision = revision)
}

internal val WeekNavigationSaver: Saver<WeekNavigation, Any> = listSaver(
    save = { encodeWeekNavigation(it) },
    restore = { decodeWeekNavigation(it) },
)

internal val LocalDateSaver: Saver<LocalDate, Long> = Saver(
    save = { it.toEpochDay() },
    restore = { LocalDate.ofEpochDay(it) },
)
