package com.naira.assistant.sandbox.jobs

import com.naira.assistant.sandbox.SandboxManager
import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The store's side of the rootfs mutation lock.
 *
 * It used to hold the lock for a job's whole run, so one background job blocked every file edit
 * and package command for as long as it lived. The lock now covers starting the process only.
 */
class SandboxJobStoreTest {

    private lateinit var directory: File

    @Before
    fun createDirectory() {
        directory = Files.createTempDirectory("sandbox-jobs").toFile()
    }

    @After
    fun deleteDirectory() {
        directory.deleteRecursively()
    }

    @Test
    fun `a running job leaves the rootfs mutation lock free`() = runBlocking {
        val mutationMutex = Mutex()
        val running = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        val store = store(mutationMutex) { onOutput ->
            running.complete(Unit)
            onOutput("partial output")
            finish.await()
            SandboxManager.SandboxResult(stdout = "", stderr = "", exitCode = 0)
        }

        val jobId = json(store.start("echo hi", "/home/naira", 60_000, "")).string("job_id")
        running.await()

        assertFalse("The lock covers starting the process, not its whole run.", mutationMutex.isLocked)
        // So a file edit or package command goes through while the job keeps running.
        withTimeout(1_000) { mutationMutex.withLock { } }

        finish.complete(Unit)
        val done = awaitState(store, jobId, "succeeded")
        assertTrue(done.string("output").contains("partial output"))
    }

    @Test
    fun `stopping a running job reports it stopped and frees the lock`() = runBlocking {
        val mutationMutex = Mutex()
        val running = CompletableDeferred<Unit>()
        val store = store(mutationMutex) {
            running.complete(Unit)
            awaitCancellation()
        }

        val jobId = json(store.start("sleep 60", "/home/naira", 60_000, "")).string("job_id")
        running.await()
        assertEquals("running", json(store.get(jobId)).string("state"))

        assertEquals("stopped", json(store.stop(jobId)).string("state"))
        assertFalse(mutationMutex.isLocked)
    }

    @Test
    fun `a finished job keeps its output on disk for later reads`() = runBlocking {
        val store = store(Mutex()) { onOutput ->
            onOutput("kept\n")
            SandboxManager.SandboxResult(stdout = "", stderr = "", exitCode = 0)
        }

        val jobId = json(store.start("echo kept", "/home/naira", 60_000, "")).string("job_id")
        awaitState(store, jobId, "succeeded")

        val jobs = json(store.list(offset = 0, limit = 10)).getValue("jobs").jsonArray
        assertEquals(1, jobs.size)
        assertTrue(json(store.get(jobId)).string("output").contains("kept"))
    }

    @Test
    fun `stopping every job ends all of them and admission reopens afterwards`() = runBlocking {
        // Jobs start concurrently, so each one gets its own signal instead of sharing a counter.
        val started = AtomicInteger()
        val running = arrayOf(CompletableDeferred<Unit>(), CompletableDeferred<Unit>())
        val store = store(Mutex()) {
            // The first two jobs run until stopped; any later one finishes at once.
            started.incrementAndGet().takeIf { it <= 2 }?.let { index ->
                running[index - 1].complete(Unit)
                awaitCancellation()
            }
            SandboxManager.SandboxResult(stdout = "", stderr = "", exitCode = 0)
        }
        val first = json(store.start("sleep 60", "/home/naira", 60_000, "")).string("job_id")
        val second = json(store.start("sleep 61", "/home/naira", 60_000, "")).string("job_id")
        running.forEach { it.await() }

        val stopped = store.stopAll()

        // Confining the terminal again must not leave a job that still holds its shared-storage mount.
        assertEquals(2, stopped)
        assertEquals("stopped", json(store.get(first)).string("state"))
        assertEquals("stopped", json(store.get(second)).string("state"))
        val later = json(store.start("echo again", "/home/naira", 60_000, "")).string("job_id")
        awaitState(store, later, "succeeded")
        assertEquals(0, store.stopAll())
    }

    @Test
    fun `a timed out job is recorded as timed_out instead of a generic failure`() = runBlocking {
        val store = store(Mutex()) {
            SandboxManager.SandboxResult(stdout = "", stderr = "Timed out", exitCode = -1)
        }

        val jobId = json(store.start("sleep 60", "/home/naira", 60_000, "")).string("job_id")
        val done = awaitState(store, jobId, "timed_out")

        assertEquals("-1", done.string("exit_code"))
        assertEquals("Timed out", done.string("error_message"))
    }

    @Test
    fun `a damaged job metadata file is quarantined and other jobs still load`() = runBlocking {
        val good = store(Mutex()) {
            SandboxManager.SandboxResult(stdout = "", stderr = "", exitCode = 0)
        }
        val goodId = json(good.start("echo ok", "/home/naira", 60_000, "")).string("job_id")
        awaitState(good, goodId, "succeeded")
        File(directory, "not-a-job.json").writeText("{broken")

        // A fresh store over the same directory sees the good job and ignores the damaged file.
        val reloaded = SandboxJobStore(
            directory = directory,
            mutationMutex = Mutex(),
            processBuilder = { _, _ -> ProcessBuilder("unused") },
            runProcess = { _, _, _, _, _ -> SandboxManager.SandboxResult("", "", 0) },
        )
        val jobs = json(reloaded.list(offset = 0, limit = 10)).getValue("jobs").jsonArray

        assertEquals(1, jobs.size)
        assertEquals(goodId, jobs.single().jsonObject.string("job_id"))
        assertTrue(File(directory, "not-a-job.json.corrupt").isFile)
        assertFalse(File(directory, "not-a-job.json").exists())
    }

    // ── helpers ───────────────────────────────────────────────

    /** A store whose process runs under the test's control instead of starting a real one. */
    private fun store(
        mutationMutex: Mutex,
        run: suspend (onOutput: (String) -> Unit) -> SandboxManager.SandboxResult,
    ): SandboxJobStore = SandboxJobStore(
        directory = directory,
        mutationMutex = mutationMutex,
        processBuilder = { _, _ -> ProcessBuilder("unused") },
        runProcess = { _, _, _, _, onOutput -> run(onOutput ?: {}) },
    )

    private suspend fun awaitState(store: SandboxJobStore, jobId: String, state: String): JsonObject =
        withTimeout(5_000) {
            var payload = json(store.get(jobId))
            while (payload.string("state") != state) {
                delay(20)
                payload = json(store.get(jobId))
            }
            payload
        }

    private fun json(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    private fun JsonObject.string(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull ?: error("'$key' is missing from $this")
}
