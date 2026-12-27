package com.naira.assistant.sandbox.files

import java.io.File

internal data class ResolvedSandboxPath(
    val file: File,
    val physicalRoot: File,
    val virtualRoot: String,
)
