package com.naira.assistant.core.tools.skill

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

/** Largest Markdown skill file that can be imported, matching Agora's 1 MiB bound. */
internal const val MAX_SKILL_IMPORT_BYTES = 1_048_576

/**
 * Reads one user-picked Markdown file for the skill library.
 *
 * Mirrors Agora's import contract: only `.md` display names are accepted, the payload is bounded to
 * [MAX_SKILL_IMPORT_BYTES], decoded as strict UTF-8 off the main thread by the caller, and the
 * suffix is normalized to lowercase `.md`. Existing files are rejected later by
 * [SkillManager.createFile] rather than overwritten.
 */
internal fun readSkillMarkdown(
    context: Context,
    uri: Uri,
): Pair<String, String> {
    val resolver = context.contentResolver
    var reportedSize: Long? = null
    var sourceFileName: String? = null
    resolver.query(
        uri,
        arrayOf(OpenableColumns.SIZE, OpenableColumns.DISPLAY_NAME),
        null,
        null,
        null,
    )?.use { cursor ->
        if (cursor.moveToFirst()) {
            val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                reportedSize = cursor.getLong(sizeIndex)
            }
            val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIndex >= 0 && !cursor.isNull(nameIndex)) {
                sourceFileName = cursor.getString(nameIndex)
            }
        }
    }
    require(reportedSize == null || reportedSize <= MAX_SKILL_IMPORT_BYTES) {
        "Skill file must be 1 MB or smaller"
    }
    val sourceName = sourceFileName
        ?.takeIf(String::isNotBlank)
        ?: "skill-${System.currentTimeMillis()}.md"
    require(sourceName.endsWith(".md", ignoreCase = true)) {
        "Select a Markdown (.md) file"
    }
    val fileName = sourceName.dropLast(3) + ".md"
    val bytes = resolver.openInputStream(uri)?.use { input ->
        val output = ByteArrayOutputStream(
            minOf(reportedSize?.toInt() ?: 8_192, MAX_SKILL_IMPORT_BYTES),
        )
        val buffer = ByteArray(8_192)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            require(total <= MAX_SKILL_IMPORT_BYTES) {
                "Skill file must be 1 MB or smaller"
            }
            output.write(buffer, 0, read)
        }
        output.toByteArray()
    } ?: error("Unable to open skill file")
    val content = Charsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
        .decode(ByteBuffer.wrap(bytes))
        .toString()
    return fileName to content
}
