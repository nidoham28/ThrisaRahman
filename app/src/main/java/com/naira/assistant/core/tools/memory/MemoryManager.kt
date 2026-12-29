package com.naira.assistant.core.tools.memory

import android.content.Context
import com.naira.assistant.core.tools.DescriptionMetadataStore
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.util.Locale

/**
 * The app-private Markdown memory library, grouped into category files.
 *
 * The library starts empty: there are no seeded or demo categories. When the model remembers
 * something it first extracts one or more categories (for example `preferences`, `responses`,
 * `profile`, `schedule`, `projects`, `project_naira`) and applies insert, update, remove or
 * merge operations through [remember]. Category files are created on demand as Markdown
 * documents whose entries are `- ` bullet lines, and the library supports any number of `.md`
 * files with no file-count or content-size cap.
 *
 * Memories are per user (`filesDir/memory_db/<userKey>/`) so switching accounts never leaks one
 * person's saved facts into another person's prompt.
 */
class MemoryManager internal constructor(
    private val root: File,
) {
    constructor(context: Context, userId: String? = null) : this(
        root = userDirectory(context, userId),
    )

    private val metadata = DescriptionMetadataStore(
        metadataFile = File(root, META_FILE_NAME),
        json = json,
    )

    /** Every saved memory category for this user, sorted deterministically by file name. */
    fun listFiles(): List<MemoryFileInfo> = synchronized(lock) {
        val descriptions = runCatching { metadata.read() }.getOrElse { mutableMapOf() }
        root.listFiles()
            .orEmpty()
            .asSequence()
            .filter { it.isFile && it.name.endsWith(".md", ignoreCase = true) }
            .map { file -> MemoryFileInfo(file.name, descriptions[file.name].orEmpty()) }
            .sortedBy { it.name }
            .toList()
    }

    /** True when [name] resolves to a stored file. */
    fun exists(name: String): Boolean = synchronized(lock) {
        runCatching { resolveFile(name).isFile }.getOrDefault(false)
    }

    /** Compact description for [name], or empty when none is saved. */
    fun getDescription(name: String): String = synchronized(lock) {
        val file = resolveFile(name)
        if (!file.exists()) {
            ""
        } else {
            runCatching { metadata.read()[file.name].orEmpty() }.getOrDefault("")
        }
    }

    /**
     * Full portable snapshot of this user's memory files and descriptions, keyed by file name,
     * for explicit cloud backup. Only `.md` files and their catalog descriptions are exported.
     */
    fun exportSnapshot(): Map<String, MemoryFileSnapshot> = synchronized(lock) {
        val descriptions = runCatching { metadata.read() }.getOrElse { mutableMapOf() }
        root.listFiles()
            .orEmpty()
            .asSequence()
            .filter { it.isFile && it.name.endsWith(".md", ignoreCase = true) }
            .sortedBy { it.name }
            .associate { file ->
                file.name to MemoryFileSnapshot(
                    description = descriptions[file.name].orEmpty(),
                    content = runCatching { file.readText() }.getOrDefault(""),
                )
            }
    }

    /**
     * Replaces every saved memory file and description with [snapshot] in one pass.
     * Unknown or unsafe file names are skipped, matching [resolveFile]'s rules.
     */
    fun importSnapshot(snapshot: Map<String, MemoryFileSnapshot>): Int = synchronized(lock) {
        val safeEntries = snapshot.mapNotNull { (rawName, value) ->
            val file = runCatching { resolveFile(rawName) }.getOrNull() ?: return@mapNotNull null
            file.name to value
        }.toMap()
        root.mkdirs()
        root.listFiles()
            .orEmpty()
            .filter { it.isFile && it.name.endsWith(".md", ignoreCase = true) }
            .forEach { existing ->
                if (existing.name !in safeEntries) {
                    require(existing.delete()) { "Unable to delete ${existing.name}" }
                }
            }
        val descriptions = LinkedHashMap<String, String>()
        safeEntries.forEach { (name, value) ->
            File(root, name).writeText(value.content)
            if (value.description.isNotBlank()) descriptions[name] = value.description.trim()
        }
        metadata.write(descriptions)
        safeEntries.size
    }

    /** Reads one saved Markdown memory file. */
    fun readFile(name: String): String = synchronized(lock) {
        val file = resolveFile(name)
        require(file.exists()) { "File not found: $name" }
        file.readText()
    }

    /**
     * Applies one or more extracted memory operations in order.
     *
     * Categories are created on demand, so the first remember on a fresh library produces its
     * first category files. Each result says exactly what happened so the model can report or
     * correct it.
     */
    fun remember(operations: List<MemoryOperation>): List<MemoryOperationResult> =
        synchronized(lock) {
            require(operations.isNotEmpty()) { "At least one memory operation is required" }
            root.mkdirs()
            val values = metadata.read()
            var metadataChanged = false
            val results = operations.map { operation ->
                applyLocked(operation).also { result ->
                    if (result.changed && values[result.fileName].isNullOrBlank()) {
                        values[result.fileName] = defaultDescription(result.fileName)
                        metadataChanged = true
                    }
                }
            }
            if (metadataChanged) metadata.write(values)
            results
        }

    private fun applyLocked(operation: MemoryOperation): MemoryOperationResult {
        val category = operation.category.trim()
        require(category.isNotEmpty()) { "Memory category must not be blank" }
        val file = resolveFile(category)
        val content = normalizeEntry(operation.content)
        val matchText = normalizeEntry(operation.match)
        val key = matchText.ifEmpty { content }
        if (key.isEmpty()) {
            throw IllegalArgumentException("${operation.action.wireName} needs content or match text")
        }
        if (operation.action != MemoryOperation.Action.REMOVE && content.isEmpty()) {
            throw IllegalArgumentException("Memory content must not be blank for ${operation.action.wireName}")
        }

        val existed = file.exists()
        val lines = if (existed) {
            file.readText().lines().toMutableList()
        } else {
            mutableListOf("# ${categoryTitle(category)}")
        }

        val entries = bulletEntries(lines)
        val action = operation.action
        val outcome: String
        var changed = false

        when (action) {
            MemoryOperation.Action.INSERT -> {
                if (entries.any { it.text.equals(content, ignoreCase = true) }) {
                    outcome = "already present; nothing changed"
                } else {
                    appendBullet(lines, content)
                    outcome = if (existed) "inserted" else "created category and inserted"
                    changed = true
                }
            }
            MemoryOperation.Action.UPDATE -> {
                val matches = entries.filter { it.text.contains(key, ignoreCase = true) }
                when {
                    matches.isEmpty() -> {
                        if (entries.any { it.text.equals(content, ignoreCase = true) }) {
                            outcome = "already present; nothing changed"
                        } else {
                            appendBullet(lines, content)
                            outcome = "no matching entry; inserted instead"
                            changed = true
                        }
                    }
                    matches.size == 1 && matches.single().text.equals(content, ignoreCase = true) -> {
                        outcome = "already up to date; nothing changed"
                    }
                    else -> {
                        val first = matches.first()
                        lines[first.lineIndex] = "- $content"
                        // Drop any duplicate matches beyond the first.
                        matches.drop(1).sortedByDescending { it.lineIndex }.forEach { duplicate ->
                            lines.removeAt(duplicate.lineIndex)
                        }
                        outcome = if (matches.size > 1) {
                            "updated and merged ${matches.size} matching entries"
                        } else {
                            "updated"
                        }
                        changed = true
                    }
                }
            }
            MemoryOperation.Action.REMOVE -> {
                val matches = entries.filter { it.text.contains(key, ignoreCase = true) }
                if (matches.isEmpty()) {
                    outcome = "no matching entry; nothing removed"
                } else {
                    matches.sortedByDescending { it.lineIndex }.forEach { lines.removeAt(it.lineIndex) }
                    outcome = "removed ${matches.size} entr${if (matches.size == 1) "y" else "ies"}"
                    changed = true
                }
            }
            MemoryOperation.Action.MERGE -> {
                val target = entries.firstOrNull { entry ->
                    entry.text.contains(key, ignoreCase = true) || similar(entry.text, content)
                }
                when {
                    target == null -> {
                        if (entries.any { it.text.equals(content, ignoreCase = true) }) {
                            outcome = "already present; nothing changed"
                        } else {
                            appendBullet(lines, content)
                            outcome = if (existed) "no similar entry; inserted" else "created category and inserted"
                            changed = true
                        }
                    }
                    target.text.contains(content, ignoreCase = true) -> {
                        outcome = "already covered by existing entry; nothing changed"
                    }
                    content.contains(target.text, ignoreCase = true) -> {
                        lines[target.lineIndex] = "- $content"
                        outcome = "replaced existing entry with fuller text"
                        changed = true
                    }
                    else -> {
                        val combined = mergeText(target.text, content)
                        lines[target.lineIndex] = "- $combined"
                        outcome = "merged into existing entry"
                        changed = true
                    }
                }
            }
        }

        if (changed) {
            val rendered = renderLines(lines)
            file.parentFile?.mkdirs()
            file.writeText(rendered)
        }
        return MemoryOperationResult(
            category = category,
            fileName = file.name,
            action = action.wireName,
            outcome = outcome,
            changed = changed,
        )
    }

    private data class BulletEntry(val lineIndex: Int, val text: String)

    private fun bulletEntries(lines: List<String>): List<BulletEntry> =
        lines.mapIndexedNotNull { index, line ->
            val trimmed = line.trim()
            when {
                trimmed.isEmpty() || trimmed.startsWith("#") -> null
                trimmed.startsWith("- ") -> BulletEntry(index, trimmed.removePrefix("- ").trim())
                trimmed.startsWith("* ") -> BulletEntry(index, trimmed.removePrefix("* ").trim())
                else -> BulletEntry(index, trimmed)
            }
        }

    private fun appendBullet(lines: MutableList<String>, content: String) {
        // Drop trailing blank lines so the new bullet follows the existing list directly.
        while (lines.isNotEmpty() && lines.last().isBlank()) lines.removeAt(lines.lastIndex)
        if (lines.isNotEmpty() && lines.last().startsWith("#")) lines += ""
        lines += "- $content"
    }

    private fun renderLines(lines: List<String>): String =
        lines.joinToString("\n").trimEnd() + "\n"

    private fun mergeText(existing: String, addition: String): String {
        val trimmedExisting = existing.trimEnd('.', ';', ',', ' ')
        val trimmedAddition = addition.trimStart('-', ' ', '*').trimEnd('.', ';', ',')
        if (trimmedExisting.isEmpty()) return trimmedAddition
        return "$trimmedExisting; $trimmedAddition"
    }

    /** True when two short entries talk about the same thing (shared meaningful words). */
    private fun similar(first: String, second: String): Boolean {
        val left = meaningfulTokens(first)
        val right = meaningfulTokens(second)
        if (left.isEmpty() || right.isEmpty()) return false
        val shared = left.count { it in right }
        return shared >= 2 || (minOf(left.size, right.size) == 1 && shared >= 1)
    }

    private fun meaningfulTokens(text: String): Set<String> =
        Regex("[\\p{L}\\p{N}_]+")
            .findAll(text.lowercase(Locale.ROOT))
            .map { it.value }
            .filter { it.length >= 3 && it !in STOP_WORDS }
            .toSet()

    private fun stripEntryMarker(raw: String): String =
        raw.trim().removePrefix("- ").removePrefix("* ").trim()

    private fun normalizeEntry(raw: String): String =
        stripEntryMarker(raw).replace(Regex("\\s+"), " ").trim()

    private fun categoryTitle(category: String): String =
        category.removeSuffix(".md")
            .replace('_', ' ')
            .replace('-', ' ')
            .split(' ')
            .filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                word.replaceFirstChar { it.uppercase(Locale.ROOT) }
            }

    private fun defaultDescription(name: String): String = categoryTitle(name)

    /**
     * The memory block placed in the system prompt.
     *
     * Every saved memory file's full body is included, with no file-count or character cap, so the
     * model already knows everything it remembers without a search step.
     */
    fun promptMemory(): String = synchronized(lock) {
        val builder = StringBuilder()
        val files = root.listFiles()
            .orEmpty()
            .filter { it.isFile && it.name.endsWith(".md", ignoreCase = true) }
            .sortedBy { it.name }
        for (file in files) {
            val body = runCatching { file.readText().trim() }.getOrNull().orEmpty()
            if (body.isEmpty()) continue
            builder.append("# ").append(file.name).append('\n')
            builder.append(body).append("\n\n")
        }
        builder.toString().trim()
    }

    /**
     * Creates one Markdown memory file and optional description.
     *
     * Existing names fail instead of overwriting, so a create can never destroy a saved memory.
     */
    fun createFile(name: String, content: String, description: String = ""): String =
        synchronized(lock) {
            val file = resolveFile(name)
            require(!file.exists()) { "File already exists: ${file.name}" }
            val values = metadata.read()
            try {
                root.mkdirs()
                file.writeText(content)
                updateDescription(values, file.name, description.trim())
                metadata.write(values)
            } catch (error: Exception) {
                if (file.exists() && !file.delete()) {
                    error.addSuppressed(IOException("Unable to roll back ${file.name}"))
                }
                throw error
            }
            "Created ${file.name}"
        }

    /**
     * Creates a new memory file or replaces the body of an existing one.
     *
     * A non-null [description] replaces the catalog description; an explicit empty string clears
     * it, while `null` keeps the current description.
     */
    fun writeFile(name: String, content: String, description: String? = null): String =
        synchronized(lock) {
            val file = resolveFile(name)
            val values = metadata.read()
            val existed = file.exists()
            root.mkdirs()
            file.writeText(content)
            if (values[file.name].isNullOrBlank() || description != null) {
                updateDescription(values, file.name, description ?: defaultDescription(file.name))
                metadata.write(values)
            }
            if (existed) "Updated ${file.name}" else "Created ${file.name}"
        }

    /**
     * Edits one saved memory file in place: append text, replace one unique exact match, rename
     * the file, or change its catalog description.
     */
    fun appendFile(name: String, text: String): String = synchronized(lock) {
        require(text.isNotEmpty()) { "append text must not be empty" }
        val file = resolveFile(name)
        require(file.exists()) { "File not found: $name" }
        val existing = file.readText()
        val separator = when {
            existing.isEmpty() -> ""
            existing.endsWith("\n") -> ""
            else -> "\n"
        }
        val updated = existing + separator + text.trimEnd() + "\n"
        file.writeText(updated)
        "Updated ${file.name}"
    }

    /**
     * Edits one saved memory file. [content] and [oldString] are mutually exclusive; exactly one
     * change among [content], [oldString], [newName], [description] must be supplied.
     */
    fun editFile(
        name: String,
        content: String? = null,
        newName: String? = null,
        description: String? = null,
        oldString: String? = null,
        newString: String? = null,
    ): String = synchronized(lock) {
        val file = resolveFile(name)
        require(file.exists()) { "File not found: $name" }
        require(content == null || oldString == null) {
            "content and old_string are mutually exclusive"
        }
        require(content != null || oldString != null || newName != null || description != null) {
            "At least one edit must be provided"
        }

        val renameTarget = newName
            ?.let(::resolveFile)
            ?.takeIf { it.name != file.name }
        if (renameTarget != null) {
            require(!renameTarget.exists()) { "Target file already exists: ${renameTarget.name}" }
        }

        val originalContent = if (content != null || oldString != null) file.readBytes() else null
        val replacementContent = when {
            oldString != null -> {
                require(oldString.isNotEmpty()) { "old_string must not be empty" }
                val existing = String(requireNotNull(originalContent), Charsets.UTF_8)
                val matches = existing.countOccurrences(oldString)
                require(matches == 1) {
                    if (matches == 0) "old_string not found in ${file.name}"
                    else "old_string matches $matches times in ${file.name}; it must be unique"
                }
                existing.replace(oldString, newString.orEmpty())
            }
            content != null -> content
            else -> null
        }

        val values = if (renameTarget != null || description != null) metadata.read() else null
        val originalValues = values?.toMap()
        val targetName = renameTarget?.name ?: file.name
        if (renameTarget != null) {
            values?.remove(file.name)?.let { values[renameTarget.name] = it }
        }
        if (description != null) {
            updateDescription(requireNotNull(values), targetName, description.trim())
        }
        val metadataChanged = values != null && values != originalValues

        var target = file
        var contentTouched = false
        var renamed = false
        try {
            if (replacementContent != null) {
                contentTouched = true
                file.writeText(replacementContent)
            }
            if (renameTarget != null) {
                if (!file.renameTo(renameTarget)) {
                    throw IOException("Unable to rename ${file.name}")
                }
                target = renameTarget
                renamed = true
            }
            if (metadataChanged) {
                metadata.write(requireNotNull(values))
            }
        } catch (error: Exception) {
            val rollbackFile = if (renamed) target else file
            if (contentTouched) {
                try {
                    rollbackFile.writeBytes(requireNotNull(originalContent))
                } catch (restoreError: Exception) {
                    error.addSuppressed(restoreError)
                }
            }
            if (renamed && !target.renameTo(file)) {
                error.addSuppressed(IOException("Unable to roll back rename to ${file.name}"))
            }
            throw error
        }

        if (replacementContent != null || renamed || metadataChanged) {
            "Updated ${target.name}"
        } else {
            "No changes made."
        }
    }

    /** Deletes one saved memory file and its catalog description. */
    fun deleteFile(name: String): String = synchronized(lock) {
        val file = resolveFile(name)
        require(file.exists()) { "File not found: $name" }
        val values = metadata.read()
        val originalValues = values.toMap()
        val content = file.readBytes()
        require(file.delete()) { "Unable to delete ${file.name}" }
        values.remove(file.name)
        if (values != originalValues) {
            try {
                metadata.write(values)
            } catch (error: Exception) {
                try {
                    file.writeBytes(content)
                } catch (restoreError: Exception) {
                    error.addSuppressed(restoreError)
                }
                throw error
            }
        }
        "Deleted ${file.name}"
    }

    private fun updateDescription(
        values: MutableMap<String, String>,
        name: String,
        description: String,
    ) {
        if (description.isBlank()) values.remove(name) else values[name] = description
    }

    private fun String.countOccurrences(value: String): Int {
        require(value.isNotEmpty()) { "old_string must not be empty" }
        var count = 0
        var start = 0
        while (true) {
            val match = indexOf(value, start)
            if (match < 0) return count
            count += 1
            start = match + value.length
        }
    }

    /** Normalizes the requested name to one `.md` file directly under [root]. */
    private fun resolveFile(name: String): File {
        val sanitized = name.replace(Regex("""[/\\]"""), "_").trim()
        require(sanitized.isNotEmpty()) { "File name must not be blank" }
        val normalized = if (sanitized.endsWith(".md", ignoreCase = true)) {
            sanitized.dropLast(3) + ".md"
        } else {
            "$sanitized.md"
        }
        val file = File(root, normalized)
        val canonicalDirectory = root.canonicalFile
        val canonicalFile = file.canonicalFile
        require(canonicalFile.parentFile == canonicalDirectory) { "Invalid file name: $name" }
        return canonicalFile
    }

    companion object {
        private val lock = Any()
        private const val META_FILE_NAME = "memory_meta.json"
        private const val DIRECTORY_NAME = "memory_db"

        private val STOP_WORDS = setOf(
            "the", "and", "for", "with", "that", "this", "from", "are", "was", "were", "have",
            "has", "had", "not", "but", "you", "your", "they", "them", "his", "her", "its",
            "our", "out", "all", "any", "can", "will", "would", "should", "could", "about",
            "into", "over", "under", "then", "than", "when", "where", "what", "who", "why",
            "how", "use", "using", "user", "always", "never", "very", "just", "also", "more",
        )

        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        /** Per-user library directory `filesDir/memory_db/<userKey>`. */
        internal fun userDirectory(context: Context, userId: String?): File =
            File(File(context.applicationContext.filesDir, DIRECTORY_NAME), userKey(userId))

        /** File-name key for one user's memory library; never escapes the memory directory. */
        internal fun userKey(userId: String?): String {
            val raw = userId?.trim().orEmpty()
            if (raw.isEmpty()) return "local"
            return raw.lowercase(Locale.ROOT).map { character ->
                if (character.isLetterOrDigit() || character == '-' || character == '_') character
                else '_'
            }.joinToString("")
        }
    }
}
