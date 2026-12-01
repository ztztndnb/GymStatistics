package com.gymstatistics.data

import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

data class WorkoutLoadResult(
    val data: WorkoutData,
    val corruptBackupName: String? = null,
)

private val CORRUPT_STAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")

/**
 * Copies a corrupted JSON file (or its AtomicFile `.bak` fallback) to a timestamped
 * sibling backup before returning empty defaults, preventing subsequent saves from
 * permanently destroying recoverable user data.
 */
internal fun backupCorruptFile(
    file: File,
    timestamp: String = LocalDateTime.now().format(CORRUPT_STAMP),
): File? {
    val source = when {
        file.exists() -> file
        File(file.path + ".bak").exists() -> File(file.path + ".bak")
        else -> return null
    }
    val parent = file.parentFile ?: return null
    var candidate = File(parent, "${file.name}.corrupt.$timestamp")
    var suffix = 1
    while (candidate.exists()) {
        candidate = File(parent, "${file.name}.corrupt.$timestamp.$suffix")
        suffix++
    }
    return runCatching {
        source.copyTo(candidate, overwrite = false)
        candidate
    }.getOrNull()
}
