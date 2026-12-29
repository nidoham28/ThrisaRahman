package com.naira.assistant.sandbox

import java.io.File

/**
 * Phases of an on-device PRoot Debian sandbox install. Shared by the F-Droid and Google Play builds.
 *
 * File operations (read/write/glob/grep/edit) operate directly on the
 * rootfs filesystem without proot — only shell commands go through proot.
 */
enum class RootfsInstallPhase { DOWNLOADING, VERIFYING, EXTRACTING, VALIDATING }
