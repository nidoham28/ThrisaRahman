package com.naira.assistant.terminal.sandbox

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import androidx.core.content.ContextCompat

/**
 * Says whether the terminal may mount the device's shared storage at `/mnt/shared`.
 *
 * Naira targets API 28, so Android keeps it on legacy external storage, where
 * [Manifest.permission.WRITE_EXTERNAL_STORAGE] grants read and write access to the whole shared
 * storage and no all-files permission is needed. That holds only while `targetSdk` stays below
 * 30: for an app that targets 30 the permission stops granting anything. The check therefore
 * reads the storage view the device actually gave the app instead of assuming it.
 */
object SandboxSharedStorageAccess {
    fun isGranted(context: Context): Boolean {
        val sdk = Build.VERSION.SDK_INT
        return hasSharedStorageAccess(
            sdkInt = sdk,
            writeGranted = ContextCompat.checkSelfPermission(
                context, Manifest.permission.WRITE_EXTERNAL_STORAGE,
            ) == PackageManager.PERMISSION_GRANTED,
            // Below Android 10 there is no scoped storage, so every app has the legacy view.
            legacyView = sdk < Build.VERSION_CODES.Q ||
                runCatching { Environment.isExternalStorageLegacy() }.getOrDefault(false),
            allFilesAccess = sdk >= Build.VERSION_CODES.R &&
                runCatching { Environment.isExternalStorageManager() }.getOrDefault(false),
        )
    }

    /**
     * Storage permissions that are declared for this Android version and not granted yet; an
     * empty list means the dialog cannot add anything.
     */
    fun missingPermissions(context: Context): List<String> =
        sharedStoragePermissions(Build.VERSION.SDK_INT).filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }

    /** The one way the user opens the terminal to shared storage, for the model and the user alike. */
    internal const val SHARED_STORAGE_REMEDY: String =
        "The user can mount the device's shared storage at /mnt/shared by turning off Sandbox in " +
            "Settings → Terminal and granting storage access."

    private const val SHARED_STORAGE_REFUSED_HEAD = "Shared storage is outside the sandbox"

    /** Why a file-tool path under /mnt/shared was refused. */
    internal const val SHARED_STORAGE_UNREACHABLE: String =
        "$SHARED_STORAGE_REFUSED_HEAD, so this path is not reachable. $SHARED_STORAGE_REMEDY"

    /** Whether [message] is [SHARED_STORAGE_UNREACHABLE], as thrown by the path resolver. */
    internal fun isSharedStorageRefusal(message: String?): Boolean =
        message?.startsWith(SHARED_STORAGE_REFUSED_HEAD) == true

    /**
     * The access rule by Android version, kept free of platform calls so it can be unit-tested.
     *
     * [legacyView] is whether the app sees the legacy (pre-scoped) storage, and [allFilesAccess] is
     * the grant a build that declares `MANAGE_EXTERNAL_STORAGE` can receive instead.
     */
    internal fun hasSharedStorageAccess(
        sdkInt: Int,
        writeGranted: Boolean,
        legacyView: Boolean,
        allFilesAccess: Boolean,
    ): Boolean = when {
        allFilesAccess -> true
        // A scoped view would mount only Naira's own files instead of the device's, so it is no access.
        sdkInt >= Build.VERSION_CODES.Q && !legacyView -> false
        else -> writeGranted
    }

    /**
     * Permissions to request for full access on [sdkInt]. `READ_EXTERNAL_STORAGE` is declared only up
     * to API 32 in the manifest; from Android 13 the write permission alone is requested, and it
     * covers reading as well.
     */
    internal fun sharedStoragePermissions(sdkInt: Int): List<String> =
        if (sdkInt >= 33) {
            listOf(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            listOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
}
