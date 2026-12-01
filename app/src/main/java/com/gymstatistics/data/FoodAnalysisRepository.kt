package com.gymstatistics.data

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import java.io.File

class FoodAnalysisRepository(private val context: Context) {
    private val mutex = Mutex()

    private val file: File
        get() = File(context.filesDir, "food-analysis-history.json")

    suspend fun load(): List<FoodAnalysisRecord> = withContext(Dispatchers.IO) { mutex.withLock {
        val atomic = AtomicFile(file)
        if (!file.exists() && !File(file.path + ".bak").exists()) return@withLock emptyList()
        try {
            val raw = atomic.openRead().bufferedReader(Charsets.UTF_8).use { it.readText() }
            AppJson.json.decodeFromString(ListSerializer(FoodAnalysisRecord.serializer()), raw)
        } catch (_: Exception) {
            backupCorruptFile(file)
            emptyList()
        }
    } }

    suspend fun saveAll(records: List<FoodAnalysisRecord>) = withContext(Dispatchers.IO) { mutex.withLock {
        val atomic = AtomicFile(file)
        val stream = atomic.startWrite()
        try {
            stream.write(
                AppJson.json.encodeToString(ListSerializer(FoodAnalysisRecord.serializer()), records)
                    .toByteArray(Charsets.UTF_8),
            )
            atomic.finishWrite(stream)
        } catch (e: Exception) {
            atomic.failWrite(stream)
            throw e
        }
    } }
}
