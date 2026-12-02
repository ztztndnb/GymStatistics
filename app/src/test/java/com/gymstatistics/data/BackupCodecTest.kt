package com.gymstatistics.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCodecTest {

    @Test
    fun encodeAndParseBackupRoundTripIncludesSuppressedFatigueFavoritesAndFoodHistory() {
        val data = WorkoutData(
            sessions = listOf(
                SessionRecord(
                    id = "s1",
                    date = "2026-12-01",
                    exercises = listOf(
                        ExerciseRecord(
                            name = "卧推",
                            id = "e1",
                            data = 70.0,
                            unit = "kg",
                            count = 8,
                            sets = 4,
                            note = "顶峰收缩",
                            muscles = listOf(MuscleSelection("chest", "胸大肌")),
                        ),
                    ),
                ),
            ),
            suppressedFatigue = setOf("卧推"),
        )
        val food = FoodAnalysisRecord(
            id = "f1",
            createdAt = "2026-12-01T12:30:00",
            foodName = "鸡胸肉沙拉",
            totalWeightG = 250.0,
        )
        val encoded = encodeBackupJson(
            data = data,
            extras = BackupExtras(
                nutritionFavorites = setOf("mcd-49", "lawson-12"),
                foodAnalyses = listOf(food),
            ),
            exportedAt = "2026-12-01T18:00:00+08:00",
        )

        val parsed = parseBackupJson("\uFEFF$encoded")
        assertTrue(parsed.hasAnyData)
        assertEquals(1, parsed.sessions.size)
        assertEquals(setOf("卧推"), parsed.suppressedFatigue)
        assertEquals(setOf("mcd-49", "lawson-12"), parsed.nutritionFavorites)
        assertEquals(listOf(food), parsed.foodAnalyses)
    }

    @Test
    fun parseLegacyBackupLeavesNewOptionalFieldsNullSoExistingDataIsNotCleared() {
        val legacyJson = """{"exportedAt":"2026-09-07T12:00:00+08:00","sessions":[{"id":"s1","date":"2026-09-07","exercises":[]}]}"""
        val parsed = parseBackupJson(legacyJson)
        assertEquals(1, parsed.sessions.size)
        assertNull(parsed.suppressedFatigue)
        assertNull(parsed.nutritionFavorites)
        assertNull(parsed.foodAnalyses)
        assertEquals(setOf("existing-fav"), mergeNutritionFavorites(setOf("existing-fav"), parsed.nutritionFavorites, ImportMode.ALL))
        assertEquals(setOf("卧推"), mergeSuppressedFatigue(setOf("卧推"), parsed.suppressedFatigue, ImportMode.ALL))
    }

    @Test
    fun mergeFoodAnalysesHandlesDuplicatesOverwriteAndDateScope() {
        val existing = listOf(
            FoodAnalysisRecord(id = "f1", createdAt = "2026-12-01T08:00:00", foodName = "旧早餐"),
        )
        val incoming = listOf(
            FoodAnalysisRecord(id = "f1", createdAt = "2026-12-01T08:00:00", foodName = "新早餐"),
            FoodAnalysisRecord(id = "f2", createdAt = "2026-12-02T12:00:00", foodName = "午餐"),
        )

        assertEquals(1, countDuplicateFoodAnalyses(existing, incoming, ImportMode.ALL))
        assertEquals(0, countDuplicateFoodAnalyses(existing, incoming, ImportMode.DATE("2026-12-02")))

        val skipped = mergeFoodAnalyses(existing, incoming, ImportMode.ALL, overwriteDuplicates = false)
        assertEquals(1, skipped.counts.added)
        assertEquals(1, skipped.counts.duplicates)
        assertEquals(1, skipped.counts.skipped)
        assertEquals("旧早餐", skipped.records.first { it.id == "f1" }.foodName)

        val overwritten = mergeFoodAnalyses(existing, incoming, ImportMode.DATE("2026-12-01"), overwriteDuplicates = true)
        assertEquals(1, overwritten.records.size)
        assertEquals(1, overwritten.counts.overwritten)
        assertEquals("新早餐", overwritten.records.first().foodName)
    }

    @Test
    fun buildWorkoutsCsvIncludesMusclesAndEscapedNotes() {
        val data = WorkoutData(
            sessions = listOf(
                SessionRecord(
                    id = "s1",
                    date = "2026-12-01",
                    exercises = listOf(
                        ExerciseRecord(
                            name = "哑铃卧推",
                            id = "e1",
                            data = 25.0,
                            unit = "kg",
                            count = 10,
                            sets = 4,
                            note = "控制下放, \"慢速\"\n最后一组力竭",
                            muscles = listOf(MuscleSelection("chest", "胸大肌"), MuscleSelection("tricep", "肱三头肌")),
                        ),
                    ),
                ),
            ),
        )
        val csv = buildWorkoutsCsv(data)
        assertTrue(csv.startsWith("date,exercise,data,unit,count,sets,muscles,note\n"))
        assertTrue(csv.contains("胸大肌、肱三头肌"))
        assertTrue(csv.contains("\"控制下放, \"\"慢速\"\"\n最后一组力竭\""))
    }
}
