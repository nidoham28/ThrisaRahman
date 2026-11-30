package me.rerere.ai.registry

import me.rerere.ai.provider.Modality
import me.rerere.ai.provider.ModelAbility
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayOutputStream

class ModelsDevCatalogTest {
    private val fixture = """
        {
          "anthropic": {
            "id": "anthropic",
            "name": "Anthropic",
            "models": {
              "claude-sonnet-4-5": {
                "id": "claude-sonnet-4-5",
                "name": "Claude Sonnet 4.5",
                "attachment": true,
                "reasoning": true,
                "tool_call": true,
                "modalities": { "input": ["text", "image", "pdf"], "output": ["text"] },
                "limit": { "context": 200000, "output": 64000 },
                "cost": { "input": 3, "output": 15 }
              }
            }
          },
          "openrouter": {
            "models": {
              "anthropic/claude-sonnet-4.5": {
                "id": "anthropic/claude-sonnet-4.5",
                "reasoning": true,
                "tool_call": true,
                "modalities": { "input": ["text", "image"], "output": ["text"] },
                "limit": { "context": 1000000 },
                "canonical_model_id": "anthropic/claude-sonnet-4-5"
              },
              "openai/gpt-oss-120b": {
                "id": "openai/gpt-oss-120b",
                "reasoning": true,
                "tool_call": true,
                "modalities": { "input": ["text"], "output": ["text"] },
                "limit": { "context": 131072 }
              },
              "moonshotai/kimi-k3": {
                "id": "moonshotai/kimi-k3",
                "reasoning": true,
                "tool_call": true,
                "modalities": { "input": ["text", "image"], "output": ["text"] }
              }
            }
          },
          "siliconflow": {
            "models": {
              "Pro/deepseek-ai/DeepSeek-V3": {
                "id": "Pro/deepseek-ai/DeepSeek-V3",
                "reasoning": false,
                "tool_call": true,
                "modalities": { "input": ["text"], "output": ["text"] },
                "limit": { "context": 164000 }
              },
              "kimi-k3": {
                "id": "kimi-k3",
                "reasoning": true,
                "tool_call": null,
                "modalities": { "input": ["text"], "output": ["text"] }
              }
            }
          },
          "alibaba": {
            "models": {
              "qwen3-8b": {
                "id": "qwen3-8b",
                "reasoning": true,
                "tool_call": true,
                "modalities": { "input": ["text"], "output": ["text"] }
              },
              "kimi-k3": {
                "id": "kimi-k3",
                "reasoning": true,
                "tool_call": true,
                "modalities": { "input": ["text", "image"], "output": ["text"] }
              }
            }
          },
          "openai": {
            "models": {
              "o3-mini": {
                "id": "o3-mini",
                "reasoning": true,
                "tool_call": true,
                "modalities": { "input": ["text"], "output": ["text"] },
                "limit": { "context": 200000 }
              }
            }
          },
          "google": {
            "models": {
              "gemini-2.5-flash-image": {
                "id": "gemini-2.5-flash-image",
                "modalities": { "input": ["text", "image"], "output": ["text", "image"] }
              }
            }
          }
        }
    """.trimIndent()

    private val catalog = ModelsDevCatalog.decode(fixture.byteInputStream())

    private val visionInput = setOf(Modality.TEXT, Modality.IMAGE)
    private val textOnly = setOf(Modality.TEXT)
    private val toolReasoning = setOf(ModelAbility.TOOL, ModelAbility.REASONING)

    @Test
    fun findByExactIdAndName() {
        val sonnet = catalog.find("claude-sonnet-4-5")!!
        assertEquals(visionInput, sonnet.inputModalities)
        assertEquals(toolReasoning, sonnet.abilities)

        // A prefixed full id, a different letter case, or just the last segment of the name all resolve
        assertEquals(164000, catalog.find("Pro/deepseek-ai/DeepSeek-V3")!!.contextLength)
        assertEquals(164000, catalog.find("deepseek-v3")!!.contextLength)
        assertEquals(setOf(ModelAbility.TOOL), catalog.find("deepseek-v3")!!.abilities)
        assertEquals(textOnly, catalog.find("qwen3-8b")!!.inputModalities)
        assertEquals(visionInput, catalog.find("gemini-2.5-flash-image")!!.outputModalities)
        assertEquals(emptySet<ModelAbility>(), catalog.find("gemini-2.5-flash-image")!!.abilities)
    }

    @Test
    fun stripVariantSuffix() {
        assertEquals(131072, catalog.find("openai/gpt-oss-120b:free")!!.contextLength)
        assertEquals(131072, catalog.find("gpt-oss-120b:free")!!.contextLength)
    }

    @Test
    fun canonicalIdJoinsVotes() {
        // The openrouter record's canonical id points to claude-sonnet-4-5; when the two votes tie on context length, the larger value wins
        assertEquals(1_000_000, catalog.find("claude-sonnet-4-5")!!.contextLength)
        assertEquals(1_000_000, catalog.find("anthropic/claude-sonnet-4-5")!!.contextLength)
    }

    @Test
    fun mergeByMajority() {
        // Two of the three providers mark image input; a null tool_call counts as false, and 2:1 still counts as supported
        val kimi = catalog.find("kimi-k3")!!
        assertEquals(visionInput, kimi.inputModalities)
        assertEquals(toolReasoning, kimi.abilities)
        assertNull(kimi.contextLength)
    }

    @Test
    fun unknownModel() {
        assertNull(catalog.find("unknown-model-xyz"))
        assertNull(catalog.find(""))
    }

    @Test
    fun encodeRoundTrip() {
        val output = ByteArrayOutputStream()
        catalog.encodeTo(output)
        val encoded = output.toString(Charsets.UTF_8)
        assertFalse(encoded.contains("cost"))
        assertFalse(encoded.contains("pdf"))

        val decoded = ModelsDevCatalog.decode(encoded.byteInputStream())
        assertEquals(catalog.size, decoded.size)
        assertEquals(visionInput, decoded.find("kimi-k3")!!.inputModalities)
        assertEquals(1_000_000, decoded.find("claude-sonnet-4-5")!!.contextLength)
        assertEquals(visionInput, decoded.find("gemini-2.5-flash-image")!!.outputModalities)
    }

    @Test
    fun registryPrefersCatalogAndFallsBackToTokens() {
        try {
            ModelRegistry.installCatalog(catalog)
            // The token rules treat the whole o3 family as supporting image input, but the catalog data says o3-mini does not
            assertEquals(listOf(Modality.TEXT), ModelRegistry.MODEL_INPUT_MODALITIES.getData("o3-mini"))
            assertEquals(1_000_000, ModelRegistry.MODEL_CONTEXT_LENGTH.getData("claude-sonnet-4-5"))
            assertEquals(
                listOf(Modality.TEXT, Modality.IMAGE),
                ModelRegistry.MODEL_OUTPUT_MODALITIES.getData("gemini-2.5-flash-image")
            )
            assertEquals(listOf(ModelAbility.TOOL), ModelRegistry.MODEL_ABILITIES.getData("deepseek-v3"))
            // Models absent from the catalog fall back to the token rules
            assertEquals(
                listOf(Modality.TEXT, Modality.IMAGE),
                ModelRegistry.MODEL_INPUT_MODALITIES.getData("muse-spark")
            )
            assertEquals(
                listOf(ModelAbility.TOOL, ModelAbility.REASONING),
                ModelRegistry.MODEL_ABILITIES.getData("muse-spark")
            )
            assertEquals(1_000_000, ModelRegistry.MODEL_CONTEXT_LENGTH.getData("deepseek-v4-flash"))
            // When a model is in the catalog but missing a context length, the context length falls back to the token rules
            assertNull(ModelRegistry.MODEL_CONTEXT_LENGTH.getData("kimi-k3"))
        } finally {
            ModelRegistry.installCatalog(null)
        }
        assertEquals(
            listOf(Modality.TEXT, Modality.IMAGE),
            ModelRegistry.MODEL_INPUT_MODALITIES.getData("o3-mini")
        )
    }
}
