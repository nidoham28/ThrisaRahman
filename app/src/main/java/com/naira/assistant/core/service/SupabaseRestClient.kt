package com.naira.assistant.core.service

import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

internal class SupabaseRestClient {
    suspend fun getJson(path: String): String {
        val query = parseQuery(path)
        val result = SupabaseClientProvider.client
            .from(query.table)
            .select(columns = Columns.raw(query.columns)) {
                filter {
                    query.filters.forEach { (column, value) -> eq(column, value) }
                }
            }
        return result.data
    }

    suspend fun upsert(table: String, row: Map<String, Any?>) {
        upsert(table, listOf(row))
    }

    suspend fun upsert(
        table: String,
        rows: List<Map<String, Any?>>,
        onConflict: String? = null,
    ) {
        if (rows.isEmpty()) return
        SupabaseClientProvider.client
            .from(table)
            .upsert(JsonArray(rows.map { it.toJsonObject() })) {
                this.onConflict = onConflict
            }
    }

    suspend fun patch(table: String, filter: String, values: Map<String, Any?>) {
        val filters = parseFilters(filter)
        require(filters.isNotEmpty()) { "A filtered update is required." }
        SupabaseClientProvider.client
            .from(table)
            .update(values.toJsonObject()) {
                filter {
                    filters.forEach { (column, value) -> eq(column, value) }
                }
            }
    }

    suspend fun delete(table: String, filter: String) {
        val filters = parseFilters(filter)
        require(filters.isNotEmpty()) { "A filtered delete is required." }
        SupabaseClientProvider.client
            .from(table)
            .delete {
                filter {
                    filters.forEach { (column, value) -> eq(column, value) }
                }
            }
    }

    private fun parseQuery(path: String): SelectQuery {
        val table = path.substringBefore('?').trimStart('/').also {
            require(it.isNotBlank()) { "A Supabase table is required." }
        }
        val parameters = path.substringAfter('?', "")
            .takeIf(String::isNotBlank)
            ?.split('&')
            ?.associate { pair ->
                val key = pair.substringBefore('=')
                val value = pair.substringAfter('=', "")
                decode(key) to decode(value)
            }.orEmpty()
        val select = parameters["select"] ?: "*"
        val filters = parameters
            .filterKeys { it != "select" }
            .map { (column, expression) ->
                parseEqualityFilter(column, expression)
            }
        return SelectQuery(table, select, filters)
    }

    private fun parseFilters(filter: String): List<Pair<String, String>> =
        filter.split('&')
            .filter(String::isNotBlank)
            .map { pair ->
                parseEqualityFilter(
                    decode(pair.substringBefore('=')),
                    decode(pair.substringAfter('=', "")),
                )
            }

    private fun parseEqualityFilter(column: String, expression: String): Pair<String, String> {
        require(column.isNotBlank()) { "A Supabase filter column is required." }
        val operator = expression.substringBefore('.')
        require(operator == "eq") { "Unsupported Supabase filter operator: $operator" }
        return column to expression.substringAfter('.', "")
    }

    private fun decode(value: String): String =
        URLDecoder.decode(value, StandardCharsets.UTF_8.name())

    private fun Map<String, Any?>.toJsonObject() =
        JsonObject(mapValues { (_, value) -> value.toJsonElement() })

    private fun Any?.toJsonElement(): JsonElement = when (this) {
        null -> JsonNull
        is JsonElement -> this
        is String -> JsonPrimitive(this)
        is Boolean -> JsonPrimitive(this)
        is Number -> JsonPrimitive(this)
        is Iterable<*> -> JsonArray(map { it.toJsonElement() })
        is Array<*> -> JsonArray(map { it.toJsonElement() })
        is Map<*, *> -> JsonObject(
            entries.associate { (key, value) ->
                require(key is String) { "Supabase JSON object keys must be strings." }
                key to value.toJsonElement()
            },
        )
        else -> error("Unsupported Supabase JSON value: ${this::class.simpleName}")
    }

    private data class SelectQuery(
        val table: String,
        val columns: String,
        val filters: List<Pair<String, String>>,
    )
}
