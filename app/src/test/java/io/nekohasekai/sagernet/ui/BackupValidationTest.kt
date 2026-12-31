package io.nekohasekai.sagernet.ui

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupValidationTest {
    @Test fun previewDistinguishesMissingFromEmptyAndCountsAllEntries() {
        val preview = JSONObject(
            """{"version":1,"groups":["a"],"profiles":["b","c"],"rules":[],"settings":["d"]}"""
        ).validateBackup()
        assertEquals(BackupPreview(1, 2, 0, 1), preview)
        assertTrue(preview.selectProfiles)
        assertFalse(preview.selectRules)
        assertTrue(preview.selectSettings)
        val partial = JSONObject("""{"version":1,"rules":["a"]}""").validateBackup()
        assertEquals(BackupPreview(null, null, 1, null), partial)
        assertFalse(partial.selectProfiles)
        assertTrue(partial.selectRules)
        assertFalse(partial.selectSettings)
    }

    @Test fun emptySectionsAreOptIn() {
        val preview = JSONObject(
            """{"version":1,"groups":["a"],"profiles":[],"settings":[]}"""
        ).validateBackup()
        assertFalse(preview.selectProfiles)
        assertFalse(preview.selectSettings)
    }

    @Test fun acceptsVersionOneAndPartialBackups() {
        JSONObject("""{"version":1,"groups":[],"profiles":[],"rules":[],"settings":[]}""").validateBackup()
        JSONObject("""{"version":1,"rules":["AQ"]}""").validateBackup()
        validateProfileIds(listOf(1L), listOf(42L to 1L, 43L to 1L))
    }

    @Test fun rejectsMissingPairsOrInvalidEntriesBeforeRestore() {
        for (text in listOf(
            """{"version":2,"settings":[]}""",
            """{"version":1.5,"settings":[]}""",
            """{"version":1,"rules":{}}""",
            """{"version":1}""",
            """{"version":1,"profiles":[]}""",
            """{"version":1,"groups":[]}""",
            """{"version":1,"settings":[""]}""",
            """{"version":1,"profiles":[],"groups":[],"rules":[null]}"""
        )) {
            assertThrows(IllegalArgumentException::class.java) { JSONObject(text).validateBackup() }
        }
    }

    @Test fun rejectsDuplicateOrDanglingIds() {
        assertThrows(IllegalArgumentException::class.java) {
            validateProfileIds(listOf(1L), listOf(8L to 2L))
        }
        assertThrows(IllegalArgumentException::class.java) {
            validateProfileIds(listOf(1L, 1L), emptyList())
        }
        assertThrows(IllegalArgumentException::class.java) {
            validateProfileIds(listOf(1L), listOf(8L to 1L, 8L to 1L))
        }
    }
}
