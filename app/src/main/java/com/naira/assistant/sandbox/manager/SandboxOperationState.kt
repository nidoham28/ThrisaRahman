package com.naira.assistant.sandbox.manager

import com.naira.assistant.sandbox.RootfsInstallPhase
import com.naira.assistant.sandbox.download.DownloadProgress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/**
 * The observable state of the sandbox and the runner of its long operations. Only one operation
 * runs at a time; the user can cancel the running operation, and a reset cancels it and keeps new
 * ones out until it finishes.
 */
internal class SandboxOperationState(
    /** Receives the message of an operation that failed on its own; the error also goes to [appendOutput]. */
    private val reportFailure: (message: String) -> Unit,
) {
    private val lock = Any()
    private var resetting = false
    private var scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var running: Job? = null

    private val _terminalOutput = MutableStateFlow("")
    private val _isBusy = MutableStateFlow(false)
    private val _isInstallingRootfs = MutableStateFlow(false)
    private val _downloadProgress = MutableStateFlow<DownloadProgress?>(null)
    private val _rootfsPhase = MutableStateFlow<RootfsInstallPhase?>(null)
    private val _packageOperation = MutableStateFlow<String?>(null)
    private val snackbarMessages = Channel<String>(Channel.UNLIMITED)

    val terminalOutput: StateFlow<String> = _terminalOutput.asStateFlow()
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()
    val isInstallingRootfs: StateFlow<Boolean> = _isInstallingRootfs.asStateFlow()
    val downloadProgress: StateFlow<DownloadProgress?> = _downloadProgress.asStateFlow()
    val rootfsPhase: StateFlow<RootfsInstallPhase?> = _rootfsPhase.asStateFlow()

    /** Short description of the package operation in progress (for example "Installing python3"), or null. */
    val packageOperation: StateFlow<String?> = _packageOperation.asStateFlow()
    val snackbarMessage: Flow<String> = snackbarMessages.receiveAsFlow()

    fun appendOutput(text: String) {
        _terminalOutput.value = bounded(_terminalOutput.value + text)
    }

    fun clearOutput() {
        _terminalOutput.value = ""
    }

    fun setPhase(phase: RootfsInstallPhase?) {
        _rootfsPhase.value = phase
    }

    fun setDownloadProgress(progress: DownloadProgress?) {
        _downloadProgress.value = progress
    }

    fun setPackageOperation(label: String?) {
        _packageOperation.value = label
    }

    fun emitSnackbar(message: String) = check(snackbarMessages.trySend(message).isSuccess)

    /** Cancels the running operation, if any, without clearing the state the operation itself owns. */
    fun cancel() {
        synchronized(lock) { running }?.cancel()
    }

    /** Starts [action] unless another operation or a reset is in progress; its failure is reported once. */
    fun launch(installing: Boolean = false, action: suspend () -> Unit) {
        synchronized(lock) {
            if (!isIdle()) return
            _isBusy.value = true
            _isInstallingRootfs.value = installing
            // LAZY lets `running` be assigned before the body can finish and clear it.
            val job = scope.launch(start = CoroutineStart.LAZY) {
                try {
                    action()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    val message = error.message ?: error.javaClass.simpleName
                    appendOutput("Error: $message\n")
                    reportFailure(message)
                }
            }
            // Cleanup lives in completion, not in the coroutine body: cancelling a lazy job before
            // it starts never runs the body, and the screen must still return to idle.
            job.invokeOnCompletion { cause ->
                if (cause is CancellationException) appendOutput("Cancelled.\n")
                synchronized(lock) {
                    if (running === job) {
                        running = null
                        _isBusy.value = false
                        _isInstallingRootfs.value = false
                        _downloadProgress.value = null
                        _rootfsPhase.value = null
                        _packageOperation.value = null
                    }
                }
            }
            running = job
            job.start()
        }
    }

    /** True when neither an operation nor a reset is running; call inside [exclusive]. */
    fun isIdle(): Boolean = !(resetting || _isBusy.value || _isInstallingRootfs.value)

    /** Serializes a state change with the launch and reset bookkeeping. */
    fun <T> exclusive(block: () -> T): T = synchronized(lock) { block() }

    /** Cancels the running operation and returns the scope to wait for before the rootfs is touched. */
    fun beginReset(): CoroutineScope = synchronized(lock) {
        resetting = true
        _isBusy.value = true
        scope.also { it.cancel() }
    }

    /** Keeps operations out once the cancelled one has finished. */
    fun markResetting() {
        synchronized(lock) { _isBusy.value = true }
    }

    /** Admits operations again on a fresh scope. */
    fun finishReset() {
        synchronized(lock) {
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            running = null
            resetting = false
            _isBusy.value = false
            _isInstallingRootfs.value = false
            _rootfsPhase.value = null
            _downloadProgress.value = null
            _packageOperation.value = null
        }
    }

    private fun bounded(output: String): String {
        if (output.length <= MAX_OUTPUT_CHARS) return output
        val cut = output.length - MAX_OUTPUT_CHARS
        val marker = "... (earlier output truncated) ...\n"
        val tailStart = (output.indexOf('\n', cut).takeIf { it >= 0 }?.plus(1) ?: cut).coerceAtMost(output.length)
        return marker + output.substring(tailStart)
    }

    private companion object {
        const val MAX_OUTPUT_CHARS = 200_000
    }
}
