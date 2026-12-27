package com.naira.assistant.terminal.sandbox

import java.io.File

/**
 * Manages an on-device Linux sandbox (PRoot with Alpine, Debian or Ubuntu).
 * Shared by the F-Droid and Google Play builds.
 *
 * File operations (read/write/glob/grep/edit) operate directly on the
 * rootfs filesystem without proot — only shell commands go through proot.
 */
enum class RootfsInstallPhase { DOWNLOADING, VERIFYING, EXTRACTING, VALIDATING }
