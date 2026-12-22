package com.nidoham.terminal

import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Binder
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

private const val MAX_PACKAGE_COMMAND_OUTPUT_CHARS = 8 * 1024

class TerminalService : Service() {
    interface Listener {
        fun onBootstrapStatusChanged(message: String)
        fun onBootstrapFailed(message: String)
        fun onSessionReady(session: TerminalSession)
        fun onSessionUpdated(session: TerminalSession)
        fun onSessionFinished(session: TerminalSession)
        fun onCursorStateChanged(enabled: Boolean)
    }

    inner class TerminalBinder : Binder(), TerminalCommandInterface {
        override fun execute(command: String, callback: (TerminalCommandResult) -> Unit) {
            this@TerminalService.executeCommand(command, callback)
        }

        fun attachListener(listener: Listener) {
            this@TerminalService.listener = listener
            requestTerminalSession()
        }

        fun retryBootstrap() {
            requestTerminalSession()
        }

        fun detachListener(listener: Listener) {
            if (this@TerminalService.listener === listener) {
                this@TerminalService.listener = null
            }
        }

        fun sendControl(codePoint: Int) {
            terminalSession?.writeCodePoint(false, codePoint)
        }

        fun sendInput(input: String) {
            val bytes = input.toByteArray(Charsets.UTF_8)
            terminalSession?.write(bytes, 0, bytes.size)
        }

        fun runPackageCommand(
            packageName: String,
            install: Boolean,
            callback: (success: Boolean, message: String) -> Unit,
        ) {
            this@TerminalService.runPackageCommand(packageName, install, callback)
        }

        fun checkPackageInstalled(
            packageName: String,
            callback: (installed: Boolean?, error: String?) -> Unit,
        ) {
            this@TerminalService.checkPackageInstalled(packageName, callback)
        }

        fun runCommand(
            command: String,
            callback: (exitCode: Int, output: String) -> Unit,
        ) {
            this@TerminalService.runCommand(command, callback)
        }

        fun installAllowedPackage(
            packageName: String,
            callback: (success: Boolean, message: String) -> Unit,
        ) {
            runPackageCommand(packageName, install = true, callback)
        }

        fun isPackageCommandInProgress(): Boolean = packageCommandInProgress
    }

    private val binder = TerminalBinder()
    private val bootstrapExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val bootstrapLock = Any()
    @Volatile
    private var listener: Listener? = null
    private var terminalSession: TerminalSession? = null
    @Volatile
    private var bootstrapInProgress = false
    @Volatile
    private var serviceDestroyed = false
    @Volatile
    private var packageCommandInProgress = false

    private val terminalSessionClient = object : TerminalSessionClient {
        override fun onTextChanged(changedSession: TerminalSession) {
            listener?.onSessionUpdated(changedSession)
        }

        override fun onTitleChanged(changedSession: TerminalSession) {
            listener?.onSessionUpdated(changedSession)
        }

        override fun onSessionFinished(finishedSession: TerminalSession) {
            listener?.onSessionFinished(finishedSession)
        }

        override fun onCopyTextToClipboard(session: TerminalSession, text: String) {
            val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText(null, text))
        }

        override fun onPasteTextFromClipboard(session: TerminalSession) {
            val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
            val clip = clipboard.primaryClip ?: return
            val text = clip.getItemAt(0).coerceToText(this@TerminalService).toString()
            session.getEmulator()?.paste(text)
        }

        override fun onBell(session: TerminalSession) = Unit

        override fun onColorsChanged(session: TerminalSession) {
            listener?.onSessionUpdated(session)
        }

        override fun onTerminalCursorStateChange(state: Boolean) {
            listener?.onCursorStateChanged(state)
        }

        override fun getTerminalCursorStyle(): Int? = null

        override fun logError(tag: String, message: String) {
            Log.e(tag, message)
        }

        override fun logWarn(tag: String, message: String) {
            Log.w(tag, message)
        }

        override fun logInfo(tag: String, message: String) {
            Log.i(tag, message)
        }

        override fun logDebug(tag: String, message: String) {
            Log.d(tag, message)
        }

        override fun logVerbose(tag: String, message: String) {
            Log.v(tag, message)
        }

        override fun logStackTraceWithMessage(tag: String, message: String, exception: Exception) {
            Log.e(tag, message, exception)
        }

        override fun logStackTrace(tag: String, exception: Exception) {
            Log.e(tag, exception.message, exception)
        }
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_NOT_STICKY

    override fun onUnbind(intent: Intent?): Boolean {
        stopSession()
        listener = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        serviceDestroyed = true
        bootstrapExecutor.shutdownNow()
        stopSession()
        super.onDestroy()
    }

    private fun requestTerminalSession() {
        terminalSession?.let {
            listener?.onSessionReady(it)
            return
        }

        val alreadyInProgress = synchronized(bootstrapLock) {
            if (bootstrapInProgress) {
                true
            } else {
                bootstrapInProgress = true
                false
            }
        }
        if (alreadyInProgress) {
            listener?.onBootstrapStatusChanged("Installing terminal bootstrap…")
            return
        }

        val installer = TerminalBootstrapInstaller(applicationContext)
        bootstrapExecutor.execute {
            try {
                val hasInstalledRootfs = installer.hasInstalledRootfs()
                val status = when {
                    !hasInstalledRootfs -> "Extracting terminal bootstrap…"
                    installer.hasPreparedRootfs() -> "Loading cached terminal rootfs…"
                    else -> "Preparing cached terminal rootfs…"
                }
                mainHandler.post {
                    if (!serviceDestroyed) listener?.onBootstrapStatusChanged(status)
                }

                val prefixDirectory = installer.installIfNeeded()
                mainHandler.post {
                    synchronized(bootstrapLock) {
                        bootstrapInProgress = false
                    }
                    if (serviceDestroyed) return@post
                    val activeListener = listener ?: return@post
                    try {
                        activeListener.onSessionReady(getOrCreateSession(prefixDirectory))
                    } catch (exception: Exception) {
                        Log.e("TerminalService", "Unable to start the bootstrap shell", exception)
                        activeListener.onBootstrapFailed(
                            exception.message ?: "Unable to start the bootstrap shell.",
                        )
                    }
                }
            } catch (exception: Exception) {
                Log.e("TerminalService", "Unable to install terminal bootstrap", exception)
                mainHandler.post {
                    synchronized(bootstrapLock) {
                        bootstrapInProgress = false
                    }
                    if (!serviceDestroyed) {
                        listener?.onBootstrapFailed(
                            exception.message ?: "Unable to install terminal bootstrap.",
                        )
                    }
                }
            }
        }
    }

    private fun runPackageCommand(
        packageName: String,
        install: Boolean,
        callback: (success: Boolean, message: String) -> Unit,
    ) {
        val termuxPackage = resolveTermuxPackageName(packageName)
        if (termuxPackage == null) {
            mainHandler.post {
                try {
                    callback(false, "Unsupported package: $packageName")
                } finally {
                    stopSelf()
                }
            }
            return
        }

        packageCommandInProgress = true
        try {
            bootstrapExecutor.execute {
                var success = false
                var message: String
                try {
                    val command = TermuxCommandPolicy.packageCommand(packageName, install)
                        ?: throw IllegalArgumentException("Unsupported package: $packageName")
                    val (exitCode, output) = executeTermuxCommand(command)
                    success = exitCode == 0
                    message = if (success) {
                        if (install) "$packageName installed successfully."
                        else "$packageName uninstalled successfully."
                    } else {
                        val details = output.trim()
                        buildString {
                            append("Package command failed with exit code $exitCode.")
                            if (details.isNotEmpty()) append('\n').append(details)
                        }
                    }
                } catch (exception: Exception) {
                    Log.e("TerminalService", "Unable to run the $packageName package command", exception)
                    message = exception.message ?: "Unable to run the $packageName package command."
                }

                mainHandler.post {
                    packageCommandInProgress = false
                    try {
                        callback(success, message)
                    } finally {
                        stopSelf()
                    }
                }
            }
        } catch (exception: RejectedExecutionException) {
            Log.e("TerminalService", "Unable to queue the $packageName package command", exception)
            mainHandler.post {
                packageCommandInProgress = false
                try {
                    callback(false, "Terminal service is shutting down. Try again.")
                } finally {
                    stopSelf()
                }
            }
        }
    }

    private fun checkPackageInstalled(
        packageName: String,
        callback: (installed: Boolean?, error: String?) -> Unit,
    ) {
        val termuxPackage = resolveTermuxPackageName(packageName)
        if (termuxPackage == null) {
            mainHandler.post {
                callback(null, "Unsupported package: $packageName")
            }
            return
        }
        startService(Intent(this, TerminalService::class.java))
        try {
            bootstrapExecutor.execute {
                var installed: Boolean? = null
                var error: String? = null
                try {
                    val (exitCode, output) =
                        executeTermuxCommand("dpkg-query -W -f='\${Status}' $termuxPackage")
                    installed = when {
                        exitCode == 0 -> output.trim() == "install ok installed"
                        output.contains("no packages found", ignoreCase = true) -> false
                        else -> null
                    }
                    if (installed == null) {
                        error = buildString {
                            append("Unable to query the $packageName package status (exit code $exitCode).")
                            output.trim().takeIf(String::isNotEmpty)?.let {
                                append('\n').append(it)
                            }
                        }
                    }
                } catch (exception: Exception) {
                    Log.e("TerminalService", "Unable to query the $packageName package status", exception)
                    error = exception.message ?: "Unable to query the $packageName package status."
                }

                mainHandler.post {
                    try {
                        callback(installed, error)
                    } finally {
                        stopSelf()
                    }
                }
            }
        } catch (exception: RejectedExecutionException) {
            Log.e("TerminalService", "Unable to queue the $packageName package status query", exception)
            mainHandler.post {
                try {
                    callback(null, "Terminal service is shutting down. Try again.")
                } finally {
                    stopSelf()
                }
            }
        }
    }

    private fun runCommand(
        command: String,
        callback: (exitCode: Int, output: String) -> Unit,
    ) {
        executeCommand(command) { result ->
            callback(result.exitCode, result.output.ifEmpty { result.error.orEmpty() })
        }
    }

    private fun executeCommand(
        command: String,
        callback: (TerminalCommandResult) -> Unit,
    ) {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) {
            mainHandler.post {
                callback(TerminalCommandResult(trimmed, -1, error = "Command cannot be empty."))
            }
            return
        }
        TermuxCommandPolicy.validationError(trimmed)?.let { validationError ->
            mainHandler.post {
                callback(TerminalCommandResult(trimmed, -1, error = validationError))
            }
            return
        }

        val workspace = File(filesDir, TermuxWorkspace.DIRECTORY_NAME)
        if (!workspace.isDirectory && !workspace.mkdirs() && !workspace.isDirectory) {
            mainHandler.post {
                callback(
                    TerminalCommandResult(
                        trimmed,
                        -1,
                        error = "Unable to create the Termux command workspace.",
                    ),
                )
            }
            return
        }
        startService(Intent(this, TerminalService::class.java))
        val nonInteractiveCommand = TermuxCommandPolicy.nonInteractiveCommand(trimmed)
        try {
            bootstrapExecutor.execute {
                val result = try {
                    val (code, out) = executeTermuxCommand(nonInteractiveCommand, workspace)
                    TerminalCommandResult(trimmed, code, out)
                } catch (exception: Exception) {
                    Log.e("TerminalService", "Unable to run the $trimmed command", exception)
                    TerminalCommandResult(
                        trimmed,
                        -1,
                        error = exception.message ?: "Unable to run the $trimmed command.",
                    )
                }

                mainHandler.post {
                    try {
                        callback(result)
                    } finally {
                        stopSelf()
                    }
                }
            }
        } catch (exception: RejectedExecutionException) {
            Log.e("TerminalService", "Unable to queue the $trimmed command", exception)
            mainHandler.post {
                try {
                    callback(
                        TerminalCommandResult(
                            trimmed,
                            -1,
                            error = "Terminal service is shutting down. Try again.",
                        ),
                    )
                } finally {
                    stopSelf()
                }
            }
        }
    }

    private fun resolveTermuxPackageName(pluginId: String): String? =
        TermuxCommandPolicy.termuxPackageName(pluginId)

    private fun executeTermuxCommand(
        command: String,
        workingDirectory: File = filesDir,
    ): Pair<Int, String> {
        val installer = TerminalBootstrapInstaller(applicationContext)
        val prefixDirectory = installer.installIfNeeded()
        val shell = File(prefixDirectory, "bin/bash")
        val processBuilder = ProcessBuilder(shell.absolutePath, "-c", command)
            .directory(workingDirectory)
            .redirectErrorStream(true)
        val processEnvironment = processBuilder.environment()
        processEnvironment.clear()
        terminalEnvironment(prefixDirectory).forEach { entry ->
            val separator = entry.indexOf('=')
            processEnvironment[entry.substring(0, separator)] = entry.substring(separator + 1)
        }
        val process = processBuilder.start()
        try {
            val output = StringBuilder()
            process.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                while (true) {
                    val line = reader.readLine() ?: break
                    output.append(line).append('\n')
                    if (output.length > MAX_PACKAGE_COMMAND_OUTPUT_CHARS) {
                        output.delete(0, output.length - MAX_PACKAGE_COMMAND_OUTPUT_CHARS)
                    }
                }
            }
            return process.waitFor() to output.toString()
        } catch (exception: Exception) {
            process.destroy()
            throw exception
        }
    }

    private fun getOrCreateSession(prefixDirectory: File): TerminalSession {
        terminalSession?.let { return it }

        val binDirectory = File(prefixDirectory, "bin")
        val shell = File(binDirectory, "bash")
        check(shell.isFile && shell.canExecute()) {
            "The extracted bootstrap does not contain an executable bash."
        }

        val environment = terminalEnvironment(prefixDirectory)

        return TerminalSession(
            shell.absolutePath,
            filesDir.absolutePath,
            emptyArray(),
            environment.toTypedArray(),
            null,
            terminalSessionClient,
        ).also {
            it.mSessionName = "OneIDE Terminal"
            terminalSession = it
        }
    }

    private fun terminalEnvironment(prefixDirectory: File): MutableList<String> {
        val binDirectory = File(prefixDirectory, "bin")
        val libraryDirectory = File(prefixDirectory, "lib")
        val tlsDirectory = File(prefixDirectory, "etc/tls")
        val certFile = File(tlsDirectory, "cert.pem")
        val openSslConfig = File(tlsDirectory, "openssl.cnf")
        val shell = File(binDirectory, "bash")
        val appDataDirectory = applicationInfo.dataDir
        val environment = mutableListOf(
            "HOME=${filesDir.absolutePath}",
            "PREFIX=${prefixDirectory.absolutePath}",
            "TERMUX_PREFIX=${prefixDirectory.absolutePath}",
            "TERMUX__PREFIX=${prefixDirectory.absolutePath}",
            "TERMUX__ROOTFS=${filesDir.absolutePath}",
            "TERMUX_APP__DATA_DIR=$appDataDirectory",
            "TERMUX_APP__LEGACY_DATA_DIR=$appDataDirectory",
            "TERMUX_EXEC__EXECVE_CALL__INTERCEPT=enable",
            "TMPDIR=${File(prefixDirectory, "tmp").absolutePath}",
            "DPKG_ADMINDIR=${File(prefixDirectory, "var/lib/dpkg").absolutePath}",
            "PATH=${binDirectory.absolutePath}:/system/bin:/system/xbin",
            "SHELL=${shell.absolutePath}",
            "LD_LIBRARY_PATH=${libraryDirectory.absolutePath}",
            "APT_CONFIG=${File(prefixDirectory, "etc/apt/oneide.conf").absolutePath}",
            "CURL_CA_BUNDLE=${certFile.absolutePath}",
            "SSL_CERT_FILE=${certFile.absolutePath}",
            "OPENSSL_CONF=${openSslConfig.absolutePath}",
            "TERMINFO=${File(prefixDirectory, "share/terminfo").absolutePath}",
            "TERMINFO_DIRS=${File(prefixDirectory, "share/terminfo").absolutePath}",
            "TERM=xterm-256color",
            """PS1=\[\e[32m\]\w\[\e[0m\] \[\e[1m\]\$\[\e[0m\] """,
        )

        val termuxExec = File(libraryDirectory, "libtermux-exec.so")
        if (termuxExec.isFile) {
            environment += "LD_PRELOAD=${termuxExec.absolutePath}"
        }
        return environment
    }

    private fun stopSession() {
        val session = terminalSession
        terminalSession = null
        if (session?.getEmulator() != null && session.isRunning) {
            session.finishIfRunning()
        }
    }
}