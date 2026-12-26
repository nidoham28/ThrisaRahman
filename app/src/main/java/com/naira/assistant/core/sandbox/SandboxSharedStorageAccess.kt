package com.naira.assistant.core.sandbox

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings

/**
 * Shared-storage access gate for the sandbox's `/mnt/shared` mount.
 *
 * Naira does not declare `MANAGE_EXTERNAL_STORAGE`, so the mount stays off in this build; the
 * helpers remain so the sandbox engine can be enabled without changing its call sites.
 */
const val SHARED_STORAGE_SUPPORTED: Boolean = false

object SandboxSharedStorageAccess {
    fun isGranted(context: Context): Boolean =
        SHARED_STORAGE_SUPPORTED && if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                Environment.isExternalStorageManager()
            } catch (_: IndexOutOfBoundsException) {
                false
            }
        } else {
            context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED &&
                context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
                    PackageManager.PERMISSION_GRANTED
        }

    fun settingsIntent(context: Context): Intent? {
        if (!SHARED_STORAGE_SUPPORTED || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return Intent(
            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.parse("package:${context.packageName}"),
        ).takeIf { it.resolveActivity(context.packageManager) != null }
            ?: Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                .takeIf { it.resolveActivity(context.packageManager) != null }
    }

    val legacyPermissions: Array<String>
        get() = if (!SHARED_STORAGE_SUPPORTED) emptyArray() else arrayOf(
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
        )
}
