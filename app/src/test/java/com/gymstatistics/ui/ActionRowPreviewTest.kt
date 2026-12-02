package com.gymstatistics.ui

import com.gymstatistics.data.ActionRecord
import com.gymstatistics.data.ActionSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ActionRowPreviewTest {

    @Test
    fun `formatActionPreviewBadge returns unified kg PR across kg and lbs records`() {
        val summary = ActionSummary(
            name = "卧推",
            records = listOf(
                ActionRecord(date = "2026-04-10", data = 80.0, unit = "kg", count = 8, sets = 4),
                ActionRecord(date = "2026-04-08", data = 200.0, unit = "lbs", count = 5, sets = 3),
            ),
        )
        assertEquals("PR 90.72kg", formatActionPreviewBadge(summary))
    }

    @Test
    fun `formatActionPreviewBadge falls back to total reps for bodyweight actions`() {
        val summary = ActionSummary(
            name = "引体向上",
            records = listOf(
                ActionRecord(date = "2026-04-10", data = null, unit = "", count = 15, sets = 4),
                ActionRecord(date = "2026-04-08", data = null, unit = "", count = 10, sets = 4),
            ),
        )
        assertEquals("PR 60个", formatActionPreviewBadge(summary))
    }

    @Test
    fun `formatActionPreviewBadge returns null when no numeric metrics exist`() {
        val summary = ActionSummary(
            name = "拉伸放松",
            records = listOf(
                ActionRecord(date = "2026-04-10", data = null, unit = "", count = null, sets = null),
            ),
        )
        assertNull(formatActionPreviewBadge(summary))
    }

    @Test
    fun `formatActionLatestMeta appends latest record summary when available`() {
        val summary = ActionSummary(
            name = "卧推",
            records = listOf(
                ActionRecord(date = "2026-04-10", data = 80.0, unit = "kg", count = 8, sets = 4),
                ActionRecord(date = "2026-04-08", data = 75.0, unit = "kg", count = 10, sets = 3),
            ),
        )
        assertEquals("2 条记录 · 最近 80kg，8 × 4组", formatActionLatestMeta(summary))
    }

    @Test
    fun `formatActionLatestMeta falls back to record count only when latest record has no values`() {
        val summary = ActionSummary(
            name = "拉伸放松",
            records = listOf(
                ActionRecord(date = "2026-04-10", data = null, unit = "", count = null, sets = null),
            ),
        )
        assertEquals("1 条记录", formatActionLatestMeta(summary))
    }
}
