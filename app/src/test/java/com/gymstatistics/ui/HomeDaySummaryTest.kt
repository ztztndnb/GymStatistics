package com.gymstatistics.ui

import com.gymstatistics.data.ExerciseRecord
import com.gymstatistics.data.SessionRecord
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeDaySummaryTest {

    @Test
    fun trainedDateKeysExcludesEmptySessionsAndBlankNames() {
        val sessions = listOf(
            SessionRecord(id = "s1", date = "2026-12-01", exercises = listOf(ExerciseRecord("卧推", id = "e1"))),
            SessionRecord(id = "s2", date = "2026-12-02", exercises = emptyList()),
            SessionRecord(id = "s3", date = "2026-12-03", exercises = listOf(ExerciseRecord("   ", id = "e2"))),
            SessionRecord(id = "s4", date = "", exercises = listOf(ExerciseRecord("深蹲", id = "e3"))),
            SessionRecord(id = "s5", date = "2026-12-04", exercises = listOf(ExerciseRecord("深蹲", id = "e4"))),
        )
        assertEquals(setOf("2026-12-01", "2026-12-04"), trainedDateKeys(sessions))
    }

    @Test
    fun formatDayTrainingSubtitleCountsActionsAndSetsWithDefaultOneSet() {
        assertEquals("0 个动作", formatDayTrainingSubtitle(emptyList()))
        assertEquals(
            "2 个动作 · 5 组",
            formatDayTrainingSubtitle(
                listOf(
                    ExerciseRecord("卧推", id = "e1", sets = 4),
                    ExerciseRecord("引体向上", id = "e2", sets = null),
                ),
            ),
        )
    }

    @Test
    fun planProgressFractionClampsBoundsSafely() {
        assertEquals(0f, planProgressFraction(0, 0), 0.001f)
        assertEquals(0.5f, planProgressFraction(4, 2), 0.001f)
        assertEquals(1f, planProgressFraction(4, 6), 0.001f)
        assertEquals(0f, planProgressFraction(4, -1), 0.001f)
    }
}
