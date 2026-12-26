package com.naira.assistant.core.sandbox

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

    fun arePresent(context: Context): Boolean {
        if (!Build.SUPPORTED_64_BIT_ABIS.contains("arm64-v8a")) return false
        val libraryDir = context.applicationInfo.nativeLibraryDir
        return REQUIRED.all { File(libraryDir, it).isFile }
    }
}
