package com.naira.assistant.terminal.sandbox.process

import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * The scope of the rootfs mutation lock around a process.
 *
 * Process creation must sit inside the caller's mutation boundary, but a job can run for hours:
 * holding the lock for the whole run left every file edit and package command waiting behind it.
 */
class SandboxProcessRunnerTest {

    private val javaBin: String = File(
        System.getProperty("java.home"),
        "bin${File.separator}java${if (System.getProperty("os.name").lowercase().contains("win")) ".exe" else ""}",
    ).path

    private val testClassesDir: String =
        File(BlockingProcessMain::class.java.protectionDomain.codeSource.location.toURI()).path

    private fun blockingProcessBuilder() = ProcessBuilder(
        javaBin,
        "-cp",
        testClassesDir,
        BlockingProcessMain::class.java.name,
        TimeUnit.MINUTES.toMillis(5).toString(),
    )

    @Test
    fun `the start lock is released while the process is still running`() = runBlocking {
        val startLock = Mutex()
        val started = CompletableDeferred<Unit>()
        val childUp = CompletableDeferred<Unit>()

        val execution = async {
            SandboxProcessRunner.execute(
                builder = { blockingProcessBuilder() },
                timeoutMs = 120_000,
                startLock = startLock,
                onStarted = { started.complete(Unit) },
                onOutput = { text -> if (text.contains("started")) childUp.complete(Unit) },
            )
        }

        started.await()
        assertFalse("The lock is held only while the process starts.", startLock.isLocked)
        // The child JVM has really booted and is waiting, not failed to launch or already gone.
        withTimeout(60_000) { childUp.await() }
        assertFalse("The child is still running at this point.", execution.isCompleted)
        assertFalse("The lock stays free for the child's whole run.", startLock.isLocked)
        // Another sandbox operation, such as a file edit, takes the lock without waiting.
        withTimeout(1_000) { startLock.withLock { } }

        execution.cancelAndJoin()
    }

    @Test
    fun `starting waits for a caller that holds the start lock`() = runBlocking {
        val startLock = Mutex()
        val builderRan = CompletableDeferred<Unit>()
        startLock.lock()

        val execution = async {
            SandboxProcessRunner.execute(
                builder = {
                    builderRan.complete(Unit)
                    blockingProcessBuilder()
                },
                timeoutMs = 120_000,
                startLock = startLock,
            )
        }

        try {
            // Give the runner time to reach the lock; nothing may be built or started behind it.
            delay(300)
            assertFalse(builderRan.isCompleted)
        } finally {
            execution.cancelAndJoin()
            startLock.unlock()
        }

        assertFalse("A cancelled waiter never starts a process.", builderRan.isCompleted)
    }
}
