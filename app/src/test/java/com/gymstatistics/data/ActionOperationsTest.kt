package com.gymstatistics.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActionOperationsTest {

    @Test
    fun normalizeActionNameCollapsesWhitespace() {
        assertEquals("杠铃 卧推", normalizeActionName("  杠铃   卧推 \t "))
        assertEquals("", normalizeActionName("   "))
    }

    @Test
    fun renameActionUpdatesSessionsPlanAndFatigueSetting() {
        val chest = MuscleSelection("chest", "胸大肌")
        val initial = WorkoutData(
            sessions = listOf(
                SessionRecord(
                    id = "s1",
                    date = "2026-11-01",
                    exercises = listOf(
                        ExerciseRecord(name = "卧推", id = "e1", data = 60.0, unit = "kg", count = 10, sets = 3, muscles = listOf(chest)),
                        ExerciseRecord(name = "深蹲", id = "e2", data = 100.0, unit = "kg", count = 5, sets = 5),
                    ),
                ),
            ),
            suppressedFatigue = setOf("卧推"),
            trainingPlan = TrainingPlan(
                days = listOf(
                    TrainingPlanDay(
                        weekday = 1,
                        exercises = listOf(PlannedExercise(id = "p1", name = "卧推", data = 60.0, unit = "kg", count = 10, sets = 3)),
                    ),
                ),
            ),
        )

        val result = renameOrMergeAction(initial, "卧推", "  杠铃卧推  ")
        assertTrue(result.changed)
        assertFalse(result.mergedIntoExisting)
        assertEquals("杠铃卧推", result.targetName)
        assertEquals(1, result.affectedExerciseCount)
        assertEquals(1, result.affectedPlanCount)
        assertEquals("杠铃卧推", result.data.sessions.first().exercises.first().name)
        assertEquals("深蹲", result.data.sessions.first().exercises[1].name)
        assertEquals("杠铃卧推", result.data.trainingPlan!!.days.first().exercises.first().name)
        assertEquals(setOf("杠铃卧推"), result.data.suppressedFatigue)
    }

    @Test
    fun mergeIntoExistingActionUnifiesMusclesAndPreservesTargetFatigue() {
        val chest = MuscleSelection("chest", "胸大肌")
        val tricep = MuscleSelection("tricep", "肱三头肌")
        val initial = WorkoutData(
            sessions = listOf(
                SessionRecord(
                    id = "s1",
                    date = "2026-11-01",
                    exercises = listOf(
                        ExerciseRecord(name = "卧推", id = "e1", data = 60.0, unit = "kg", count = 10, sets = 3, muscles = listOf(tricep)),
                    ),
                ),
                SessionRecord(
                    id = "s2",
                    date = "2026-11-05",
                    exercises = listOf(
                        ExerciseRecord(name = "杠铃卧推", id = "e2", data = 70.0, unit = "kg", count = 8, sets = 4, muscles = listOf(chest)),
                    ),
                ),
            ),
            suppressedFatigue = setOf("卧推"),
        )

        val result = renameOrMergeAction(initial, "卧推", "杠铃卧推")
        assertTrue(result.changed)
        assertTrue(result.mergedIntoExisting)
        assertEquals(1, result.affectedExerciseCount)

        val allExercises = result.data.sessions.flatMap { it.exercises }
        assertTrue(allExercises.all { it.name == "杠铃卧推" })
        val expectedMuscles = setOf("chest", "tricep")
        assertTrue(allExercises.all { ex -> ex.muscles.map { it.id }.toSet() == expectedMuscles })
        // Merging into existing action does not suppress fatigue on the target action.
        assertTrue(result.data.suppressedFatigue.isEmpty())
    }

    @Test
    fun computeActionPrsUnifiesWeightUnitsAndCalculatesEpley1Rm() {
        val records = listOf(
            ActionRecord("2026-11-01", 80.0, "kg", 10, 4),      // volume = 3200, 1RM = 80 * (1 + 10/30) = 106.67
            ActionRecord("2026-11-05", 200.0, "lbs", 5, 3),     // 90.718kg, volume = 1360.78, 1RM = 90.718 * (1 + 5/30) = 105.84
            ActionRecord("2026-11-10", 100.0, "kg", 1, 1),      // 100kg, 1RM = 100
        )

        val prs = computeActionPrs(records)
        assertTrue(prs.hasAny)
        assertNotNull(prs.maxWeight)
        assertEquals(100.0, prs.maxWeight!!.value, 0.01)
        assertEquals("kg", prs.maxWeight!!.unit)
        assertEquals("2026-11-10", prs.maxWeight!!.date)

        assertNotNull(prs.maxVolume)
        assertEquals(3200.0, prs.maxVolume!!.value, 0.01)
        assertEquals("2026-11-01", prs.maxVolume!!.date)

        assertNotNull(prs.maxTotalCount)
        assertEquals(40.0, prs.maxTotalCount!!.value, 0.01)

        assertNotNull(prs.estimated1RmKg)
        assertEquals(80.0 * (1.0 + 10.0 / 30.0), prs.estimated1RmKg!!.value, 0.01)
        assertEquals("2026-11-01", prs.estimated1RmKg!!.date)
    }

    @Test
    fun computeActionPrsSupportsBodyweightActionsWithoutLoad() {
        val records = listOf(
            ActionRecord("2026-11-01", null, "", 12, 4),
            ActionRecord("2026-11-03", null, "", 15, 4),
        )

        val prs = computeActionPrs(records)
        assertTrue(prs.hasAny)
        assertNull(prs.maxWeight)
        assertNull(prs.maxVolume)
        assertNull(prs.estimated1RmKg)
        assertNotNull(prs.maxTotalCount)
        assertEquals(60.0, prs.maxTotalCount!!.value, 0.01)
        assertEquals("2026-11-03", prs.maxTotalCount!!.date)
    }
}
