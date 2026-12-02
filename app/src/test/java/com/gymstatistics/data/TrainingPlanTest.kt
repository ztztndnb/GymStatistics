package com.gymstatistics.data

import kotlinx.serialization.decodeFromString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TrainingPlanTest {
    @Test
    fun oldWorkoutJsonDecodesWithoutPlanFields() {
        val data = AppJson.json.decodeFromString<WorkoutData>("{\"sessions\":[]}")

        assertNull(data.trainingPlan)
        assertNull(ExerciseRecord("卧推").plannedExerciseId)
    }

    @Test
    fun dateMapsToMondayThroughSundayPlanIndex() {
        assertEquals(1, planDayIndex(LocalDate.parse("2026-09-21")))
        assertEquals(7, planDayIndex(LocalDate.parse("2026-09-27")))
    }

    @Test
    fun completedPlanIdsComeFromLinkedExercisesOnTheSelectedDate() {
        val session = SessionRecord(
            id = "s1",
            date = "2026-09-21",
            exercises = listOf(ExerciseRecord("卧推", plannedExerciseId = "p1")),
        )

        assertTrue(completedPlanExerciseIds(session).contains("p1"))
        assertFalse(completedPlanExerciseIds(session).contains("p2"))
    }

    @Test
    fun copiedDayGetsIndependentPlanExerciseIds() {
        val source = TrainingPlanDay(
            weekday = 1,
            exercises = listOf(PlannedExercise(id = "p1", name = "卧推")),
        )

        val copied = copyPlanDay(source, targetWeekday = 4)

        assertEquals(4, copied.weekday)
        assertNotEquals("p1", copied.exercises.single().id)
    }

    @Test
    fun copyPlanDayToWeekdaysSupportsMultipleTargetsWithUniqueIdsAndIgnoresInvalid() {
        val plan = TrainingPlan(
            days = (1..7).map { weekday ->
                if (weekday == 1) {
                    TrainingPlanDay(
                        weekday = 1,
                        exercises = listOf(PlannedExercise(id = "src-1", name = "卧推", data = 80.0, unit = "kg", count = 8, sets = 4)),
                    )
                } else {
                    TrainingPlanDay(weekday = weekday)
                }
            },
        )

        val updated = copyPlanDayToWeekdays(plan, sourceWeekday = 1, targetWeekdays = setOf(1, 4, 6, 99))
        val day1 = updated.days.first { it.weekday == 1 }
        val day2 = updated.days.first { it.weekday == 2 }
        val day4 = updated.days.first { it.weekday == 4 }
        val day6 = updated.days.first { it.weekday == 6 }

        assertEquals("src-1", day1.exercises.single().id)
        assertTrue(day2.exercises.isEmpty())
        assertEquals("卧推", day4.exercises.single().name)
        assertEquals("卧推", day6.exercises.single().name)
        assertNotEquals("src-1", day4.exercises.single().id)
        assertNotEquals("src-1", day6.exercises.single().id)
        assertNotEquals(day4.exercises.single().id, day6.exercises.single().id)
    }

    @Test
    fun plannedRecordKeepsPlanIdAndUsesNewActualId() {
        val record = exerciseRecordForPlan(
            PlannedExercise(id = "p1", name = "卧推"),
            actualId = "actual-1",
        )

        assertEquals("p1", record.plannedExerciseId)
        assertEquals("actual-1", record.id)
    }

    @Test
    fun completingAlreadyLinkedPlanActionIsDetectedBeforeAppending() {
        val session = SessionRecord(
            "s1",
            "2026-09-21",
            exercises = listOf(ExerciseRecord("卧推", plannedExerciseId = "p1")),
        )

        assertTrue("p1" in completedPlanExerciseIds(session))
    }

    @Test
    fun deletingLinkedExerciseMakesPlanActionIncompleteAgain() {
        val session = SessionRecord(
            "s1",
            "2026-09-21",
            exercises = listOf(ExerciseRecord("卧推", plannedExerciseId = "p1")),
        )

        assertTrue("p1" in completedPlanExerciseIds(session))
        assertFalse("p1" in completedPlanExerciseIds(session.copy(exercises = emptyList())))
    }

    @Test
    fun manualModeDisplaysPlanGeneratedActionsAtTheEnd() {
        val exercises = listOf(
            ExerciseRecord("计划一", id = "p1", plannedExerciseId = "plan-1"),
            ExerciseRecord("手动一", id = "m1"),
            ExerciseRecord("计划二", id = "p2", plannedExerciseId = "plan-2"),
            ExerciseRecord("手动二", id = "m2"),
        )

        assertEquals(
            listOf("手动一", "手动二", "计划一", "计划二"),
            displayOrderForManualMode(exercises).map { it.name },
        )
    }

    @Test
    fun manualModeReorderingCannotMoveOrReorderPlanGeneratedActions() {
        val exercises = listOf(
            ExerciseRecord("手动一", id = "m1"),
            ExerciseRecord("计划一", id = "p1", plannedExerciseId = "plan-1"),
            ExerciseRecord("手动二", id = "m2"),
            ExerciseRecord("计划二", id = "p2", plannedExerciseId = "plan-2"),
        )

        val reordered = reorderManualExercises(exercises, exerciseId = "m2", direction = -1)

        assertEquals(listOf("手动二", "手动一", "计划一", "计划二"), reordered.map { it.name })
        assertEquals(listOf("plan-1", "plan-2"), reordered.mapNotNull { it.plannedExerciseId })
    }
}
