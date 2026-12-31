package io.nekohasekai.sagernet.ui

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LocalBackupsTest {
    @get:Rule val temp = TemporaryFolder()
    private fun fixture(value: Int) = JSONObject(
        """{"version":1,"groups":["g"],"profiles":["p$value","q"],"rules":[],"settings":["s"]}"""
    )

    @Test fun keepsNewestFiveEvenIfTheClockMovesBackwards() {
        val folder = temp.newFolder()
        val store = LocalBackups(folder)
        repeat(7) { store.save(fixture(it), now = 90L - it) }
        val restored = LocalBackups(folder)
        assertEquals(listOf(7L, 6L, 5L, 4L, 3L), restored.list().map { it.sequence })
        assertEquals(5, folder.listFiles()!!.size)
        val newest = restored.list().first()
        assertEquals(BackupPreview(1, 2, 0, 1), newest.preview)
        assertEquals("p6", restored.read(newest).getJSONArray("profiles")[0])
        assertEquals("p2", restored.read(restored.list().last()).getJSONArray("profiles")[0])
    }

    @Test fun detectsSilentChangesAndSupportsDeletingAnUnreadableBackup() {
        val store = LocalBackups(temp.newFolder())
        store.save(fixture(1))
        val entry = store.list().single()
        entry.file.writeText(fixture(2).toString())
        assertThrows(IllegalArgumentException::class.java) { store.read(entry) }
        assertTrue(store.delete(entry))
        assertTrue(store.list().isEmpty())
    }

    @Test fun neverRotatesOnAnIncompleteSnapshotOrWriteFailure() {
        val folder = temp.newFolder()
        val store = LocalBackups(folder)
        repeat(5) { store.save(fixture(it)) }
        val previous = store.list()
        val partial = fixture(5).apply { remove("rules") }
        assertThrows(IllegalArgumentException::class.java) { store.save(partial) }
        assertEquals(previous, store.list())
        folder.resolve("writing.tmp").mkdir()
        assertThrows(java.io.IOException::class.java) { store.save(fixture(6)) }
        assertEquals(previous, store.list())
        assertEquals("p4", store.read(previous.first()).getJSONArray("profiles")[0])
    }

    @Test fun ignoresUnrelatedFilesAndRejectsEntriesFromOtherDirectories() {
        val folder = temp.newFolder()
        val store = LocalBackups(folder)
        folder.resolve("other.json").writeText("{}")
        val other = LocalBackups(temp.newFolder())
        other.save(fixture(0))
        assertTrue(store.list().isEmpty())
        assertThrows(IllegalArgumentException::class.java) { store.delete(other.list().single()) }
        assertEquals(1, other.list().size)
    }

    @Test fun malformedFilenamesCannotHideValidBackups() {
        val folder = temp.newFolder()
        val store = LocalBackups(folder)
        store.save(fixture(1))
        val valid = store.list().single()
        val suffix = "a".repeat(64) + ".json"
        folder.resolve("9223372036854775808-1-1-1-1-1-$suffix").writeText("{}")
        folder.resolve("2-1-2147483648-1-1-1-$suffix").writeText("{}")
        folder.resolve("3-1-1-1-1-1-$suffix").mkdir()
        assertEquals(listOf(valid), store.list())
    }
}
