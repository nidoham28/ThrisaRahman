package com.naira.assistant.terminal.sandbox

import android.content.Context
import com.naira.assistant.terminal.sandbox.manager.ProotSandboxManagerFactory
import com.naira.assistant.terminal.settings.SandboxSettingsStorage

/**
 * Process-shared entry point to the PRoot sandbox.
 *
 * The manager owns one rootfs mutation lock, so every consumer (tool calls, settings UI, and
 * the DocumentsProvider) must borrow the same instance instead of constructing its own.
 */
object SandboxRuntime {
    @Volatile
    private var sharedFactory: SandboxManagerFactory? = null

    fun factory(context: Context): SandboxManagerFactory {
        sharedFactory?.let { return it }
        val appContext = context.applicationContext
        return synchronized(this) {
            sharedFactory ?: ProotSandboxManagerFactory(appContext) {
                SandboxSettingsStorage(appContext)
            }.also { sharedFactory = it }
        }
    }

    fun manager(context: Context): SandboxManager = factory(context).create()
}
