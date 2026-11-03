package com.danimorph.backupsweeper.kotlin

import com.danimorph.backupsweeper.kotlin.data.HistoryStore
import com.danimorph.backupsweeper.kotlin.engine.FileEntry
import com.danimorph.backupsweeper.kotlin.util.millisToLocal
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class HistoryStoreTest {

    private lateinit var temp: File

    @Before
    fun setUp() {
        temp = Files.createTempDirectory("backup_sweeper_history").toFile()
    }

    @After
    fun tearDown() {
        temp.deleteRecursively()
    }

    private fun makeStore() = HistoryStore(temp)

    private fun seedFile(name: String, content: String = "payload"): FileEntry {
        val folder = File(temp, "folder").apply { mkdirs() }
        val file = File(folder, name).apply { writeText(content) }
        return FileEntry(
            name = file.name,
            lastModified = millisToLocal(file.lastModified()),
            size = file.length(),
            path = file.absolutePath,
        )
    }

    private fun cachedFiles(): List<File> =
        File(temp, "history/files").listFiles()?.filter { it.isFile } ?: emptyList()

    @Test
    fun `backupThenDelete copies the file to the cache and records it`() {
        val store = makeStore()
        val file = seedFile("backup_10272026.bkp")

        val deleted = store.backupThenDelete(file, ruleId = "r1", ruleName = "Backups")

        assertTrue(deleted)
        assertFalse("the original must be gone", File(file.path).exists())

        val entries = store.entries()
        assertEquals(1, entries.size)
        assertEquals("backup_10272026.bkp", entries.single().name)
        assertEquals(file.path, entries.single().originalPath)
        assertEquals("Backups", entries.single().ruleName)

        // The cached copy holds the original content.
        val cached = cachedFiles()
        assertEquals(1, cached.size)
        assertEquals("payload", cached.single().readText())
    }

    @Test
    fun `restore puts the file back and clears the entry`() {
        val store = makeStore()
        val file = seedFile("backup.json")
        store.backupThenDelete(file, ruleId = "r1", ruleName = "Backups")

        val restored = store.restore(store.entries().single())

        assertTrue(restored)
        assertTrue(File(file.path).exists())
        assertEquals("payload", File(file.path).readText())
        assertTrue(store.entries().isEmpty())

        assertTrue("the cached copy is removed", cachedFiles().isEmpty())
    }

    @Test
    fun `restore refuses to overwrite a file at the original path`() {
        val store = makeStore()
        val file = seedFile("backup.json", content = "old")
        store.backupThenDelete(file, ruleId = "r1", ruleName = "Backups")
        // Something new now lives at the original path.
        File(file.path).writeText("new")

        val restored = store.restore(store.entries().single())

        assertFalse(restored)
        assertEquals("new", File(file.path).readText())
        assertEquals(1, store.entries().size)
    }

    @Test
    fun `a failed copy leaves the original untouched`() {
        val store = makeStore()
        val ghost = FileEntry(
            name = "ghost.bkp",
            lastModified = millisToLocal(0),
            size = 10,
            path = File(temp, "nowhere/ghost.bkp").absolutePath,
        )

        val deleted = store.backupThenDelete(ghost, ruleId = "r1", ruleName = "Backups")

        assertFalse(deleted)
        assertTrue(store.entries().isEmpty())
    }

    @Test
    fun `deleteEntries removes only the selected entries and their copies`() {
        val store = makeStore()
        store.backupThenDelete(seedFile("a.json"), ruleId = "r1", ruleName = "Backups")
        store.backupThenDelete(seedFile("b.json"), ruleId = "r1", ruleName = "Backups")
        store.backupThenDelete(seedFile("c.json"), ruleId = "r1", ruleName = "Backups")

        val entries = store.entries()
        val removed = store.deleteEntries(listOf(entries.first(), entries.last()))

        assertEquals(2, removed)
        assertEquals(listOf("b.json"), store.entries().map { it.name })

        val cached = cachedFiles()
        assertEquals(1, cached.size)
        assertEquals("payload", cached.single().readText())
    }

    @Test
    fun `deleteEntries drops entries whose cached copy is already gone`() {
        val store = makeStore()
        store.backupThenDelete(seedFile("a.json"), ruleId = "r1", ruleName = "Backups")
        val entry = store.entries().single()

        // Simulate Android evicting the cache behind the app's back.
        File(temp, "history/files").deleteRecursively()

        val removed = store.deleteEntries(listOf(entry))

        assertEquals(1, removed)
        assertTrue(store.entries().isEmpty())
    }

    @Test
    fun `clear removes all entries and cached copies`() {
        val store = makeStore()
        store.backupThenDelete(seedFile("a.json"), ruleId = "r1", ruleName = "Backups")
        store.backupThenDelete(seedFile("b.json"), ruleId = "r1", ruleName = "Backups")

        store.clear()

        assertTrue(store.entries().isEmpty())
        assertFalse(File(temp, "history").exists())
    }
}
