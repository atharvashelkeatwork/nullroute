package io.github.atharvashelkeatwork.nullroute.filter

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStreamWriter
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Versioned on-disk storage for downloaded filter lists.
 *
 * Installs are atomic: the new list is fully written and fsynced to a `.tmp`
 * file, validated, and only then moved over the active file. A failed download
 * or a half-written file therefore never clears the rules that are in use.
 */
class FilterListStore(
    private val directory: File,
    private val minRules: Int = MIN_RULES,
) {

    data class InstallResult(
        val installed: Boolean,
        val ruleCount: Int = 0,
        val message: String = "",
    )

    fun activeFile(id: String): File = File(directory, "${sanitize(id)}.txt")

    fun read(id: String): String? = activeFile(id).takeIf(File::isFile)?.readText()

    /** Cheap existence check that never loads the list into memory. */
    fun contains(id: String): Boolean = activeFile(id).isFile

    fun readAll(ids: Collection<String>): List<String> =
        ids.sorted().mapNotNull { read(it) }

    fun remove(id: String): Boolean = activeFile(id).delete()

    /**
     * Validates and atomically installs [text] as the active list for [id].
     * The previous list stays in place when validation or the write fails.
     */
    fun install(id: String, text: String): InstallResult {
        if (!ID_PATTERN.matches(id)) return InstallResult(false, message = "Invalid list id")
        val safeId = sanitize(id)
        if (safeId != id) return InstallResult(false, message = "Invalid list id")

        // Stream-count instead of materializing thousands of Strings in hash
        // sets just to validate the rule count.
        val ruleCount = FilterRuleParser.count(text.lineSequence())
        if (ruleCount < minRules) {
            return InstallResult(
                false,
                message = "Only $ruleCount supported rules; keeping the previous list",
            )
        }
        if (!directory.isDirectory && !directory.mkdirs()) {
            return InstallResult(false, message = "Could not create ${directory.path}")
        }

        val target = activeFile(id)
        val temp = File(directory, "$id.txt.tmp")
        return try {
            FileOutputStream(temp).use { out ->
                // Chunked encoding avoids allocating a second full-size byte
                // array for a 50 MB list.
                val writer = OutputStreamWriter(out, Charsets.UTF_8)
                var offset = 0
                val chunk = 64 * 1024
                while (offset < text.length) {
                    val end = (offset + chunk).coerceAtMost(text.length)
                    writer.write(text, offset, end - offset)
                    offset = end
                }
                writer.flush()
                out.fd.sync()
            }
            moveAtomically(temp, target)
            InstallResult(true, ruleCount, "Installed $ruleCount rules")
        } catch (e: IOException) {
            temp.delete()
            InstallResult(false, message = e.message ?: "Write failed")
        }
    }

    private fun moveAtomically(source: File, target: File) {
        try {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (e: AtomicMoveNotSupportedException) {
            // Same-directory rename is atomic on POSIX; fall back for odd FS.
            if (!source.renameTo(target)) throw IOException("Could not replace ${target.name}")
        }
    }

    private fun sanitize(id: String): String =
        id.trim().lowercase().replace(UNSAFE_ID_CHARS, "_")

    companion object {
        /** A list with fewer rules than this is treated as an error page. */
        const val MIN_RULES = 10

        private val ID_PATTERN = Regex("[a-z0-9][a-z0-9_-]{0,39}")
        private val UNSAFE_ID_CHARS = Regex("[^a-z0-9_-]")
    }
}
