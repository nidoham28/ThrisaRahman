package com.naira.assistant.terminal.tool

import com.naira.assistant.terminal.sandbox.SandboxManager
import com.naira.assistant.terminal.sandbox.SandboxSharedStorageAccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** A warning attached to shell results whose command names device storage. */
internal object TerminalStorageNote {

    /** Command text that names the device's storage rather than a sandbox path. */
    private val STORAGE_PATHS = listOf("/mnt/shared", "/sdcard", "/storage/emulated")

    /**
     * A shell cannot tell why /mnt/shared is empty: the mount is decided before PRoot starts.
     * Without this note the model reports an empty folder while the user's files are unreachable,
     * and it wastes a call on /sdcard, which is /mnt/shared inside the sandbox.
     */
    fun note(manager: SandboxManager, command: String): String? {
        if (STORAGE_PATHS.none { it in command }) return null
        val mount = manager.sharedStoragePath()
            ?: return "Shared storage is not reachable, so /mnt/shared is empty. " +
                SandboxSharedStorageAccess.SHARED_STORAGE_REMEDY
        return if ("/mnt/shared" in command) null
        else "Android shared storage (/sdcard) is $mount inside the sandbox."
    }

    fun attach(envelope: String, note: String?): String {
        if (note == null) return envelope
        val result = runCatching { Json.parseToJsonElement(envelope).jsonObject }.getOrNull() ?: return envelope
        return JsonObject(result + ("warning" to JsonPrimitive(note))).toString()
    }
}
