package com.naira.assistant.terminal.sandbox

import android.content.Context
import android.os.Build
import java.io.File

/**
 * Checks whether the device can run the bundled PRoot binaries.
 *
 * Agora ships `libproot_exec.so`, `libproot_loader.so`, and `libtalloc.so` for `arm64-v8a` only,
 * so a 32-bit or x86 device must report the terminal unavailable instead of failing at exec time.
 */
internal object SandboxNativeBinaries {
    private val REQUIRED = listOf(
        "libproot_exec.so",
        "libproot_loader.so",
        "libtalloc.so",
    )

    // The installed ABI and native library directory never change while the app runs, and the
    // terminal's tool availability consults this on every chat turn, so it is read once.
    @Volatile
    private var cached: Boolean? = null

    fun arePresent(context: Context): Boolean =
        cached ?: check(context.applicationInfo.nativeLibraryDir).also { cached = it }

    private fun check(libraryDir: String): Boolean =
        Build.SUPPORTED_64_BIT_ABIS.contains("arm64-v8a") &&
            REQUIRED.all { File(libraryDir, it).isFile }
}
