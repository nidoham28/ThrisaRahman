package com.naira.assistant.ai.chat

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import com.naira.assistant.ai.util.json

/**
 * Type-safe schema for [UIMessagePart.metadata]
 *
 * At the serialization layer metadata is still a [JsonObject]; this only provides compile-time types for reading
 * and writing:
 * - Read: `part.metadataAs<ClaudeReasoningMetadata>()?.signature`
 * - Write: `part.metadata = ClaudeReasoningMetadata(signature = ...).toMetadata()`
 *
 * Every field must be nullable and its key must stay consistent with historical data (use [SerialName] when
 * necessary), otherwise metadata persisted in old sessions cannot be parsed
 */
sealed interface PartMetadata

/**
 * Metadata for a Claude thinking block; the signature must be carried when sending it back
 *
 * When [redactedData] is non-null this block is a redacted_thinking block with no visible text, and the encrypted
 * data is sent back as is
 */
@Serializable
@SerialName("me.rerere.ai.ui.ClaudeReasoningMetadata")
data class ClaudeReasoningMetadata(
    val signature: String? = null,
    @SerialName("claude_redacted_data")
    val redactedData: String? = null,
) : PartMetadata

/**
 * Metadata for an OpenAI Responses API reasoning item; the id and encrypted_content must be carried when sending
 * it back
 */
@Serializable
@SerialName("me.rerere.ai.ui.OpenAIReasoningMetadata")
data class OpenAIReasoningMetadata(
    @SerialName("reasoning_id")
    val reasoningId: String? = null,
    @SerialName("encrypted_content")
    val encryptedContent: String? = null,
) : PartMetadata

/**
 * The wire protocol that a raw server-tool block belongs to; independent of the actual provider brand.
 */
@Serializable
@SerialName("me.rerere.ai.ui.ServerToolProtocol")
enum class ServerToolProtocol {
    @SerialName("openai_responses")
    OPENAI_RESPONSES,

    @SerialName("anthropic_messages")
    ANTHROPIC_MESSAGES,

    @SerialName("google_generate_content")
    GOOGLE_GENERATE_CONTENT,

    @SerialName("google_interactions")
    GOOGLE_INTERACTIONS,
}

/**
 * Raw protocol block of a model API server-side tool.
 *
 * Common fields live on [UIMessagePart.ServerTool] itself; this keeps the endpoint's original call/result so
 * multi-turn requests can send them back as is. OpenAI Responses API usually only uses [call], while Claude uses
 * [call] and [result] separately.
 */
@Serializable
@SerialName("me.rerere.ai.ui.ServerToolMetadata")
data class ServerToolMetadata(
    @SerialName("server_tool_protocol")
    val protocol: ServerToolProtocol? = null,
    @SerialName("server_tool_call")
    val call: JsonObject? = null,
    @SerialName("server_tool_call_index")
    val callIndex: Int? = null,
    @SerialName("server_tool_result")
    val result: JsonObject? = null,
    @SerialName("server_tool_result_index")
    val resultIndex: Int? = null,
) : PartMetadata

/**
 * OpenRouter Chat Completions' structured reasoning_details; must be sent back as is when continuing a tool call
 * round.
 */
@Serializable
@SerialName("me.rerere.ai.ui.OpenRouterReasoningMetadata")
data class OpenRouterReasoningMetadata(
    @SerialName("openrouter_reasoning_details")
    val reasoningDetails: JsonArray? = null,
) : PartMetadata

/**
 * The thoughtSignature of a Google Gemini part; must be carried when sending it back
 */
@Serializable
@SerialName("me.rerere.ai.ui.GoogleThoughtMetadata")
data class GoogleThoughtMetadata(
    val thoughtSignature: String? = null,
) : PartMetadata

/**
 * Signature of a Google Interactions API thought / function_call step; must be sent back as is for stateless
 * multi-turn calls.
 *
 * It uses a different key from [GoogleThoughtMetadata] so that switching between generateContent and Interactions
 * never sends a signature from one protocol to the other.
 */
@Serializable
@SerialName("me.rerere.ai.ui.GoogleInteractionsMetadata")
data class GoogleInteractionsMetadata(
    @SerialName("interactions_signature")
    val signature: String? = null,
) : PartMetadata

/**
 * Metadata for the output part of file-editing tools (such as workspace_edit_file);
 * it carries unified diff text so the UI can render a diff view, and is never sent to the API
 */
@Serializable
@SerialName("me.rerere.ai.ui.DiffMetadata")
data class DiffMetadata(
    val diff: String? = null,
) : PartMetadata

/**
 * Parses metadata into a typed [PartMetadata]; returns null when parsing fails or metadata is null
 *
 * Because json is configured with ignoreUnknownKeys, metadata from different providers does not interfere
 * (for example, after switching provider, reasoning metadata written by OpenAI does not affect Claude's parsing)
 */
inline fun <reified T : PartMetadata> UIMessagePart.metadataAs(): T? = metadata?.let {
    runCatching { json.decodeFromJsonElement<T>(it) }.getOrNull()
}

/**
 * Encodes a typed [PartMetadata] into metadata [JsonObject]
 *
 * Because json is configured with explicitNulls = false, fields whose value is null are not written
 */
inline fun <reified T : PartMetadata> T.toMetadata(): JsonObject =
    json.encodeToJsonElement(this).jsonObject
