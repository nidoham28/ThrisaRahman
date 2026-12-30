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
 * The library starts empty and is unlimited as a whole: there are no seeded or demo categories,
 * no cap on how many categories exist and no cap on the combined size of the library. When the
 * model remembers something it first extracts one or more categories (for example `preferences`,
 * `responses`, `profile`, `guidelines`, `schedule`, `projects`, `project_naira`) and applies
 * insert, update, remove or merge operations through [remember]. Category files are created on
 * demand as Markdown documents whose entries are `- ` bullet lines.
 *
 * Each file is bounded by [MemoryLimits] so one category never grows into an unreadable wall:
 * at most [MemoryLimits.MAX_FILE_CHARACTERS] characters and [MemoryLimits.MAX_ENTRIES_PER_FILE]
 * entries. A category that reaches its limit keeps accepting facts by spilling into related
 * numbered files (`preferences_2.md`, `preferences_3.md`, ...), which [remember] creates on
 * demand; lookup, duplicate detection, update, remove and merge all work across the whole chain.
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
            .map { file ->
                val body = runCatching { file.readText() }.getOrDefault("")
                MemoryFileInfo(
                    name = file.name,
                    description = descriptions[file.name].orEmpty(),
                    characters = body.length,
                    entries = MemoryLimits.entryCount(body),
                )
            }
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
     * first category files. A category that reaches its per-file limit spills into related
     * numbered files (`preferences_2.md`, `preferences_3.md`, ...), and every operation
     * (duplicate check, update, remove, merge) looks across the whole related-file chain. Each
     * result says exactly what happened so the model can report or correct it.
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
        val base = sanitizeCategory(category)
        val content = normalizeEntry(operation.content)
        val matchText = normalizeEntry(operation.match)
        val key = matchText.ifEmpty { content }
        if (key.isEmpty()) {
            throw IllegalArgumentException("${operation.action.wireName} needs content or match text")
        }
        if (operation.action != MemoryOperation.Action.REMOVE && content.isEmpty()) {
            throw IllegalArgumentException("Memory content must not be blank for ${operation.action.wireName}")
        }
        require(content.length <= MemoryLimits.MAX_ENTRY_CHARACTERS) {
            "A memory entry holds at most ${MemoryLimits.MAX_ENTRY_CHARACTERS} characters; " +
                "split it into shorter, focused entries."
        }

        val chain = loadChain(base)
        val action = operation.action
        val outcome: String
        var changed = false
        var touched: ChainEntry? = null

        when (action) {
            MemoryOperation.Action.INSERT -> {
                if (findBullet(chain, content) != null) {
                    outcome = "already present; nothing changed"
                } else {
                    val (target, created) = place(chain, base, content)
                    touched = target
                    changed = true
                    outcome = when {
                        created && target.index == 1 -> "created category and inserted"
                        created -> "${relatedPrimaryName(base)} is full; created ${target.file.name} and inserted"
                        target.index == 1 -> "inserted"
                        else -> "${relatedPrimaryName(base)} is full; inserted into ${target.file.name}"
                    }
                }
            }
            MemoryOperation.Action.UPDATE -> {
                val matches = bullets(chain).filter { it.text.contains(key, ignoreCase = true) }
                when {
                    matches.isEmpty() -> {
                        if (findBullet(chain, content) != null) {
                            outcome = "already present; nothing changed"
                        } else {
                            val (target, created) = place(chain, base, content)
                            touched = target
                            changed = true
                            outcome = if (created && target.index == 1) {
                                "created category and inserted"
                            } else {
                                "no matching entry; inserted instead"
                            }
                        }
                    }
                    matches.size == 1 && matches.single().text.equals(content, ignoreCase = true) -> {
                        outcome = "already up to date; nothing changed"
                    }
                    else -> {
                        val first = matches.first()
                        // Drop any duplicate matches beyond the first.
                        matches.drop(1).groupBy { it.fileIndex }.forEach { (fileIndex, group) ->
                            val entry = chain.first { it.index == fileIndex }
                            group.sortedByDescending { it.lineIndex }
                                .forEach { duplicate -> entry.lines.removeAt(duplicate.lineIndex) }
                            entry.dirty = true
                        }
                        touched = replaceBullet(chain, base, first, content)
                        changed = true
                        outcome = if (matches.size > 1) {
                            "updated and merged ${matches.size} matching entries"
                        } else {
                            "updated"
                        }
                    }
                }
            }
            MemoryOperation.Action.REMOVE -> {
                val matches = bullets(chain).filter { it.text.contains(key, ignoreCase = true) }
                if (matches.isEmpty()) {
                    outcome = "no matching entry; nothing removed"
                } else {
                    matches.groupBy { it.fileIndex }.forEach { (fileIndex, group) ->
                        val entry = chain.first { it.index == fileIndex }
                        group.sortedByDescending { it.lineIndex }
                            .forEach { match -> entry.lines.removeAt(match.lineIndex) }
                        entry.dirty = true
                    }
                    touched = chain.first { it.index == matches.first().fileIndex }
                    changed = true
                    outcome = "removed ${matches.size} entr${if (matches.size == 1) "y" else "ies"}"
                }
            }
            MemoryOperation.Action.MERGE -> {
                val target = bullets(chain).firstOrNull { entry ->
                    entry.text.contains(key, ignoreCase = true) || similar(entry.text, content)
                }
                when {
                    target == null -> {
                        if (findBullet(chain, content) != null) {
                            outcome = "already present; nothing changed"
                        } else {
                            val (placed, created) = place(chain, base, content)
                            touched = placed
                            changed = true
                            outcome = when {
                                created && placed.index == 1 -> "created category and inserted"
                                created -> "${relatedPrimaryName(base)} is full; created ${placed.file.name} and inserted"
                                else -> "no similar entry; inserted"
                            }
                        }
                    }
                    target.text.contains(content, ignoreCase = true) -> {
                        outcome = "already covered by existing entry; nothing changed"
                    }
                    content.contains(target.text, ignoreCase = true) -> {
                        touched = replaceBullet(chain, base, target, content)
                        changed = true
                        outcome = "replaced existing entry with fuller text"
                    }
                    else -> {
                        val combined = mergeText(target.text, content)
                        touched = replaceBullet(chain, base, target, combined)
                        changed = true
                        outcome = "merged into existing entry"
                    }
                }
            }
        }

        if (changed) {
            chain.filter { it.dirty }.forEach { entry ->
                entry.file.parentFile?.mkdirs()
                entry.file.writeText(renderLines(entry.lines))
            }
        }
        val resultFile = (touched ?: chain.first()).file
        return MemoryOperationResult(
            category = category,
            fileName = resultFile.name,
            action = action.wireName,
            outcome = outcome,
            changed = changed,
        )
    }

    /** One file of a category's related-file chain: `preferences.md` plus its `_2`, `_3`, ... files. */
    private class ChainEntry(
        val index: Int,
        val file: File,
        var lines: MutableList<String>,
        val existed: Boolean,
        var dirty: Boolean = false,
    )

    /** One stored bullet line, identified by its chain file and its line inside that file. */
    private data class ChainBullet(
        val fileIndex: Int,
        val lineIndex: Int,
        val text: String,
    )

    /**
     * Loads the whole related-file chain of [base] in index order. The primary file is present
     * as a fresh placeholder when it does not exist yet, so a brand-new category is created by
     * placing its first entry.
     */
    private fun loadChain(base: String): MutableList<ChainEntry> {
        root.mkdirs()
        val entries = root.listFiles()
            .orEmpty()
            .asSequence()
            .filter { it.isFile && it.name.endsWith(".md", ignoreCase = true) }
            .mapNotNull { file ->
                val index = MemoryLimits.relatedIndex(base, file.name) ?: return@mapNotNull null
                val body = runCatching { file.readText() }.getOrDefault("")
                ChainEntry(
                    index = index,
                    file = file,
                    lines = body.lines().toMutableList(),
                    existed = true,
                )
            }
            .sortedBy { it.index }
            .toMutableList()
        if (entries.none { it.index == 1 }) {
            val primary = resolveFile(MemoryLimits.relatedName(base, 1))
            entries.add(
                0,
                ChainEntry(
                    index = 1,
                    file = primary,
                    lines = placeholderLines(primary.name),
                    existed = false,
                ),
            )
        }
        return entries
    }

    private fun placeholderLines(name: String): MutableList<String> =
        mutableListOf("# ${categoryTitle(name)}")

    private fun bullets(chain: List<ChainEntry>): List<ChainBullet> =
        chain.flatMap { entry ->
            bulletEntries(entry.lines).map { bullet ->
                ChainBullet(fileIndex = entry.index, lineIndex = bullet.lineIndex, text = bullet.text)
            }
        }

    private fun findBullet(chain: List<ChainEntry>, content: String): ChainBullet? =
        bullets(chain).firstOrNull { it.text.equals(content, ignoreCase = true) }

    /** True when adding [content] as a bullet still keeps [lines] inside the per-file limits. */
    private fun wouldFit(lines: List<String>, content: String): Boolean {
        val candidate = lines.toMutableList()
        appendBullet(candidate, content)
        return MemoryLimits.fits(renderLines(candidate))
    }

    /**
     * Inserts [content] into the first file of the chain that has room, creating the next
     * related file (`preferences_2.md`, ...) when every existing file is full.
     */
    private fun place(
        chain: MutableList<ChainEntry>,
        base: String,
        content: String,
    ): Pair<ChainEntry, Boolean> {
        chain.sortedBy { it.index }.forEach { entry ->
            if (wouldFit(entry.lines, content)) {
                appendBullet(entry.lines, content)
                entry.dirty = true
                return entry to !entry.existed
            }
        }
        val nextIndex = (chain.maxOfOrNull { it.index } ?: 0) + 1
        val file = resolveFile(MemoryLimits.relatedName(base, nextIndex))
        val entry = ChainEntry(
            index = nextIndex,
            file = file,
            lines = placeholderLines(file.name),
            existed = false,
        )
        appendBullet(entry.lines, content)
        entry.dirty = true
        chain += entry
        return entry to true
    }

    /**
     * Replaces one stored bullet with [content]. When the replacement would push its file past
     * the per-file limits, the old entry is removed and the new text is placed in a related
     * file that has room instead.
     */
    private fun replaceBullet(
        chain: MutableList<ChainEntry>,
        base: String,
        bullet: ChainBullet,
        content: String,
    ): ChainEntry {
        val entry = chain.first { it.index == bullet.fileIndex }
        val candidate = entry.lines.toMutableList()
        candidate[bullet.lineIndex] = "- $content"
        if (MemoryLimits.accepts(renderLines(entry.lines), renderLines(candidate))) {
            entry.lines = candidate
            entry.dirty = true
            return entry
        }
        entry.lines.removeAt(bullet.lineIndex)
        entry.dirty = true
        val (target, _) = place(chain, base, content)
        return target
    }

    private fun relatedPrimaryName(base: String): String = MemoryLimits.relatedName(base, 1)

    /** Applies the same path-safety rules as [resolveFile] before chain naming. */
    private fun sanitizeCategory(category: String): String {
        val sanitized = category.replace(Regex("""[/\\]"""), "_").trim()
        require(sanitized.isNotEmpty()) { "Memory category must not be blank" }
        return MemoryLimits.baseName(sanitized)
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
     * Every saved memory file's full body is included, so the model already knows everything it
     * remembers without a search step. The library has no file-count cap: each file stays inside
     * [MemoryLimits] and a large category spills into related numbered files, so the block grows
     * by adding files rather than by growing one unreadable file.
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
     * The body must fit the per-file limits in [MemoryLimits]; use `memory_remember` to spill
     * longer content into related files.
     */
    fun createFile(name: String, content: String, description: String = ""): String =
        synchronized(lock) {
            val file = resolveFile(name)
            require(!file.exists()) { "File already exists: ${file.name}" }
            require(MemoryLimits.fits(content)) { MemoryLimits.violation(file.name, content) }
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
     * it, while `null` keeps the current description. The body must fit the per-file limits in
     * [MemoryLimits] or shrink a file that is already over them; use `memory_remember` to spill
     * longer content into related files.
     */
    fun writeFile(name: String, content: String, description: String? = null): String =
        synchronized(lock) {
            val file = resolveFile(name)
            val existing = if (file.exists()) file.readText() else ""
            require(MemoryLimits.accepts(existing, content)) {
                MemoryLimits.violation(file.name, content)
            }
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
     * the file, or change its catalog description. An edit that would push the file past the
     * per-file limits is refused with the related-file hint from [MemoryLimits.violation].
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
        require(MemoryLimits.accepts(existing, updated)) { MemoryLimits.violation(file.name, updated) }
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
        if (replacementContent != null) {
            val before = originalContent?.let { String(it, Charsets.UTF_8) }.orEmpty()
            require(MemoryLimits.accepts(before, replacementContent)) {
                MemoryLimits.violation(file.name, replacementContent)
            }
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
