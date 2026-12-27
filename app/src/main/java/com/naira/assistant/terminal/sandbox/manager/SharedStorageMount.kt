package com.naira.assistant.terminal.sandbox.manager

import android.content.Context
import android.os.Environment
import com.naira.assistant.terminal.sandbox.SandboxSharedStorageAccess
import com.naira.assistant.terminal.settings.SandboxSettingsStorage
import java.io.File

/**
 * The only way out of the sandbox, consulted by both the PRoot bind mount and the file tools.
 * Both conditions are the user's: turning Sandbox off asks for full access, and Android must
 * also have granted the storage permission. With either missing the terminal stays confined.
 */
internal class SharedStorageMount(
    private val context: Context,
    private val settings: SandboxSettingsStorage,
    private val mountPath: String,
) {
    fun hostDir(): File? {
        if (settings.isSandboxIsolated()) return null
        if (!SandboxSharedStorageAccess.isGranted(context)) return null
        return Environment.getExternalStorageDirectory()?.canonicalFile?.takeIf { it.isDirectory && it.canRead() }
    }

    /** The guest path of the shared storage while it is mounted, else null. */
    fun pathOrNull(): String? = mountPath.takeIf { hostDir() != null }
}
