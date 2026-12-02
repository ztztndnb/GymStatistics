package com.gymstatistics.data

import kotlinx.serialization.Serializable

/** Additional persisted stores bundled alongside WorkoutData in full backups. */
data class BackupExtras(
    val nutritionFavorites: Set<String> = emptySet(),
    val foodAnalyses: List<FoodAnalysisRecord> = emptyList(),
)

/** Parsed backup payload supporting both full SyncPayload and legacy WorkoutData JSON. */
data class BackupBundle(
    val sessions: List<SessionRecord> = emptyList(),
    val suppressedFatigue: Set<String>? = null,
    val trainingPlan: TrainingPlan? = null,
    val bodyData: BodyData? = null,
    val nutritionFavorites: Set<String>? = null,
    val foodAnalyses: List<FoodAnalysisRecord>? = null,
) {
    val hasAnyData: Boolean
        get() = sessions.isNotEmpty() ||
            trainingPlan != null ||
            bodyData != null ||
            !suppressedFatigue.isNullOrEmpty() ||
            !nutritionFavorites.isNullOrEmpty() ||
            !foodAnalyses.isNullOrEmpty()
}

data class FoodImportOutcome(
    val records: List<FoodAnalysisRecord>,
    val counts: ImportResult,
)

@Serializable
private data class RawBackupPayload(
    val sessions: List<SessionRecord> = emptyList(),
    val suppressedFatigue: Set<String>? = null,
    val trainingPlan: TrainingPlan? = null,
    val bodyData: BodyData? = null,
    val nutritionFavorites: Set<String>? = null,
    val foodAnalyses: List<FoodAnalysisRecord>? = null,
)

fun buildSyncPayload(
    data: WorkoutData,
    extras: BackupExtras = BackupExtras(),
    exportedAt: String,
): SyncPayload = SyncPayload(
    exportedAt = exportedAt,
    sessions = data.sessions,
    suppressedFatigue = data.suppressedFatigue,
    trainingPlan = data.trainingPlan,
    bodyData = data.bodyData,
    nutritionFavorites = extras.nutritionFavorites,
    foodAnalyses = extras.foodAnalyses,
)

fun encodeBackupJson(
    data: WorkoutData,
    extras: BackupExtras = BackupExtras(),
    exportedAt: String,
): String = AppJson.json.encodeToString(
    SyncPayload.serializer(),
    buildSyncPayload(data, extras, exportedAt),
)

/** Parses an exported JSON backup (SyncPayload or legacy WorkoutData), tolerating UTF-8 BOM. */
fun parseBackupJson(rawJson: String): BackupBundle {
    val clean = rawJson.removePrefix("\uFEFF")
    require(clean.isNotBlank()) { "文件为空或无法读取" }
    val raw = AppJson.json.decodeFromString(RawBackupPayload.serializer(), clean)
    raw.bodyData?.let(::validateBodyData)
    return BackupBundle(
        sessions = raw.sessions,
        suppressedFatigue = raw.suppressedFatigue,
        trainingPlan = raw.trainingPlan,
        bodyData = raw.bodyData,
        nutritionFavorites = raw.nutritionFavorites,
        foodAnalyses = raw.foodAnalyses,
    )
}

fun mergeSuppressedFatigue(
    existing: Set<String>,
    incoming: Set<String>?,
    mode: ImportMode,
): Set<String> = if (mode is ImportMode.ALL && incoming != null) {
    (existing + incoming.map(String::trim).filter(String::isNotEmpty)).toSet()
} else {
    existing
}

fun mergeNutritionFavorites(
    existing: Set<String>,
    incoming: Set<String>?,
    mode: ImportMode,
): Set<String> = if (mode is ImportMode.ALL && incoming != null) {
    (existing + incoming.map(String::trim).filter(String::isNotEmpty)).toSet()
} else {
    existing
}

private fun foodRecordKey(record: FoodAnalysisRecord): String =
    record.id.trim().ifEmpty { "${record.createdAt.trim()}|${record.foodName.trim()}" }

private fun foodMatchesMode(record: FoodAnalysisRecord, mode: ImportMode): Boolean = when (mode) {
    is ImportMode.ALL -> true
    is ImportMode.DATE -> record.createdAt.startsWith(mode.date)
}

fun countDuplicateFoodAnalyses(
    existing: List<FoodAnalysisRecord>,
    incoming: List<FoodAnalysisRecord>?,
    mode: ImportMode,
): Int {
    if (incoming.isNullOrEmpty()) return 0
    val existingKeys = existing.map(::foodRecordKey).toSet()
    return incoming
        .filter { foodMatchesMode(it, mode) }
        .map(::foodRecordKey)
        .distinct()
        .count { it in existingKeys }
}

fun mergeFoodAnalyses(
    existing: List<FoodAnalysisRecord>,
    incoming: List<FoodAnalysisRecord>?,
    mode: ImportMode,
    overwriteDuplicates: Boolean,
): FoodImportOutcome {
    if (incoming.isNullOrEmpty()) {
        return FoodImportOutcome(existing, ImportResult())
    }
    val byKey = LinkedHashMap<String, FoodAnalysisRecord>()
    existing.forEach { byKey[foodRecordKey(it)] = it }
    var added = 0
    var duplicates = 0
    var skipped = 0
    var overwritten = 0
    for (record in incoming.filter { foodMatchesMode(it, mode) }) {
        val key = foodRecordKey(record)
        if (key in byKey) {
            duplicates++
            if (overwriteDuplicates) {
                byKey[key] = record
                overwritten++
            } else {
                skipped++
            }
        } else {
            byKey[key] = record
            added++
        }
    }
    val merged = byKey.values.sortedByDescending { it.createdAt }
    return FoodImportOutcome(merged, ImportResult(added, duplicates, skipped, overwritten))
}

/** Builds a UTF-8 CSV table with muscles and note columns and RFC 4180 escaping. */
fun buildWorkoutsCsv(data: WorkoutData): String {
    val sb = StringBuilder("date,exercise,data,unit,count,sets,muscles,note\n")
    for (s in data.sessions.sortedBy { it.date }) {
        for (e in s.exercises) {
            val d = e.data?.toString() ?: ""
            val muscles = e.muscles.joinToString("、") { it.name }
            sb.append(
                "${csvEscape(s.date)},${csvEscape(e.name)},$d,${csvEscape(e.unit)},${e.count ?: ""},${e.sets ?: ""},${csvEscape(muscles)},${csvEscape(e.note)}\n",
            )
        }
    }
    return sb.toString()
}

private fun csvEscape(v: String): String =
    if (v.contains(',') || v.contains('"') || v.contains('\n') || v.contains('\r')) {
        "\"" + v.replace("\"", "\"\"") + "\""
    } else {
        v
    }
