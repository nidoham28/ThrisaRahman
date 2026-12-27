package com.naira.assistant.terminal.sandbox.manager

import android.content.Context
import com.naira.assistant.terminal.sandbox.SandboxDistribution
import java.io.File

/** Where the sandbox lives on the host: one rootfs per distribution, a shared home and the saved selection. */
internal class SandboxLayout(context: Context) {
    private val filesDir = context.filesDir

    val homeMountDir = File(filesDir, "sandbox-home")
    val homeMountPath = "/home/naira"
    val sharedStorageMountPath = "/mnt/shared"
    val selectionFile = File(filesDir, "sandbox-distribution")
    val selectionTemporary = File(filesDir, "sandbox-distribution.tmp")
    val jobsDir = File(filesDir, "sandbox-jobs")

    fun rootfs(distribution: SandboxDistribution): File = File(filesDir, "${distribution.id}-rootfs")

    /** The directory an installation is built in before it is moved to [rootfs] in one step. */
    fun staging(distribution: SandboxDistribution): File = File(filesDir, "${distribution.id}-rootfs.installing")
}
