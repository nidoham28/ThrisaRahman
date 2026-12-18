package me.rerere.common.http

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

val JsonElement.jsonObjectOrNull: JsonObject?
    get() = this as? JsonObject

val JsonElement.jsonArrayOrNull: JsonArray?
    get() = this as? JsonArray

val JsonElement.jsonPrimitiveOrNull: JsonPrimitive?
    get() = this as? JsonPrimitive

/** When the value for [key] is a primitive, returns its string content; returns null when it is absent, null, or an object/array */
fun JsonObject.stringOrNull(key: String): String? = this[key]?.jsonPrimitiveOrNull?.contentOrNull

fun JsonObject.getByKey(key: String): String {
    return evaluateJsonExpr(key, this)
}
