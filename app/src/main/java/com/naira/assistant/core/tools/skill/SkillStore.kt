package com.naira.assistant.core.tools.skill

import android.content.Context
import android.util.Log
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * One authored skill as it is stored on disk.
 *
 * This is deliberately text-only: it carries no steps and therefore cannot name a tool. A stored
 * skill is knowledge the model reads, never a capability it can call, so an authored skill can
 * never widen what the assistant is able to execute. Playbooks that call tools stay in code
 * (`Skills.kt`), where every referenced tool name is checked against the registry.
 *
 * @param origin [SkillOrigin] name. [SkillOrigin.BUILT_IN] is never stored.
 */
@Serializable
data class StoredSkill(
    val id: String,
    val title: String,
    val summary: String,
    val tags: List<String> = emptyList(),
    val whenToUse: List<String> = emptyList(),
    val whenNotToUse: List<String> = emptyList(),
    val knowledge: List<String> = emptyList(),
    val pitfalls: List<String> = emptyList(),
    val successCriteria: List<String> = emptyList(),
    val origin: String = SkillOrigin.USER.name,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
) {
    /** Converts the stored row into the skill the catalog and the model work with. */
    fun toDefinition(): SkillDefinition = SkillDefinition(
        id = id,
        title = title,
        summary = summary,
        tags = tags,
        // A text-only skill still needs selection rules, so the summary doubles as the fallback.
        // Without it a hand-edited or older record would be unreachable from `find_skills`.
        whenToUse = whenToUse.ifEmpty { listOf(summary) },
        whenNotToUse = whenNotToUse,
        steps = emptyList(),
        knowledge = knowledge,
        pitfalls = pitfalls,
        successCriteria = successCriteria,
        // Only an author may own a stored skill. A stored BUILT_IN row is coerced to USER so a
        // local file can never impersonate app-defined guidance the user may not edit.
        origin = SkillOrigin.fromName(origin).let { if (it.isEditable) it else SkillOrigin.USER },
    )
}

/**
 * Persistent storage for skills the developer or the user authored.
 *
 * Skills are per user, so switching accounts never leaks one person's instructions into another
 * person's prompt. Each user's list is one JSON file, which keeps a long body of guidance out of
 * `SharedPreferences` (it is a text document, not a setting).
 *
 * Writes are atomic — a temp file is renamed over the target — so an interrupted save can never
 * truncate a skill list the user spent time on. Reading never throws: a corrupt or unreadable file
 * yields an empty list and a log line, because a missing extension is a smaller problem than a
 * prompt that fails to build.
 */
class SkillStore(context: Context) {

    private val root = File(context.applicationContext.filesDir, DIRECTORY_NAME)

    /** Every stored skill for [userId], in the order they were added. */
    fun load(userId: String?): List<StoredSkill> {
        val file = fileFor(userId)
        if (!file.isFile) return emptyList()
        return try {
            val raw = file.readText()
            if (raw.isBlank()) return emptyList()
            json.decodeFromString<List<StoredSkill>>(raw)
                .filter { it.id.isNotBlank() && it.title.isNotBlank() && it.summary.isNotBlank() }
        } catch (t: Exception) {
            Log.w(TAG, "Couldn't read stored skills; treating the list as empty", t)
            emptyList()
        }
    }

    /**
     * Adds or replaces one skill and returns the list that is now on disk.
     *
     * An id that already exists is updated in place, so editing a skill never duplicates it; a new
     * id is appended. The resulting list is returned so callers need no second read.
     */
    @Synchronized
    fun upsert(skill: StoredSkill, userId: String?): List<StoredSkill> {
        val cleaned = skill.normalized()
        val current = load(userId)
        val now = System.currentTimeMillis()
        val existing = current.firstOrNull { it.id == cleaned.id }
        val merged = cleaned.copy(
            createdAt = existing?.createdAt?.takeIf { it > 0 } ?: now,
            updatedAt = now,
        )
        val next = if (existing == null) {
            current + merged
        } else {
            current.map { if (it.id == merged.id) merged else it }
        }
        write(next, userId)
        return next
    }

    /** Removes one skill by id and returns the remaining list. Unknown ids are ignored. */
    @Synchronized
    fun remove(id: String, userId: String?): List<StoredSkill> {
        val next = load(userId).filterNot { it.id == id }
        write(next, userId)
        return next
    }

    /** Deletes every stored skill for [userId] and returns the empty list. */
    @Synchronized
    fun clear(userId: String?): List<StoredSkill> {
        val file = fileFor(userId)
        if (file.exists() && !file.delete()) {
            Log.w(TAG, "Couldn't delete the stored skill file")
        }
        return emptyList()
    }

    private fun write(skills: List<StoredSkill>, userId: String?) {
        val file = fileFor(userId)
        if (skills.isEmpty()) {
            if (file.exists() && !file.delete()) {
                Log.w(TAG, "Couldn't remove the now-empty skill file")
            }
            return
        }
        try {
            if (!root.exists()) root.mkdirs()
            val payload = json.encodeToString(skills)
            // Temp file + rename: a crash mid-write leaves the previous list intact instead of a
            // half-written JSON document that would fail to parse on the next launch.
            val temp = File(file.parentFile, "${file.name}.tmp")
            temp.writeText(payload)
            if (!temp.renameTo(file)) {
                file.writeText(payload)
                temp.delete()
            }
        } catch (t: Exception) {
            Log.e(TAG, "Couldn't save stored skills", t)
        }
    }

    private fun fileFor(userId: String?): File = File(root, "${userKey(userId)}.json")

    private fun StoredSkill.normalized(): StoredSkill = copy(
        id = id.trim().lowercase(Locale.ROOT),
        title = title.trim(),
        summary = summary.trim(),
        whenToUse = whenToUse.map(String::trim).filter(String::isNotEmpty),
        whenNotToUse = whenNotToUse.map(String::trim).filter(String::isNotEmpty),
        knowledge = knowledge.map(String::trim).filter(String::isNotEmpty),
        pitfalls = pitfalls.map(String::trim).filter(String::isNotEmpty),
        successCriteria = successCriteria.map(String::trim).filter(String::isNotEmpty),
        origin = SkillOrigin.fromName(origin)
            .let { if (it.isEditable) it.name else SkillOrigin.USER.name },
    )

    private companion object {
        const val TAG = "SkillStore"
        const val DIRECTORY_NAME = "skills"

        /**
         * File name for one user.
         *
         * Supabase UIDs are URL-safe, but the value is sanitized anyway: a stray path separator
         * would otherwise place the file outside the skills directory.
         */
        fun userKey(userId: String?): String {
            val raw = userId?.trim().orEmpty()
            if (raw.isEmpty()) return "local"
            return raw.lowercase(Locale.ROOT).map { character ->
                if (character.isLetterOrDigit() || character == '-' || character == '_') character
                else '_'
            }.joinToString("")
        }

        val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }
}

/**
 * Validates one authored skill before it is saved.
 *
 * Returning a message instead of throwing keeps the screen able to show the problem next to the
 * field, and keeps the rule unit-testable without an Android context.
 */
fun validateSkillInput(title: String, summary: String, knowledge: List<String>): String? = when {
    title.isBlank() -> "Enter a title."
    title.trim().length > MAX_SKILL_TITLE_LENGTH ->
        "Keep the title to $MAX_SKILL_TITLE_LENGTH characters or fewer."
    summary.isBlank() -> "Enter a one-line summary."
    summary.trim().length > MAX_SKILL_SUMMARY_LENGTH ->
        "Keep the summary to $MAX_SKILL_SUMMARY_LENGTH characters or fewer."
    knowledge.none { it.isNotBlank() } -> "Add at least one guidance line."
    knowledge.count { it.isNotBlank() } > MAX_SKILL_KNOWLEDGE_LINES ->
        "Keep the guidance to $MAX_SKILL_KNOWLEDGE_LINES lines or fewer."
    else -> null
}

/**
 * Derives a stable snake_case id from a skill title.
 *
 * The id is what `get_skill` accepts, so it has to be stable, unique within the catalog, and
 * ASCII snake_case like every built-in id. A non-ASCII title (a Bangla title, for example) has no
 * slug-able characters; a short generated suffix keeps the skill addressable instead of producing
 * an id the model cannot reliably reproduce.
 */
fun skillIdFromTitle(
    title: String,
    existingIds: Set<String>,
    suffix: String = UUID.randomUUID().toString().take(6),
): String {
    val slug = title.trim()
        .lowercase(Locale.ROOT)
        // ASCII only on purpose: the id is a wire value the model must copy exactly, so allowing
        // other scripts here would produce ids that fail the catalog's own snake_case contract.
        .map { character -> if (character in 'a'..'z' || character in '0'..'9') character else ' ' }
        .joinToString("")
        .trim()
        .replace(WHITESPACE, "_")
        .trim('_')
        .take(MAX_SKILL_ID_LENGTH)

    val base = slug.ifEmpty { "skill_$suffix" }
    if (base !in existingIds) return base
    var index = 2
    while ("${base}_$index" in existingIds) index++
    return "${base}_$index"
}

/** Bounds on an authored skill, enforced by [validateSkillInput] and by the editor UI. */
const val MAX_SKILL_TITLE_LENGTH = 60
const val MAX_SKILL_SUMMARY_LENGTH = 160
const val MAX_SKILL_KNOWLEDGE_LINES = 40
private const val MAX_SKILL_ID_LENGTH = 48
private val WHITESPACE = Regex("\\s+")
