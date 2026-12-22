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
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

internal data class TermuxCommandOutput(
    val success: Boolean,
    val text: String,
)

internal object TermuxCommandToolExecutor {

    suspend fun execute(call: FunctionCall, context: Context): TermuxCommandOutput {
        return try {
            val workspace = File(context.applicationContext.filesDir, TermuxWorkspace.DIRECTORY_NAME)
            when (stringArgument(call, "action")) {
                "run_command" -> runCommand(call, context.applicationContext)
                "write_text_file" -> writeTextFile(call, workspace)
                "overwrite_text_file" -> overwriteTextFile(call, workspace)
                "create_directory" -> createDirectory(call, workspace)
                "install_package" -> runPackageAction(call, context.applicationContext, install = true)
                "remove_package" -> runPackageAction(call, context.applicationContext, install = false)
                "get_package" -> getPackageStatus(call, context.applicationContext)
                null -> fail("'action' is required and must be a string.")
                else -> fail("Unsupported Termux action.")
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (exception: Exception) {
            fail(exception.message ?: "Unable to run the Termux command.")
        }
    }

    private suspend fun runCommand(call: FunctionCall, context: Context): TermuxCommandOutput {
        val command = stringArgument(call, "command")
            ?.takeIf(String::isNotBlank)
            ?: return fail("'command' is required for run_command.")
        TermuxCommandPolicy.validationError(command)?.let { return fail(it) }

        val result = withTerminalService(context) { binder, complete ->
            binder.execute(command.trim()) { commandResult ->
                complete(Result.success(commandResult))
            }
        }
        return TermuxCommandOutput(result.success, result.toPlainText())
    }

    private fun writeTextFile(call: FunctionCall, workspace: File): TermuxCommandOutput {
        val path = stringArgument(call, "path")
            ?.takeIf(String::isNotBlank)
            ?: return fail("'path' is required for write_text_file.")
        val content = stringArgument(call, "content")
            ?: return fail("'content' is required and must be a string.")
        TermuxWorkspace.writeTextFile(workspace, path, content)
        val bytes = content.toByteArray(Charsets.UTF_8).size
        return TermuxCommandOutput(true, "Created $path ($bytes bytes).")
    }

    private fun overwriteTextFile(call: FunctionCall, workspace: File): TermuxCommandOutput {
        val path = stringArgument(call, "path")
            ?.takeIf(String::isNotBlank)
            ?: return fail("'path' is required for overwrite_text_file.")
        val content = stringArgument(call, "content")
            ?: return fail("'content' is required and must be a string.")
        TermuxWorkspace.overwriteTextFile(workspace, path, content)
        val bytes = content.toByteArray(Charsets.UTF_8).size
        return TermuxCommandOutput(true, "Updated $path ($bytes bytes).")
    }

    private fun createDirectory(call: FunctionCall, workspace: File): TermuxCommandOutput {
        val path = stringArgument(call, "path")
            ?.takeIf(String::isNotBlank)
            ?: return fail("'path' is required for create_directory.")
        TermuxWorkspace.createDirectory(workspace, path)
        return TermuxCommandOutput(true, "Created directory $path.")
    }

    private suspend fun runPackageAction(
        call: FunctionCall,
        context: Context,
        install: Boolean,
    ): TermuxCommandOutput {
        val packageName = stringArgument(call, "package")
            ?.takeIf(String::isNotBlank)
            ?: return fail("'package' is required for this package action.")
        TermuxCommandPolicy.packageValidationError(packageName)?.let { return fail(it) }

        val (success, message) = withTerminalService(context) { binder, complete ->
            binder.runPackageCommand(packageName, install) { installed, result ->
                complete(Result.success(installed to result))
            }
        }
        return TermuxCommandOutput(success, message)
    }

    private suspend fun getPackageStatus(call: FunctionCall, context: Context): TermuxCommandOutput {
        val packageName = stringArgument(call, "package")
            ?.takeIf(String::isNotBlank)
            ?: return fail("'package' is required for get_package.")
        TermuxCommandPolicy.packageValidationError(packageName)?.let { return fail(it) }

        val (installed, failure) = withTerminalService(context) { binder, complete ->
            binder.checkPackageInstalled(packageName) { result, error ->
                complete(Result.success(result to error))
            }
        }
        if (installed == null) return fail(failure ?: "Unable to query package status.")
        return TermuxCommandOutput(
            true,
            if (installed) "$packageName is installed." else "$packageName is not installed.",
        )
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

    private fun fail(message: String): TermuxCommandOutput =
        TermuxCommandOutput(false, message)
}
