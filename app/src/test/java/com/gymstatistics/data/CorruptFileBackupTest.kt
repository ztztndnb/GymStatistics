package com.gymstatistics.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CorruptFileBackupTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun copiesCorruptFileToTimestampedBackup() {
        val source = File(tempFolder.root, "workouts.json").apply {
            writeText("{broken-json", Charsets.UTF_8)
        }

        val backup = backupCorruptFile(source, timestamp = "20261201-220000")

        assertNotNull(backup)
        assertEquals("workouts.json.corrupt.20261201-220000", backup!!.name)
        assertEquals("{broken-json", backup.readText(Charsets.UTF_8))
    }

    @Test
    fun fallsBackToAtomicBakFileWhenPrimaryIsMissing() {
        val primary = File(tempFolder.root, "workouts.json")
        File(tempFolder.root, "workouts.json.bak").writeText("{corrupt-bak", Charsets.UTF_8)

        val backup = backupCorruptFile(primary, timestamp = "20261201-220001")

        assertNotNull(backup)
        assertEquals("workouts.json.corrupt.20261201-220001", backup!!.name)
        assertEquals("{corrupt-bak", backup.readText(Charsets.UTF_8))
    }

    @Test
    fun appendsNumericSuffixWhenTimestampCollides() {
        val source = File(tempFolder.root, "workouts.json").apply {
            writeText("{second-corrupt", Charsets.UTF_8)
        }
        File(tempFolder.root, "workouts.json.corrupt.20261201-220000").writeText("{first-corrupt", Charsets.UTF_8)

        val backup = backupCorruptFile(source, timestamp = "20261201-220000")

        assertNotNull(backup)
        assertEquals("workouts.json.corrupt.20261201-220000.1", backup!!.name)
        assertEquals("{second-corrupt", backup.readText(Charsets.UTF_8))
        assertTrue(File(tempFolder.root, "workouts.json.corrupt.20261201-220000").exists())
    }

    @Test
    fun returnsNullWhenNoSourceExists() {
        val missing = File(tempFolder.root, "workouts.json")
        assertNull(backupCorruptFile(missing, timestamp = "20261201-220000"))
    }
}
