package com.naira.assistant.presentation.terminal.tool.result.text

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Small JSON and string readers used by the model-facing text renderers. */
internal object JsonText {

    fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

    fun JsonElement.scalar(): String? = (this as? JsonPrimitive)?.contentOrNull

    /** Header values must stay on one line; multi-line text is JSON-quoted instead. */
    fun String.oneLine(): String =
        if ('\n' in this || '\r' in this) JsonPrimitive(this).toString() else this

}
