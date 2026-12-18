package com.naira.assistant.core.tools.executor

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import com.naira.assistant.domain.FunctionCall
import com.nidoham.terminal.TerminalService
import com.nidoham.terminal.TermuxCommandPolicy
import com.nidoham.terminal.TermuxWorkspace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

internal object TermuxCommandToolExecutor {

    suspend fun execute(call: FunctionCall, context: Context): JsonObject {
        return try {
            val workspace = File(context.applicationContext.filesDir, TermuxWorkspace.DIRECTORY_NAME)
            when (stringArgument(call, "action")) {
                "run_command" -> runCommand(call, context.applicationContext)
                "write_text_file" -> writeTextFile(call, workspace)
                "create_directory" -> createDirectory(call, workspace)
                "install_package" -> runPackageAction(call, context.applicationContext, install = true)
                "remove_package" -> runPackageAction(call, context.applicationContext, install = false)
                "get_package" -> getPackageStatus(call, context.applicationContext)
                null -> error("'action' is required and must be a string.")
                else -> error("Unsupported Termux action.")
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (exception: Exception) {
            error(exception.message ?: "Unable to run the Termux command.")
        }
    }

    private suspend fun runCommand(call: FunctionCall, context: Context): JsonObject {
        val command = stringArgument(call, "command")
            ?.takeIf(String::isNotBlank)
            ?: return error("'command' is required for run_command.")
        TermuxCommandPolicy.validationError(command)?.let { return error(it) }

        val (exitCode, output) = withTerminalService(context) { binder, complete ->
            binder.runCommand(command.trim()) { code, result ->
                complete(Result.success(code to result))
            }
        }
        return buildJsonObject {
            put("success", exitCode == 0)
            put("command", command.trim())
            put("exit_code", exitCode)
            put("output", output)
            if (exitCode != 0) put("error", output.ifBlank { "Command failed." })
        }
    }

    private fun writeTextFile(call: FunctionCall, workspace: File): JsonObject {
        val path = stringArgument(call, "path")
            ?.takeIf(String::isNotBlank)
            ?: return error("'path' is required for write_text_file.")
        val content = stringArgument(call, "content")
            ?: return error("'content' is required and must be a string.")
        TermuxWorkspace.writeTextFile(workspace, path, content)
        return buildJsonObject {
            put("success", true)
            put("path", path)
            put("bytes_written", content.toByteArray(Charsets.UTF_8).size)
            put("message", "Created a new text file in the Termux workspace.")
        }
    }

    private fun createDirectory(call: FunctionCall, workspace: File): JsonObject {
        val path = stringArgument(call, "path")
            ?.takeIf(String::isNotBlank)
            ?: return error("'path' is required for create_directory.")
        TermuxWorkspace.createDirectory(workspace, path)
        return buildJsonObject {
            put("success", true)
            put("path", path)
            put("message", "Directory is available in the Termux workspace.")
        }
    }

    private suspend fun runPackageAction(
        call: FunctionCall,
        context: Context,
        install: Boolean,
    ): JsonObject {
        val packageName = stringArgument(call, "package")
            ?.takeIf(String::isNotBlank)
            ?: return error("'package' is required for this package action.")
        TermuxCommandPolicy.packageValidationError(packageName)?.let { return error(it) }

        val (success, message) = withTerminalService(context) { binder, complete ->
            binder.runPackageCommand(packageName, install) { installed, result ->
                complete(Result.success(installed to result))
            }
        }
        return buildJsonObject {
            put("success", success)
            put("package", packageName)
            put("action", if (install) "install" else "remove")
            put("message", message)
            if (!success) put("error", message)
        }
    }

    private suspend fun getPackageStatus(call: FunctionCall, context: Context): JsonObject {
        val packageName = stringArgument(call, "package")
            ?.takeIf(String::isNotBlank)
            ?: return error("'package' is required for get_package.")
        TermuxCommandPolicy.packageValidationError(packageName)?.let { return error(it) }

        val (installed, failure) = withTerminalService(context) { binder, complete ->
            binder.checkPackageInstalled(packageName) { result, error ->
                complete(Result.success(result to error))
            }
        }
        if (installed == null) return error(failure ?: "Unable to query package status.")
        return buildJsonObject {
            put("success", true)
            put("package", packageName)
            put("installed", installed)
        }
    }

    private fun stringArgument(call: FunctionCall, name: String): String? {
        val value = call.args[name] as? JsonPrimitive ?: return null
        return value.content.takeIf { value.isString }
    }

    private suspend fun <T> withTerminalService(
        context: Context,
        onConnected: (TerminalService.TerminalBinder, (Result<T>) -> Unit) -> Unit,
    ): T = suspendCancellableCoroutine { continuation ->
        val completed = AtomicBoolean(false)
        val bound = AtomicBoolean(false)
        lateinit var connection: ServiceConnection

        fun unbind() {
            if (bound.compareAndSet(true, false)) {
                try {
                    context.unbindService(connection)
                } catch (_: IllegalArgumentException) {
                    // The system can remove a connection after the service process exits.
                }
            }
        }

        fun finish(result: Result<T>) {
            if (completed.compareAndSet(false, true)) {
                unbind()
                continuation.resumeWith(result)
            }
        }

        connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                val terminalBinder = binder as? TerminalService.TerminalBinder
                if (terminalBinder == null) {
                    finish(Result.failure(IllegalStateException("Unable to connect to the Termux service.")))
                    return
                }

                try {
                    onConnected(terminalBinder, ::finish)
                } catch (exception: Exception) {
                    finish(Result.failure(exception))
                }
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                finish(Result.failure(IllegalStateException("The Termux service disconnected.")))
            }
        }

        continuation.invokeOnCancellation {
            completed.set(true)
            unbind()
        }

        try {
            val isBound = context.bindService(
                Intent(context, TerminalService::class.java),
                connection,
                Context.BIND_AUTO_CREATE,
            )
            if (!isBound) {
                finish(Result.failure(IllegalStateException("Unable to bind to the Termux service.")))
            } else {
                bound.set(true)
                if (completed.get()) unbind()
            }
        } catch (exception: Exception) {
            finish(Result.failure(exception))
        }
    }

    private fun error(message: String): JsonObject = buildJsonObject {
        put("success", false)
        put("error", message)
    }
}
