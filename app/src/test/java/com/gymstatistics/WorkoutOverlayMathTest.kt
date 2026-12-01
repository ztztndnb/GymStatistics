package com.gymstatistics

import org.junit.Assert.assertEquals
import org.junit.Test

class WorkoutOverlayMathTest {

    @Test
    fun clampsOffsetsInsideDisplayBoundsAfterRotation() {
        assertEquals(0, clampOverlayOffset(offset = -40, maxOffset = 800))
        assertEquals(800, clampOverlayOffset(offset = 1500, maxOffset = 800))
        assertEquals(0, clampOverlayOffset(offset = 200, maxOffset = -10))
    }

    @Test
    fun snapsNearEitherEdgeOnlyWhenSnappingIsEnabled() {
        assertEquals(0, clampOverlayOffset(offset = 45, maxOffset = 1000, snapDistance = 60, snap = true))
        assertEquals(1000, clampOverlayOffset(offset = 955, maxOffset = 1000, snapDistance = 60, snap = true))
        assertEquals(400, clampOverlayOffset(offset = 400, maxOffset = 1000, snapDistance = 60, snap = true))
        assertEquals(45, clampOverlayOffset(offset = 45, maxOffset = 1000, snapDistance = 60, snap = false))
    }
}
