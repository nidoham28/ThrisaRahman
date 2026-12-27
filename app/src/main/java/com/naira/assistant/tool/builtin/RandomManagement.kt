package com.naira.assistant.tool.builtin

import com.naira.assistant.core.tools.executor.RandomPictureResult
import com.naira.assistant.core.tools.executor.RandomToolExecutor
import com.naira.assistant.domain.tool.ToolExecutionResult
import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import com.naira.assistant.tool.ManagedTool
import com.naira.assistant.tool.ToolEnvironment
import com.naira.assistant.tool.ToolJson
import com.naira.assistant.tool.ToolManagement
import com.naira.assistant.tool.ToolResults
import com.naira.assistant.tool.managedTool
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject

/** Device-side randomness: numbers, coins and a random gallery photo as independent tools. */
object RandomManagement : ToolManagement() {

    override val tools: List<ManagedTool> = listOf(
        managedTool(
            name = "random_number",
            description = "Generates a true device-side random integer between inclusive min and max. Use when the user asks for a random number. Never invent a random value yourself.",
            parameters = ToolParameters(
                properties = mapOf(
                    "min" to ToolProperty("integer", "Inclusive lower bound; defaults to 1."),
                    "max" to ToolProperty("integer", "Inclusive upper bound; defaults to 100."),
                ),
            ),
            execute = { args, _ ->
                ToolResults.fromJson(RandomToolExecutor.executeRandomNumber(ToolJson.actionArgs(args)))
            },
        ),
        managedTool(
            name = "random_boolean",
            description = "Generates a true device-side random boolean for a coin flip or yes/no outcome. Use when the user asks for a coin flip, heads/tails, or a random yes/no. Never invent the outcome.",
            parameters = ToolParameters(
                properties = mapOf(
                    "guess" to ToolProperty("boolean", "The user's explicit guess when made: true for heads/yes, false for tails/no."),
                ),
            ),
            execute = { args, _ ->
                ToolResults.fromJson(RandomToolExecutor.executeRandomBoolean(ToolJson.actionArgs(args)))
            },
        ),
        managedTool(
            name = "random_picture",
            description = "Selects a random photo from the device's photo library and attaches it to the result. Use when the user asks for a random photo or picture. Photo/media permission is required.",
            parameters = ToolParameters(),
            ioBound = true,
            execute = { args, environment -> executeRandomPicture(environment, args) },
        ),
    )

    /**
     * Runs the random-picture tool with the same failure contract as screen tools:
     * exceptions become structured error JSON, and the picked photo is attached to the result.
     */
    private suspend fun executeRandomPicture(
        environment: ToolEnvironment,
        args: JsonObject,
    ): ToolExecutionResult {
        val outcome = try {
            withContext(Dispatchers.IO) {
                RandomToolExecutor.executeRandomPicture(ToolJson.actionArgs(args), environment.appContext)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (exception: Exception) {
            RandomPictureResult(ToolResults.failureJson("random_picture", exception), null)
        }
        return ToolResults.fromJson(
            response = outcome.response,
            image = outcome.image,
            imageMimeType = "image/jpeg",
        )
    }
}
