package com.gymstatistics.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class AppStateSaversTest {

    @Test
    fun roundTripsNavigationStateAndFallsBackOnUnknownScreen() {
        val original = AppNavigationState(screen = Screen.HISTORY, historyAction = "杠铃卧推")
        assertEquals(original, decodeNavigationState(encodeNavigationState(original)))

        val statsAction = AppNavigationState(screen = Screen.STATS, historyAction = "深蹲")
        assertEquals(statsAction, decodeNavigationState(encodeNavigationState(statsAction)))

        assertEquals(AppNavigationState(), decodeNavigationState(listOf("UNKNOWN_SCREEN", null)))
        assertEquals(AppNavigationState(), decodeNavigationState(emptyList()))
    }

    @Test
    fun roundTripsWeekNavigationAndHandlesMalformedSavedState() {
        val date = LocalDate.of(2026, 12, 2)
        val state = WeekNavigation(date).page(-2)
        assertEquals(state, decodeWeekNavigation(encodeWeekNavigation(state)))

        val fallback = LocalDate.of(2026, 12, 1)
        assertEquals(WeekNavigation(fallback), decodeWeekNavigation(emptyList(), fallbackDate = fallback))
        assertEquals(
            WeekNavigation(date),
            decodeWeekNavigation(listOf(date.toEpochDay()), fallbackDate = fallback),
        )
    }
}
