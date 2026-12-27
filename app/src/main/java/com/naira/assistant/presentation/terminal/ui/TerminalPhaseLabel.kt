package com.naira.assistant.presentation.terminal.ui

import com.naira.assistant.sandbox.RootfsInstallPhase

/** Human label for the phase an ongoing rootfs install reports. */
internal fun phaseLabel(phase: RootfsInstallPhase): String = when (phase) {
    RootfsInstallPhase.DOWNLOADING -> "Downloading environment…"
    RootfsInstallPhase.VERIFYING -> "Verifying download…"
    RootfsInstallPhase.EXTRACTING -> "Extracting files…"
    RootfsInstallPhase.VALIDATING -> "Preparing environment…"
}
