package com.naira.assistant.tool.builtin

import com.naira.assistant.core.tools.executor.RandomPictureResult
import com.naira.assistant.core.tools.executor.RandomToolExecutor
import com.naira.assistant.domain.tool.ToolExecutionResult
import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import com.naira.assistant.tool.ToolEnvironment
import com.naira.assistant.tool.ToolJson
import com.naira.assistant.tool.ToolManagement
import com.naira.assistant.tool.ToolResults
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

const val RANDOM_MANAGEMENT_TOOL_NAME = "random_management"

@Suppress("EnumEntryName")
@Serializable
enum class RandomManagementAction {
    @SerialName("random_number") random_number,
    @SerialName("random_boolean") random_boolean,
    @SerialName("random_picture") random_picture,
}

@Serializable
data class RandomManagementArgs(
    val action: RandomManagementAction,
    val min: Int? = null,
    val max: Int? = null,
    val guess: Boolean? = null,
)

/** Device-side randomness: numbers, coins and a random gallery photo. */
object RandomManagement : ToolManagement() {

    override val name: String = RANDOM_MANAGEMENT_TOOL_NAME

    override val description: String =
        "Generates a device-side random number or boolean, or selects a random photo from the device. Use when the user requests a random number, coin flip or yes/no outcome, or a random photo from their library. Set action to random_number, random_boolean, or random_picture; photo/media permission is required only for random_picture. Never invent a random outcome or describe a photo before the tool returns it; this does not generate or edit images."

    override val parameters: ToolParameters = ToolParameters(
        properties = mapOf(
            "action" to ToolProperty("string", "Random capability to run. One of: random_number, random_boolean, random_picture."),
            "min" to ToolProperty("integer", "Inclusive random-number lower bound; defaults to 1."),
            "max" to ToolProperty("integer", "Inclusive random-number upper bound; defaults to 100."),
            "guess" to ToolProperty("boolean", "The user's explicit true/false guess, if one was made."),
        ),
        required = listOf("action"),
    )

    override suspend fun execute(args: JsonObject, environment: ToolEnvironment): ToolExecutionResult {
        val action = (args["action"] as? JsonPrimitive)?.contentOrNull
            ?: return ToolResults.fromJson(
                buildJsonObject {
                    put("success", false)
                    put("error", "A valid random management action is required.")
                },
            )
        if (action == "random_picture") {
            return executeRandomPicture(environment, args)
        }
        val actionArgs = ToolJson.actionArgs(args)
        val response = when (action) {
            "random_number" -> RandomToolExecutor.executeRandomNumber(actionArgs)
            "random_boolean" -> RandomToolExecutor.executeRandomBoolean(actionArgs)
            else -> buildJsonObject {
                put("success", false)
                put("error", "Unknown random management action '$action'.")
            }
        }
        return ToolResults.fromJson(response)
    }

    /**
     * Runs the random-picture action with the same failure contract as screen actions:
     * exceptions become structured error JSON, and the picked photo is attached to the result.
     */
    private suspend fun executeRandomPicture(
        environment: ToolEnvironment,
        args: JsonObject,
    ): ToolExecutionResult {
        val outcome = try {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                RandomToolExecutor.executeRandomPicture(ToolJson.actionArgs(args), environment.appContext)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (exception: Exception) {
            RandomPictureResult(ToolResults.failureJson(name, exception), null)
        }
        return ToolResults.fromJson(
            response = outcome.response,
            image = outcome.image,
            imageMimeType = "image/jpeg",
        )
    }
}
