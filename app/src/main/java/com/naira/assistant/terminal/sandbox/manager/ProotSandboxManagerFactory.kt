package com.naira.assistant.terminal.sandbox.manager

import android.content.Context
import com.naira.assistant.terminal.sandbox.SandboxManager
import com.naira.assistant.terminal.sandbox.SandboxManagerFactory
import com.naira.assistant.terminal.settings.SandboxSettingsStorage

class ProotSandboxManagerFactory(
    private val context: Context,
    private val settings: () -> SandboxSettingsStorage,
) : SandboxManagerFactory {
    // The AppContainer-owned factory keeps one ProotSandboxManager for the process. ChatViewModel,
    // GenerationManager, and TaskExecutionEngine borrow it; their shorter lifecycles must not stop
    // the shared scope. One instance also lets the internal mutex serialize every mutation of the
    // selected rootfs and prevent cross-conversation package database corruption.
    private val shared by lazy { ProotSandboxManager(context, settings()) }
    override fun create(): SandboxManager = shared
    override fun isAvailable(): Boolean = true
}
