package com.naira.assistant.presentation.terminal.tool

import com.naira.assistant.sandbox.RootfsInstallPhase
import com.naira.assistant.sandbox.SandboxDistribution
import com.naira.assistant.sandbox.SandboxManager
import com.naira.assistant.sandbox.SandboxSharedStorageAccess
import com.naira.assistant.sandbox.download.DownloadProgress
import com.naira.assistant.presentation.terminal.tool.result.ShellFileEdit
import com.naira.assistant.presentation.terminal.tool.result.ShellFileEditResult
import com.naira.assistant.presentation.terminal.tool.result.ShellFileReadResult
import com.naira.assistant.presentation.terminal.tool.result.ShellGrepOptions
import com.naira.assistant.presentation.terminal.tool.result.ShellGrepResult
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The terminal tool as the model meets it: a command runs without a mandatory wait budget, the
 * result is plain text, and a sandbox that is not ready explains the setup instead of failing
 * with a bare status.
 */
class TerminalToolExecutorTest {

    @Test
    fun `a shell command runs without a timeout argument and reaches the model as plain text`() = runTest {
        val manager = FakeSandboxManager().apply { installed = true }

        val outcome = TerminalToolExecutor.executeWith(call("shell_exec", "command" to "echo hi")) { manager }

        assertEquals(listOf("echo hi" to ""), manager.started)
        val envelope = json(outcome.envelope)
        assertEquals("shell_exec", envelope.string("type"))
        assertFalse(envelope.containsKey("error"))
        // The model reads `key: value` lines and then the raw output, not a JSON blob.
        assertTrue(outcome.modelText.contains("hi"))
        assertFalse(outcome.modelText.trimStart().startsWith("{"))
    }

    @Test
    fun `a missing Linux environment tells the model the setup steps`() = runTest {
        val manager = FakeSandboxManager()

        val outcome = TerminalToolExecutor.executeWith(call("shell_exec", "command" to "ls")) { manager }

        assertTrue("Nothing may start before the environment is installed.", manager.started.isEmpty())
        val envelope = json(outcome.envelope)
        assertEquals("error", envelope.string("error"))
        assertTrue(envelope.string("message").contains(TERMINAL_SETUP_PATH))
        // A failure stays as its JSON envelope so the chat UI can flag it as failed.
        assertEquals(outcome.envelope, outcome.modelText)
    }

    @Test
    fun `shell_list reports what to do before the environment exists`() = runTest {
        val manager = FakeSandboxManager()

        val before = json(TerminalToolExecutor.executeWith(call("shell_list")) { manager }.envelope)
        val device = before.getValue("devices").jsonArray.single().jsonObject
        assertEquals("false", device.string("installed"))
        assertTrue(before.string("setup").contains(TERMINAL_SETUP_PATH))

        manager.installed = true
        val ready = json(TerminalToolExecutor.executeWith(call("shell_list")) { manager }.envelope)
        assertEquals("true", ready.getValue("devices").jsonArray.single().jsonObject.string("installed"))
        assertFalse(ready.containsKey("setup"))
    }

    @Test
    fun `a device that cannot run PRoot is named as the reason`() = runTest {
        val outcome = TerminalToolExecutor.executeWith(call("shell_exec", "command" to "ls")) { null }

        val message = json(outcome.envelope).string("message")
        assertTrue(message.contains("arm64-v8a"))
    }

    @Test
    fun `shell_list says whether the device's shared storage is reachable`() = runTest {
        val manager = FakeSandboxManager().apply { installed = true }

        val confined = json(TerminalToolExecutor.executeWith(call("shell_list")) { manager }.envelope)
        assertEquals("sandbox", confined.string("access"))
        assertFalse(confined.containsKey("shared_storage"))
        assertEquals("Only the sandbox is reachable. ${SandboxSharedStorageAccess.SHARED_STORAGE_REMEDY}", confined.string("note"))

        manager.sharedStorage = "/mnt/shared"
        val open = json(TerminalToolExecutor.executeWith(call("shell_list")) { manager }.envelope)
        assertEquals("full", open.string("access"))
        assertEquals("/mnt/shared", open.string("shared_storage"))
        assertFalse(open.containsKey("note"))
    }

    @Test
    fun `a command naming unreachable shared storage is warned instead of seeing an empty folder`() = runTest {
        val manager = FakeSandboxManager().apply { installed = true }

        val outcome = TerminalToolExecutor.executeWith(
            call("shell_exec", "command" to "ls /mnt/shared/Download"),
        ) { manager }

        assertEquals(
            "Shared storage is not reachable, so /mnt/shared is empty. ${SandboxSharedStorageAccess.SHARED_STORAGE_REMEDY}",
            json(outcome.envelope).string("warning"),
        )
        // The model reads the note as plain text, ahead of the output it qualifies.
        assertTrue(outcome.modelText.contains("Shared storage is not reachable"))

        val unrelated = json(TerminalToolExecutor.executeWith(call("shell_exec", "command" to "ls")) { manager }.envelope)
        assertFalse(unrelated.containsKey("warning"))
    }

    @Test
    fun `mounted shared storage points an sdcard path at its sandbox mount`() = runTest {
        val manager = FakeSandboxManager().apply {
            installed = true
            sharedStorage = "/mnt/shared"
        }

        val indirect = json(TerminalToolExecutor.executeWith(
            call("shell_exec", "command" to "ls /sdcard/Download"),
        ) { manager }.envelope)
        assertEquals("Android shared storage (/sdcard) is /mnt/shared inside the sandbox.", indirect.string("warning"))

        val direct = json(TerminalToolExecutor.executeWith(
            call("shell_exec", "command" to "ls /mnt/shared"),
        ) { manager }.envelope)
        assertFalse(direct.containsKey("warning"))
    }

    @Test
    fun `an expired wait hands back the running job once instead of killing or replaying it`() = runBlocking {
        val manager = FakeSandboxManager().apply {
            installed = true
            jobState = "running"
        }

        // The wait budget is clamped to one second, which is spent in real time by the poll loop.
        val outcome = TerminalToolExecutor.executeWith(
            call("shell_exec", "command" to "sleep 60", "timeout_ms" to 1),
        ) { manager }

        val envelope = json(outcome.envelope)
        assertEquals("running", envelope.string("state"))
        assertFalse(envelope.string("job_id").isBlank())
        assertTrue(envelope.string("note").contains("not killed or restarted"))
        assertEquals("The command is started exactly once.", 1, manager.started.size)
    }

    @Test
    fun `invalid arguments return an error envelope instead of throwing`() = runTest {
        val outcome = TerminalToolExecutor.executeWith(call("shell_exec")) { FakeSandboxManager() }

        val envelope = json(outcome.envelope)
        assertEquals("error", envelope.string("error"))
        assertEquals("command is required", envelope.string("message"))
    }

    @Test
    fun `an exhausted call budget returns an error instead of cancelling the agent`() = runTest {
        val result = TerminalToolExecutor.terminalCallTimeout(1_000, "shell_exec") {
            delay(60_000)
            "never reached"
        }

        val envelope = json(result)
        assertEquals("error", envelope.string("error"))
        assertTrue(envelope.string("message").contains("Timed out after 1 seconds"))
    }

    @Test
    fun `cancelling the caller still cancels a running terminal action`() = runTest {
        val job = launch {
            TerminalToolExecutor.terminalCallTimeout(60_000, "shell_exec") { awaitCancellation() }
        }
        runCurrent()

        job.cancelAndJoin()

        assertTrue(job.isCancelled)
    }

    @Test
    fun `a timeout raised while the caller is being cancelled stays a cancellation`() = runTest {
        val job = launch {
            TerminalToolExecutor.terminalCallTimeout(60_000, "shell_exec") {
                try {
                    awaitCancellation()
                } catch (cancelled: CancellationException) {
                    // A nested budget that expires during teardown surfaces as a timeout exception.
                    withTimeout(0) { awaitCancellation() }
                }
            }
        }
        runCurrent()

        job.cancelAndJoin()

        assertTrue(job.isCancelled)
    }

    @Test
    fun `a background shell command without a timeout gets the full background runtime cap`() = runTest {
        val manager = FakeSandboxManager().apply { installed = true }

        TerminalToolExecutor.executeWith(
            call("shell_exec", "command" to "long-task", "background" to true),
        ) { manager }

        assertEquals(
            "A background job must not silently inherit the 30s foreground wait as its runtime cap.",
            TerminalCallBudget.BACKGROUND_JOB_MAX_MS,
            manager.startedTimeouts.single(),
        )

        TerminalToolExecutor.executeWith(
            call("shell_exec", "command" to "quick-task", "background" to true, "timeout_ms" to 60_000),
        ) { manager }
        assertEquals(60_000, manager.startedTimeouts.last())
    }

    @Test
    fun `a foreground command's wait budget is separate from the job runtime cap`() = runTest {
        val manager = FakeSandboxManager().apply { installed = true }

        TerminalToolExecutor.executeWith(call("shell_exec", "command" to "echo hi")) { manager }

        // A foreground run is a bounded wait on a durable job, so the job keeps the 2h runtime cap.
        assertEquals(TerminalCallBudget.BACKGROUND_JOB_MAX_MS, manager.startedTimeouts.single())
    }

    @Test
    fun `an expired wait keeps the partial output snapshot from the running job`() = runBlocking {
        val manager = FakeSandboxManager().apply {
            installed = true
            jobState = "running"
        }

        val outcome = TerminalToolExecutor.executeWith(
            call("shell_exec", "command" to "sleep 60", "timeout_ms" to 1),
        ) { manager }

        val envelope = json(outcome.envelope)
        assertEquals("running", envelope.string("state"))
        assertEquals("hi\n", envelope.string("output"))
    }

    @Test
    fun `oversized model-facing output is bounded and says where the full result lives`() = runTest {
        val manager = FakeSandboxManager().apply {
            installed = true
            jobOutput = "x".repeat(150_000)
        }

        val outcome = TerminalToolExecutor.executeWith(call("shell_exec", "command" to "big")) { manager }

        val envelope = json(outcome.envelope)
        val result = envelope.getValue("result").jsonObject
        assertEquals(150_000, result.string("output").length)
        assertTrue(outcome.modelText.length <= 49_000)
        assertTrue(outcome.modelText.contains("truncated"))
        assertTrue(outcome.modelText.contains("file_read"))
    }

    // ── helpers ───────────────────────────────────────────────

    private fun call(action: String, vararg args: Pair<String, Any?>): JsonObject =
        buildJsonObject {
            put("action", action)
            args.forEach { (key, value) ->
                when (value) {
                    is String -> put(key, value)
                    is Int -> put(key, value)
                    is Boolean -> put(key, value)
                    else -> error("Unsupported test argument $key=$value")
                }
            }
        }

    /** Enough of the sandbox contract for the executor's routing; every action is recorded. */
    private class FakeSandboxManager : SandboxManager {
        var installed = false
        var jobState = "succeeded"
        var jobOutput = "hi\n"
        var sharedStorage: String? = null

        val started = mutableListOf<Pair<String, String>>()
        val startedTimeouts = mutableListOf<Int>()
        private val jobs = mutableMapOf<String, String>()

        override var lastError: String? = null
        override var pendingPkgName: String = ""

        override val distribution = MutableStateFlow(SandboxDistribution.DEBIAN)
        override val terminalOutput = MutableStateFlow("")
        override val packageList = MutableStateFlow<List<SandboxManager.PackageInfo>>(emptyList())
        override val snackbarMessage: Flow<String> = emptyFlow()
        override val isBusy = MutableStateFlow(false)
        override val isInstallingRootfs = MutableStateFlow(false)
        override val downloadProgress = MutableStateFlow<DownloadProgress?>(null)
        override val rootfsPhase = MutableStateFlow<RootfsInstallPhase?>(null)
        override val packageOperation = MutableStateFlow<String?>(null)

        override suspend fun isAvailable(): Boolean {
            if (!installed) lastError = "Sandbox rootfs not installed"
            return installed
        }

        override fun isAvailableSync(): Boolean = installed

        override fun sharedStoragePath(): String? = sharedStorage

        override suspend fun startJob(
            command: String,
            workdir: String,
            timeoutMs: Int,
            description: String,
        ): String {
            started += command to workdir
            startedTimeouts += timeoutMs
            val id = UUID.randomUUID().toString()
            val payload = buildJsonObject {
                put("job_id", id)
                put("server", "Local Sandbox")
                put("command", command)
                put("description", description)
                put("output", jobOutput)
                put("state", jobState)
                put("exit_code", if (jobState == "succeeded") 0 else null)
                put("timeout_ms", timeoutMs)
                put("durable", true)
            }.toString()
            jobs[id] = payload
            return payload
        }

        override suspend fun getJob(jobId: String): String = jobs.getValue(jobId)

        override suspend fun listJobs(offset: Int, limit: Int): String =
            """{"server":"Local Sandbox","jobs":[],"has_more":false,"next_offset":0,"total":0}"""

        override suspend fun stopJob(jobId: String): String {
            val stopped = json(jobs.getValue(jobId)).toMutableMap()
                .apply { put("state", JsonPrimitive("stopped")) }
            return JsonObject(stopped).toString().also { jobs[jobId] = it }
        }

        override suspend fun fileRead(path: String, offset: Long, limit: Long): ShellFileReadResult =
            throw UnsupportedOperationException("not used by these tests")

        override suspend fun fileWrite(path: String, content: String, expectedSha256: String): String? =
            throw UnsupportedOperationException("not used by these tests")

        override suspend fun fileGlob(pattern: String, basePath: String, depth: Int?): Pair<List<String>, Boolean> =
            throw UnsupportedOperationException("not used by these tests")

        override suspend fun fileGrep(
            pattern: String,
            basePath: String,
            fileGlob: String,
            options: ShellGrepOptions,
        ): Result<ShellGrepResult> = throw UnsupportedOperationException("not used by these tests")

        override suspend fun fileEdit(
            path: String,
            edits: List<ShellFileEdit>,
            expectedSha256: String,
        ): ShellFileEditResult = throw UnsupportedOperationException("not used by these tests")

        override suspend fun selectDistribution(distribution: SandboxDistribution): Boolean = true
        override suspend fun refreshPackageList() = Unit
        override fun installRootfs() = Unit
        override fun installPackage(name: String) = Unit
        override fun removePackage(name: String) = Unit
        override fun upgradePackages() = Unit
        override suspend fun install(): Boolean = true
        override suspend fun packageInstall(packageName: String, onProgress: (String) -> Unit): Boolean = false
        override suspend fun packageUpgrade(onProgress: (String) -> Unit): Int = 0
        override suspend fun installedPackages(): List<SandboxManager.PackageInfo> = emptyList()
        override suspend fun packageDelete(packageName: String): Boolean = false
        override suspend fun getDiskUsageMB(): Long = 0L
        override suspend fun reset(): Boolean = true
        override fun getSandboxHomeDir(): File? = null

        override suspend fun executeCommand(
            command: String,
            workdir: String,
            timeoutMs: Int,
        ): SandboxManager.SandboxResult = throw UnsupportedOperationException("not used by these tests")
    }
}

private fun json(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

private fun JsonObject.string(key: String): String =
    (this[key] as? JsonPrimitive)?.contentOrNull ?: error("'$key' is missing from $this")
