package com.gymstatistics.data

import org.junit.Assert.assertEquals
import org.junit.Test

class WorkoutPreferencesTest {

    @Test
    fun parsesAndSerializesWorkoutModeWithManualDefault() {
        assertEquals(WorkoutMode.MANUAL, parseWorkoutMode(null))
        assertEquals(WorkoutMode.MANUAL, parseWorkoutMode(""))
        assertEquals(WorkoutMode.MANUAL, parseWorkoutMode("unknown"))
        assertEquals(WorkoutMode.MANUAL, parseWorkoutMode("manual"))
        assertEquals(WorkoutMode.PLAN, parseWorkoutMode("plan"))
        assertEquals(WorkoutMode.PLAN, parseWorkoutMode("  PLAN  "))

        assertEquals("MANUAL", serializeWorkoutMode(WorkoutMode.MANUAL))
        assertEquals("PLAN", serializeWorkoutMode(WorkoutMode.PLAN))
    }
}
