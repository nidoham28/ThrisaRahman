package com.naira.assistant.core.tools.skill

import android.content.Context
import com.naira.assistant.core.tools.DescriptionMetadataStore
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.util.Locale

/**
 * One stored skill file: its normalized `.md` file name and optional compact catalog description.
 *
 * Only the name and description reach the prompt; the Markdown body is read on demand through the
 * skill tools. Keeping the body out of the catalog is what lets a library of many skills stay a
 * one-line-per-file index.
 */
data class SkillFileInfo(
    val name: String,
    val description: String = "",
) {
    /** Name without the `.md` suffix, used in the skills list. */
    val displayName: String get() = name.removeSuffix(".md")
}

/**
 * The app-private Markdown skill library, matching Agora's `skill_db` format.
 *
 * Each skill is one Markdown file with an optional compact description kept in
 * `skill_meta.json`. Skill bodies are never inserted into the prompt; the model sees a catalog of
 * names and descriptions and reads a relevant body through `skill_read`.
 *
 * Skills are per user, so switching accounts never leaks one person's instructions into another
 * person's prompt: each user has `filesDir/skill_db/<userKey>/`. Built-in skills are seeded as
 * Markdown files the first time that user's library initializes; they are never re-seeded after a
 * user edits or deletes them. Legacy structured JSON skills (`filesDir/skills/<userKey>.json`) are
 * migrated to Markdown once.
 */
class SkillManager internal constructor(
    private val root: File,
    private val legacyFile: File? = null,
) {
    constructor(context: Context, userId: String? = null) : this(
        root = userDirectory(context, userId),
        legacyFile = legacyFile(context, userId),
    )

    private val metadata = DescriptionMetadataStore(
        metadataFile = File(root, META_FILE_NAME),
        json = json,
    )
    private val seedMarker = File(root, SEED_MARKER_NAME)

    /** Every stored skill for this user, sorted deterministically by file name. */
    fun listFiles(): List<SkillFileInfo> = listFiles(availableTools = null)

    /**
     * Stored skills filtered to those the model can actually use.
     *
     * Built-ins declare the tools they need. When [availableTools] is non-null, a built-in whose
     * tool is not offered is left out so the model is never pointed at a playbook it cannot run.
     * Authored skills carry no tool requirements and are always listed. Pass `null` for the user
     * browser, which should show every saved file.
     */
    fun listFiles(availableTools: Set<String>?): List<SkillFileInfo> = synchronized(lock) {
        ensureInitialized()
        val descriptions = runCatching { metadata.read() }.getOrElse { mutableMapOf() }
        root.listFiles()
            .orEmpty()
            .asSequence()
            .filter { it.isFile && it.name.endsWith(".md", ignoreCase = true) }
            .filter { isAvailableBuiltIn(it.name, availableTools) }
            .map { file -> SkillFileInfo(file.name, descriptions[file.name].orEmpty()) }
            .sortedBy { it.name }
            .toList()
    }

    /**
     * The compact catalog inserted into the system prompt.
     *
     * Only names and descriptions are included; bodies are never inlined. An empty library
     * contributes an empty string.
     */
    fun catalog(availableTools: Set<String>? = null): String {
        val files = listFiles(availableTools)
        if (files.isEmpty()) return ""
        return buildString {
            appendLine("<available_skills>")
            appendLine(
                "Use the skill file tools to read a relevant skill before following it. " +
                    "Only names and descriptions are preloaded.",
            )
            files.forEach { file ->
                append("- ")
                append(escapeCatalogText(file.name))
                if (file.description.isNotBlank()) {
                    append(": ")
                    append(escapeCatalogText(file.description))
                }
                appendLine()
            }
            append("</available_skills>")
        }
    }

    /** True when [name] resolves to a stored file. */
    fun exists(name: String): Boolean = synchronized(lock) {
        ensureInitialized()
        runCatching { resolveFile(name).isFile }.getOrDefault(false)
    }

    /** Compact catalog description for [name], or empty when none is saved. */
    fun getDescription(name: String): String = synchronized(lock) {
        ensureInitialized()
        val file = resolveFile(name)
        if (!file.exists()) {
            ""
        } else {
            runCatching { metadata.read()[file.name].orEmpty() }.getOrDefault("")
        }
    }

    /** Reads one saved Markdown skill body. */
    fun readFile(name: String): String = synchronized(lock) {
        ensureInitialized()
        val file = resolveFile(name)
        require(file.exists()) { "File not found: $name" }
        file.readText()
    }

    /**
     * Creates one Markdown skill file and optional catalog description.
     *
     * Existing names fail instead of overwriting, so a create can never destroy a saved skill.
     */
    fun createFile(name: String, content: String, description: String = ""): String =
        synchronized(lock) {
            ensureInitialized()
            val file = resolveFile(name)
            require(!file.exists()) { "File already exists: ${file.name}" }
            val values = description.takeIf(String::isNotBlank)?.let { metadata.read() }
            try {
                root.mkdirs()
                file.writeText(content)
                if (values != null) {
                    values[file.name] = description
                    metadata.write(values)
                }
            } catch (error: Exception) {
                if (file.exists() && !file.delete()) {
                    error.addSuppressed(IOException("Unable to roll back ${file.name}"))
                }
                throw error
            }
            "Created ${file.name}"
        }

    /**
     * Edits one saved skill file in place, renames it, or changes its catalog description.
     *
     * Exactly one of [content] (complete replacement, may be empty) or [oldString]/[newString]
     * (unique exact patch, empty replacement deletes the match) may be supplied. [newName] renames
     * the file and keeps its metadata; a duplicate target fails. A blank [description] removes the
     * description from the catalog.
     */
    fun editFile(
        name: String,
        content: String? = null,
        newName: String? = null,
        description: String? = null,
        oldString: String? = null,
        newString: String? = null,
    ): String = synchronized(lock) {
        ensureInitialized()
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
            updateDescription(requireNotNull(values), targetName, description)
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

    /** Deletes one saved skill file and its catalog description. */
    fun deleteFile(name: String): String = synchronized(lock) {
        ensureInitialized()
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

    private fun ensureInitialized() {
        if (seedMarker.isFile) {
            migrateLegacyOnce()
            return
        }
        root.mkdirs()
        val values = runCatching { metadata.read() }.getOrElse { null }
        var metadataChanged = false
        BuiltInSkills.all.forEach { builtIn ->
            val file = File(root, builtIn.name)
            if (!file.exists()) {
                file.writeText(builtIn.content)
            }
            if (values != null && values[file.name].isNullOrBlank() && builtIn.description.isNotBlank()) {
                values[file.name] = builtIn.description
                metadataChanged = true
            }
        }
        if (values != null && migrateLegacySkills(values)) {
            metadataChanged = true
        }
        if (metadataChanged && values != null) {
            metadata.write(values)
        }
        seedMarker.writeText("1")
    }

    private fun migrateLegacyOnce() {
        val legacy = legacyFile?.takeIf { it.isFile } ?: return
        val values = runCatching { metadata.read() }.getOrNull() ?: return
        if (migrateLegacyRecordFile(legacy, values)) {
            metadata.write(values)
        }
    }

    /**
     * Converts the previous structured JSON skill list into Markdown files once.
     *
     * Each old record becomes `<id>.md` (or a collision-free name) with its summary as the catalog
     * description; the old file is renamed to `.migrated` so the migration never runs twice and no
     * data is discarded. Returns true when metadata changed.
     */
    private fun migrateLegacySkills(values: MutableMap<String, String>): Boolean {
        val legacy = legacyFile?.takeIf { it.isFile } ?: return false
        return migrateLegacyRecordFile(legacy, values)
    }

    private fun migrateLegacyRecordFile(
        legacy: File,
        values: MutableMap<String, String>,
    ): Boolean {
        var changed = false
        try {
            val records = json.decodeFromString<List<LegacySkillRecord>>(legacy.readText())
            records.forEach { record ->
                if (record.id.isBlank() && record.title.isBlank()) return@forEach
                val baseName = sanitizeBaseName(record.id.ifBlank { record.title })
                if (baseName.isEmpty()) return@forEach
                var fileName = "$baseName.md"
                var suffix = 2
                while (File(root, fileName).exists()) {
                    fileName = "${baseName}_$suffix.md"
                    suffix++
                }
                File(root, fileName).writeText(record.toMarkdown())
                val description = record.summary.trim().takeIf(String::isNotEmpty)
                if (description != null && values[fileName] != description) {
                    values[fileName] = description
                    changed = true
                }
            }
        } catch (_: Exception) {
            // A corrupt legacy file must not block the new library from initializing.
        }
        val migrated = File(legacy.parentFile, legacy.name + ".migrated")
        if (!legacy.renameTo(migrated)) {
            runCatching {
                legacy.copyTo(migrated, overwrite = true)
                legacy.delete()
            }
        }
        return changed
    }

    private fun sanitizeBaseName(raw: String): String = raw.trim()
        .lowercase(Locale.ROOT)
        .map { character ->
            if (character in 'a'..'z' || character in '0'..'9' || character == '_') character
            else if (character.isWhitespace() || character == '-' || character == '.') '_' else ' '
        }
        .joinToString("")
        .replace(Regex("\\s+"), "")
        .trim('_')
        .take(48)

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

    private fun isAvailableBuiltIn(name: String, availableTools: Set<String>?): Boolean {
        if (availableTools == null) return true
        val builtIn = BuiltInSkills.all.firstOrNull { it.name.equals(name, ignoreCase = true) }
            ?: return true
        return builtIn.requiredTools.all { it in availableTools }
    }

    private fun escapeCatalogText(text: String): String = text
        .replace(Regex("[\\r\\n\\f\\u0085\\u2028\\u2029]+"), " ")
        .trim()
        .replace("<", "&lt;")
        .replace(">", "&gt;")

    companion object {
        private val lock = Any()
        private const val META_FILE_NAME = "skill_meta.json"
        private const val SEED_MARKER_NAME = ".builtins_seeded"
        private const val DIRECTORY_NAME = "skill_db"
        private const val LEGACY_DIRECTORY_NAME = "skills"

        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        /** Per-user library directory `filesDir/skill_db/<userKey>`. */
        internal fun userDirectory(context: Context, userId: String?): File =
            File(File(context.applicationContext.filesDir, DIRECTORY_NAME), userKey(userId))

        /** Legacy JSON skill file `filesDir/skills/<userKey>.json`. */
        internal fun legacyFile(context: Context, userId: String?): File =
            File(File(context.applicationContext.filesDir, LEGACY_DIRECTORY_NAME), "${userKey(userId)}.json")

        /** File-name key for one user's skill library; never escapes the skills directory. */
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
