package com.naira.assistant.terminal.settings

import android.content.Context
import android.widget.Toast
import com.naira.assistant.terminal.sandbox.SandboxRuntime
import com.naira.assistant.terminal.sandbox.SandboxSharedStorageAccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

/**
 * Applies the Settings → Terminal switches, including the storage-permission round trip that
 * turning Sandbox off requires before shared storage can be mounted.
 */
internal class TerminalSettingsController(
    private val context: Context,
    private val state: TerminalSettingsState,
    private val scope: CoroutineScope,
) {
    /** Launches the system permission dialog for the storage permissions Android still needs. */
    var requestPermissions: (List<String>) -> Unit = {}
    private var awaitingFullAccess = false

    /** Applies the Local Terminal switch. */
    fun setEnabled(enabled: Boolean) = state.saveTerminalEnabled(enabled)

    /**
     * Applies the Sandbox switch. Turning it on stops every running terminal job; turning it off
     * asks for the storage permission first when it is missing.
     */
    fun setSandboxIsolated(isolated: Boolean) {
        if (isolated) {
            state.saveSandboxIsolated(true)
            // A job started with full access keeps its shared-storage mount until it ends, so
            // isolation cannot wait for it. Undispatched: leaving this screen must not cancel it.
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    SandboxRuntime.manager(context.applicationContext).stopAllJobs()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Toast.makeText(
                        context,
                        "A running terminal command could not be stopped; it keeps its current " +
                            "access until it finishes.",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }
        } else {
            val missing = SandboxSharedStorageAccess.missingPermissions(context)
            when {
                SandboxSharedStorageAccess.isGranted(context) -> state.saveSandboxIsolated(false)
                // Only a scoped storage view reaches this: the permissions are granted, but
                // Android would mount just Naira's own files instead of the device's.
                missing.isEmpty() -> Toast.makeText(
                    context,
                    "Android gives Naira no shared-storage access on this device, so the terminal " +
                        "stays in its sandbox.",
                    Toast.LENGTH_LONG,
                ).show()
                else -> {
                    awaitingFullAccess = true
                    requestPermissions(missing)
                }
            }
        }
    }

    /**
     * Handles the multi-permission result. Returns true when it belonged to the terminal's
     * full-access request, so the caller stops handling the other permission flows.
     */
    fun onPermissionResult(): Boolean {
        if (!awaitingFullAccess) return false
        awaitingFullAccess = false
        if (SandboxSharedStorageAccess.isGranted(context)) {
            state.saveSandboxIsolated(false)
            Toast.makeText(
                context,
                "Full access enabled: the terminal can now read and write your shared storage.",
                Toast.LENGTH_LONG,
            ).show()
        } else {
            Toast.makeText(
                context,
                "Storage permission is needed for full access, so the terminal stays in its " +
                    "sandbox. If Android no longer asks, allow Files and media in Naira's app settings.",
                Toast.LENGTH_LONG,
            ).show()
        }
        return true
    }
}
