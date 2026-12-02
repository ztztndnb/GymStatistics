package com.gymstatistics.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InteractiveLineChartTest {

    @Test
    fun singlePointCentersHorizontallyAndEmptyReturnsEmpty() {
        assertEquals(emptyList<Float>(), chartPointXPositions(emptyList(), widthPx = 300f, insetPx = 10f))
        assertEquals(listOf(150f), chartPointXPositions(listOf(20_000L), widthPx = 300f, insetPx = 10f))
    }

    @Test
    fun multiplePointsScaleProportionallyToDateSpan() {
        val positions = chartPointXPositions(
            epochDays = listOf(100L, 102L, 110L),
            widthPx = 220f,
            insetPx = 10f,
        )
        assertEquals(3, positions.size)
        assertEquals(10f, positions[0], 0.01f)
        assertEquals(50f, positions[1], 0.01f)
        assertEquals(210f, positions[2], 0.01f)
    }

    @Test
    fun nearestPointIndexMatchesClosestCoordinateAndPrefersNewerOnTie() {
        assertNull(nearestChartPointIndex(50f, emptyList()))

        val xs = listOf(10f, 50f, 210f)
        assertEquals(0, nearestChartPointIndex(0f, xs))
        assertEquals(0, nearestChartPointIndex(20f, xs))
        assertEquals(1, nearestChartPointIndex(30f, xs)) // exact midpoint between 10 and 50 -> prefers index 1
        assertEquals(1, nearestChartPointIndex(100f, xs))
        assertEquals(2, nearestChartPointIndex(130f, xs)) // exact midpoint between 50 and 210 -> prefers index 2
        assertEquals(2, nearestChartPointIndex(500f, xs))
    }
}
