package com.naira.assistant.sandbox.manager

import com.naira.assistant.sandbox.SandboxManager
import com.naira.assistant.sandbox.download.DownloadProgress
import com.naira.assistant.sandbox.packages.ProotAlpinePackages
import com.naira.assistant.sandbox.packages.ProotAptPackages

/** The package manager of the selected distribution: apk for Alpine, apt-get for Debian and Ubuntu. */
internal open class SandboxPackages(
    private val usesApt: Boolean,
    alpine: () -> ProotAlpinePackages,
    apt: () -> ProotAptPackages,
) {
    private val alpine by lazy(alpine)
    private val apt by lazy(apt)

    /** The last failure of the backend, whether or not the caller saw it as a failed transaction. */
    open val lastError: String?
        get() = if (usesApt) apt.lastError else alpine.lastError

    open fun list(): List<SandboxManager.PackageInfo> =
        if (usesApt) apt.list() else alpine.list()

    open suspend fun install(
        name: String,
        onProgress: (String) -> Unit,
        onDownloadProgress: (DownloadProgress?) -> Unit = {},
    ): Boolean =
        if (usesApt) apt.install(name, onProgress, onDownloadProgress)
        else alpine.install(name, onProgress, onDownloadProgress)

    open suspend fun remove(name: String, onProgress: (String) -> Unit): Boolean =
        if (usesApt) apt.remove(name, onProgress) else alpine.remove(name, onProgress)

    open suspend fun upgrade(
        onProgress: (String) -> Unit,
        onDownloadProgress: (DownloadProgress?) -> Unit = {},
    ): Int =
        if (usesApt) apt.upgrade(onProgress, onDownloadProgress)
        else alpine.upgrade(onProgress, onDownloadProgress)
}
