package com.gymstatistics.data

import java.text.DecimalFormat

private val MULTI_SPACE_REGEX = Regex("\\s+")

/** Trims and collapses repeated whitespace so minor spacing differences never split history. */
fun normalizeActionName(raw: String): String = raw.trim().replace(MULTI_SPACE_REGEX, " ")

data class RenameActionResult(
    val data: WorkoutData,
    val targetName: String,
    val affectedExerciseCount: Int,
    val affectedPlanCount: Int,
    val mergedIntoExisting: Boolean,
    val changed: Boolean,
)

/**
 * Renames [fromName] to [rawToName], or merges it into an existing action with the same normalized name.
 * Updates sessions, training plan exercises, merged muscle groups, and fatigue suppression settings together.
 */
fun renameOrMergeAction(
    data: WorkoutData,
    fromName: String,
    rawToName: String,
): RenameActionResult {
    val target = normalizeActionName(rawToName)
    if (fromName.isBlank() || target.isBlank() || fromName == target) {
        return RenameActionResult(
            data = data,
            targetName = target,
            affectedExerciseCount = 0,
            affectedPlanCount = 0,
            mergedIntoExisting = false,
            changed = false,
        )
    }

    val targetExistsInSessions = data.sessions.any { session ->
        session.exercises.any { it.name == target }
    }
    val sourceMuscles = data.sessions
        .flatMap { it.exercises }
        .filter { it.name == fromName }
        .flatMap { it.muscles }
    val targetMuscles = data.sessions
        .flatMap { it.exercises }
        .filter { it.name == target }
        .flatMap { it.muscles }
    val mergedMuscles = (targetMuscles + sourceMuscles).distinctBy { it.id }

    var affectedExerciseCount = 0
    val updatedSessions = data.sessions.map { session ->
        var sessionChanged = false
        val updatedExercises = session.exercises.map { exercise ->
            when (exercise.name) {
                fromName -> {
                    affectedExerciseCount++
                    sessionChanged = true
                    exercise.copy(
                        name = target,
                        muscles = if (mergedMuscles.isNotEmpty()) mergedMuscles else exercise.muscles,
                    )
                }
                target -> {
                    if (mergedMuscles.isNotEmpty() && exercise.muscles != mergedMuscles) {
                        sessionChanged = true
                        exercise.copy(muscles = mergedMuscles)
                    } else {
                        exercise
                    }
                }
                else -> exercise
            }
        }
        if (sessionChanged) session.copy(exercises = updatedExercises) else session
    }

    var affectedPlanCount = 0
    val updatedPlan = data.trainingPlan?.let { plan ->
        var planChanged = false
        val updatedDays = plan.days.map { day ->
            var dayChanged = false
            val updatedExercises = day.exercises.map { planned ->
                if (planned.name == fromName) {
                    affectedPlanCount++
                    dayChanged = true
                    planChanged = true
                    planned.copy(name = target)
                } else {
                    planned
                }
            }
            if (dayChanged) day.copy(exercises = updatedExercises) else day
        }
        if (planChanged) plan.copy(days = updatedDays) else plan
    }

    val hadFatigueSuppressed = fromName in data.suppressedFatigue
    val updatedSuppressed = if (!hadFatigueSuppressed) {
        data.suppressedFatigue
    } else if (targetExistsInSessions) {
        // When merging into an existing action, preserve the target action's existing fatigue preference.
        data.suppressedFatigue - fromName
    } else {
        (data.suppressedFatigue - fromName) + target
    }

    val changed = affectedExerciseCount > 0 || affectedPlanCount > 0 || hadFatigueSuppressed
    val updatedData = if (changed) {
        data.copy(
            sessions = updatedSessions,
            trainingPlan = updatedPlan,
            suppressedFatigue = updatedSuppressed,
        )
    } else {
        data
    }
    return RenameActionResult(
        data = updatedData,
        targetName = target,
        affectedExerciseCount = affectedExerciseCount,
        affectedPlanCount = affectedPlanCount,
        mergedIntoExisting = targetExistsInSessions,
        changed = changed,
    )
}

data class PrRecord(
    val value: Double,
    val unit: String,
    val date: String,
    val detail: String,
)

data class ActionPersonalRecords(
    val maxWeight: PrRecord? = null,
    val maxVolume: PrRecord? = null,
    val maxTotalCount: PrRecord? = null,
    val estimated1RmKg: PrRecord? = null,
) {
    val hasAny: Boolean
        get() = maxWeight != null || maxVolume != null || maxTotalCount != null || estimated1RmKg != null
}

fun computeExercisePrs(entries: List<Pair<String, ExerciseRecord>>): ActionPersonalRecords =
    computeActionPrs(
        entries.map { (date, ex) ->
            ActionRecord(
                date = date,
                data = ex.data,
                unit = ex.unit,
                count = ex.count,
                sets = ex.sets,
                muscles = ex.muscles,
            )
        },
    )

/**
 * Computes personal records (PR) for an action:
 * - maxWeight: highest single-entry load/value (weight units unified to kg; custom units use dominant unit)
 * - maxVolume: highest single-entry volume (value × count × sets) in that primary unit
 * - maxTotalCount: highest single-entry total repetitions (count × sets)
 * - estimated1RmKg: highest Epley estimated 1RM in kg for weight-based records with 1..30 reps
 */
fun computeActionPrs(records: List<ActionRecord>): ActionPersonalRecords {
    if (records.isEmpty()) return ActionPersonalRecords()

    val validValueRecords = records.filter { it.data != null && it.data.isFinite() && it.data > 0.0 }
    val primaryUnit: String? = if (validValueRecords.isEmpty()) {
        null
    } else if (validValueRecords.any { kilogramsPerUnit(it.unit) != null }) {
        "kg"
    } else {
        validValueRecords
            .groupingBy { progressUnit(it.unit) }
            .eachCount()
            .maxWithOrNull(compareBy<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            ?.key
    }

    val primaryUnitRecords = if (primaryUnit == null) {
        emptyList()
    } else {
        validValueRecords.filter { progressUnit(it.unit) == primaryUnit }
    }

    val maxWeight = primaryUnitRecords
        .map { rec ->
            val converted = normalizedValue(rec)!!
            PrRecord(
                value = converted,
                unit = primaryUnit.orEmpty(),
                date = rec.date,
                detail = formatRecordSummary(rec),
            )
        }
        .maxWithOrNull(prComparator)

    val maxVolume = primaryUnitRecords
        .mapNotNull { rec ->
            val converted = normalizedValue(rec) ?: return@mapNotNull null
            val totalReps = rec.totalCount?.takeIf { it > 0 } ?: return@mapNotNull null
            val volume = (converted * totalReps.toDouble()).takeIf { it.isFinite() && it > 0.0 } ?: return@mapNotNull null
            val unitLabel = if (primaryUnit.isNullOrEmpty()) "系数" else "${primaryUnit}×次"
            PrRecord(
                value = volume,
                unit = unitLabel,
                date = rec.date,
                detail = formatRecordSummary(rec),
            )
        }
        .maxWithOrNull(prComparator)

    val maxTotalCount = records
        .mapNotNull { rec ->
            val total = rec.totalCount?.takeIf { it > 0 } ?: return@mapNotNull null
            val sets = rec.sets ?: 1
            val detail = if (sets <= 1) "${rec.count}个" else "${rec.count}×${sets}组"
            PrRecord(
                value = total.toDouble(),
                unit = "个",
                date = rec.date,
                detail = detail,
            )
        }
        .maxWithOrNull(prComparator)

    val estimated1RmKg = records
        .mapNotNull { rec ->
            val factor = kilogramsPerUnit(rec.unit) ?: return@mapNotNull null
            val raw = rec.data?.takeIf { it.isFinite() && it > 0.0 } ?: return@mapNotNull null
            val reps = rec.count?.takeIf { it in 1..30 } ?: return@mapNotNull null
            val weightKg = raw * factor
            val epley = if (reps == 1) weightKg else weightKg * (1.0 + reps.toDouble() / 30.0)
            if (!epley.isFinite()) return@mapNotNull null
            PrRecord(
                value = epley,
                unit = "kg",
                date = rec.date,
                detail = "${formatPrNumber(weightKg)}kg × ${reps}次",
            )
        }
        .maxWithOrNull(prComparator)

    return ActionPersonalRecords(
        maxWeight = maxWeight,
        maxVolume = maxVolume,
        maxTotalCount = maxTotalCount,
        estimated1RmKg = estimated1RmKg,
    )
}

private val prComparator = compareBy<PrRecord> { it.value }.thenBy { it.date }

private fun normalizedValue(record: ActionRecord): Double? {
    val raw = record.data?.takeIf { it.isFinite() && it > 0.0 } ?: return null
    val factor = kilogramsPerUnit(record.unit) ?: 1.0
    return (raw * factor).takeIf { it.isFinite() }
}

private fun formatRecordSummary(record: ActionRecord): String {
    val parts = mutableListOf<String>()
    record.data?.let { parts.add("${formatPrNumber(it)}${record.unit}") }
    record.count?.let { count ->
        val sets = record.sets
        parts.add(if (sets == null || sets <= 1) "${count}个" else "${count}×${sets}组")
    }
    return parts.joinToString(" · ")
}

fun formatPrNumber(value: Double): String = when {
    value >= 100_000_000 -> DecimalFormat("0.##").format(value / 100_000_000) + "亿"
    value >= 10_000 -> DecimalFormat("0.##").format(value / 10_000) + "万"
    else -> DecimalFormat("0.##").format(value)
}
