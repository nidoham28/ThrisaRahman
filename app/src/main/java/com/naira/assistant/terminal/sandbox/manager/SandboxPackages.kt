package com.naira.assistant.terminal.sandbox.manager

import com.naira.assistant.terminal.sandbox.SandboxManager
import com.naira.assistant.terminal.sandbox.packages.ProotAlpinePackages
import com.naira.assistant.terminal.sandbox.packages.ProotAptPackages

/** The package manager of the selected distribution: apk for Alpine, apt-get for Debian and Ubuntu. */
internal class SandboxPackages(
    private val usesApt: Boolean,
    alpine: () -> ProotAlpinePackages,
    apt: () -> ProotAptPackages,
) {
    private val alpine by lazy(alpine)
    private val apt by lazy(apt)

    /** The last failure of the backend, whether or not the caller saw it as a failed transaction. */
    val lastError: String?
        get() = if (usesApt) apt.lastError else alpine.lastError

    fun list(): List<SandboxManager.PackageInfo> =
        if (usesApt) apt.list() else alpine.list()

    suspend fun install(name: String, onProgress: (String) -> Unit): Boolean =
        if (usesApt) apt.install(name, onProgress) else alpine.install(name, onProgress)

    suspend fun remove(name: String, onProgress: (String) -> Unit): Boolean =
        if (usesApt) apt.remove(name, onProgress) else alpine.remove(name, onProgress)

    suspend fun upgrade(onProgress: (String) -> Unit): Int =
        if (usesApt) apt.upgrade(onProgress) else alpine.upgrade(onProgress)
}
