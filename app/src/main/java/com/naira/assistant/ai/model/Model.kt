package com.naira.assistant.ai.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.uuid.Uuid

@Serializable
@SerialName("me.rerere.ai.provider.Model")
data class Model(
    val modelId: String = "",
    val displayName: String = "",
    val id: Uuid = Uuid.random(),
    val type: ModelType = ModelType.CHAT,
    val inputModalities: List<Modality> = listOf(Modality.TEXT),
    val outputModalities: List<Modality> = listOf(Modality.TEXT),
    val abilities: List<ModelAbility> = emptyList(),
    val tools: Set<BuiltInTools> = emptySet(),
    // Context window size (tokens)
    val contextLength: Int = 1_000_000,
)

/**
 * Filters models by space-separated keywords: case-insensitive, and every keyword must match part of the
 * model ID or display name. Keyword order does not matter. With no keywords, returns the original list.
 */
fun List<Model>.filterByKeywords(query: String): List<Model> {
    val keywords = query.split(" ").filter { it.isNotBlank() }
    if (keywords.isEmpty()) return this
    return filter { model ->
        keywords.all { keyword ->
            model.modelId.contains(keyword, ignoreCase = true) ||
                model.displayName.contains(keyword, ignoreCase = true)
        }
    }
}

@Serializable
@SerialName("me.rerere.ai.provider.ModelType")
enum class ModelType {
    CHAT,
    IMAGE,
    EMBEDDING,
}

@Serializable
@SerialName("me.rerere.ai.provider.Modality")
enum class Modality {
    TEXT,
    IMAGE,
}

@Serializable
@SerialName("me.rerere.ai.provider.ModelAbility")
enum class ModelAbility {
    TOOL,
    REASONING,
}

// Built-in tool options offered by the model (provider)
@Serializable
@SerialName("me.rerere.ai.provider.BuiltInTools")
sealed class BuiltInTools {
    // https://ai.google.dev/gemini-api/docs/google-search?hl=zh-cn
    @Serializable
    @SerialName("search")
    data object Search : BuiltInTools()

    // https://ai.google.dev/gemini-api/docs/url-context?hl=zh-cn
    @Serializable
    @SerialName("url_context")
    data object UrlContext : BuiltInTools()

    @Serializable
    @SerialName("image_generation")
    data object ImageGeneration : BuiltInTools()
}
