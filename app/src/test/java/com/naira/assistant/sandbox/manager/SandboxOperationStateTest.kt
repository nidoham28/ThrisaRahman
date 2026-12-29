package com.naira.assistant.sandbox.manager

import com.naira.assistant.sandbox.RootfsInstallPhase
import com.naira.assistant.sandbox.download.DownloadProgress
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pins operation bookkeeping: cancel, package label, progress state and the bounded output log. */
class SandboxOperationStateTest {

    @Test
    fun `cancelling a running operation stops it and marks the operation idle`() = runBlocking {
        val state = SandboxOperationState(reportFailure = {})
        state.launch(installing = true) {
            state.setPhase(RootfsInstallPhase.DOWNLOADING)
            state.setDownloadProgress(DownloadProgress(0.5f, 50L, 100L))
            awaitCancellation()
        }
        withTimeout(5_000) {
            while (!state.isInstallingRootfs.value) delay(5)
        }

        state.cancel()

        withTimeout(5_000) {
            while (state.isBusy.value) delay(5)
        }
        assertFalse(state.isInstallingRootfs.value)
        assertNull(state.rootfsPhase.value)
        assertNull(state.downloadProgress.value)
        assertTrue(state.terminalOutput.value.contains("Cancelled."))
    }

    @Test
    fun `a package operation label clears when the operation finishes`() = runBlocking {
        val state = SandboxOperationState(reportFailure = {})
        state.launch {
            state.setPackageOperation("Installing python3")
            delay(30)
        }
        withTimeout(5_000) {
            while (state.packageOperation.value == null) delay(5)
        }
        assertEquals("Installing python3", state.packageOperation.value)

        withTimeout(5_000) {
            while (state.isBusy.value) delay(5)
        }
        assertNull(state.packageOperation.value)
    }

    @Test
    fun `a second launch is refused while an operation is running`() = runBlocking {
        val state = SandboxOperationState(reportFailure = {})
        val runs = java.util.concurrent.atomic.AtomicInteger()
        state.launch {
            runs.incrementAndGet()
            awaitCancellation()
        }
        withTimeout(5_000) {
            while (!state.isBusy.value || runs.get() == 0) delay(5)
        }

        state.launch { runs.incrementAndGet() }

        assertEquals(1, runs.get())
        state.cancel()
        withTimeout(5_000) {
            while (state.isBusy.value) delay(5)
        }
    }

    @Test
    fun `the retained output log is bounded and keeps the newest text`() {
        val state = SandboxOperationState(reportFailure = {})
        repeat(400) { state.appendOutput("line $it " + "x".repeat(1000) + "\n") }

        val output = state.terminalOutput.value
        assertTrue(output.length < 210_000)
        assertTrue(output.startsWith("... (earlier output truncated) ..."))
        assertTrue(output.trimEnd().endsWith("line 399 " + "x".repeat(1000)))
    }
}
