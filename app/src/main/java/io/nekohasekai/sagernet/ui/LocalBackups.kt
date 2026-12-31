package io.nekohasekai.sagernet.ui

import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/** Private full backups, independent of exported files and of the database being restored. */
internal class LocalBackups(private val directory: File) {
    data class Entry(
        val sequence: Long, val time: Long, val preview: BackupPreview, internal val file: File
    )

    companion object {
        private const val LIMIT = 5
        private val pattern = Regex("""(\d+)-(\d+)-(\d+)-(\d+)-(\d+)-(\d+)-([a-f0-9]{64})\.json""")
    }

    private fun parse(file: File): Entry? {
        val parts = pattern.matchEntire(file.name)?.groupValues ?: return null
        if (!file.isFile) return null
        return Entry(parts[1].toLongOrNull() ?: return null, parts[2].toLongOrNull() ?: return null,
            BackupPreview(parts[3].toIntOrNull() ?: return null, parts[4].toIntOrNull() ?: return null,
                parts[5].toIntOrNull() ?: return null, parts[6].toIntOrNull() ?: return null), file)
    }

    @Synchronized
    fun list(): List<Entry> = directory.listFiles().orEmpty().mapNotNull(::parse)
        .sortedByDescending { it.sequence }

    private fun checksum(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)
        .joinToString("") { "%02x".format(it) }

    @Synchronized
    fun read(entry: Entry): JSONObject {
        require(entry.file.parentFile == directory && entry == parse(entry.file))
        val bytes = entry.file.readBytes()
        require(entry.file.name.endsWith("-${checksum(bytes)}.json"))
        return JSONObject(bytes.toString(Charsets.UTF_8)).also {
            require(it.validateBackup() == entry.preview)
        }
    }

    @Synchronized
    fun delete(entry: Entry): Boolean {
        require(entry.file.parentFile == directory && entry == parse(entry.file))
        return entry.file.delete()
    }

    @Synchronized
    fun save(content: JSONObject, now: Long = System.currentTimeMillis()) {
        val preview = content.validateBackup()
        require(preview.groups != null && preview.profiles != null &&
            preview.rules != null && preview.settings != null)
        check(directory.isDirectory || directory.mkdirs())
        val previous = list()
        // Sequence is monotonic even when the device clock moves backwards.
        val sequence = (previous.firstOrNull()?.sequence ?: 0) + 1
        val bytes = content.toString().toByteArray()
        val name = listOf(sequence, now, preview.groups, preview.profiles, preview.rules,
            preview.settings, checksum(bytes)).joinToString("-")
        val target = File(directory, "$name.json")
        val temp = File(directory, "writing.tmp")
        try {
            FileOutputStream(temp).use {
                it.write(bytes)
                it.fd.sync()
            }
            check(temp.renameTo(target))
            try {
                read(checkNotNull(parse(target)))
                for (expired in previous.drop(LIMIT - 1)) check(delete(expired))
            } catch (e: Exception) {
                target.delete()
                throw e
            }
        } finally {
            temp.delete()
        }
    }
}
