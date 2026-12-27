@file:Suppress("SpellCheckingInspection")

package com.naira.assistant.presentation.settings.permission

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.size
import androidx.core.content.ContextCompat
import com.naira.assistant.terminal.sandbox.SandboxSharedStorageAccess
import com.naira.assistant.core.service.screen.NairaAccessibilityService


/* ------------------------------------------------------------------ */
/*  Permissions helpers                                               */
/* ------------------------------------------------------------------ */

internal data class PermissionStatus(
    val hasMic: Boolean,
    val hasCalendar: Boolean,
    val hasNotifications: Boolean,
    val hasExactAlarm: Boolean,
    val hasBluetooth: Boolean,
    val hasMedia: Boolean,
    val hasAllMedia: Boolean,
    val hasAllFiles: Boolean,
    /**
     * True when the terminal may mount the device's shared storage (Settings → Terminal →
     * Sandbox off): the storage permission Android granted for the legacy storage view.
     *
     * Deliberately excluded from [grantedCount]: full access is the user's optional choice, not
     * a requirement of the app.
     */
    val hasSharedStorageAccess: Boolean = false,
    val hasModifySystemSettings: Boolean,
    val hasAccessibility: Boolean,
    /**
     * True only when Android has actually bound the accessibility service.
     *
     * The toggle in system settings can be on while the service is not running
     * — that is the normal state right after an app update, a reinstall, or an
     * OEM killing the process. Screen reading, capture, and gestures only work
     * once the service is bound, so the UI must not report "enabled" alone as
     * if screen access were usable.
     *
     * Deliberately excluded from [grantedCount]: the permission *is* granted, so
     * counting the connection as a second requirement would show an incomplete
     * summary that the user cannot fix by granting anything. It drives the
     * status text instead.
     */
    val accessibilityConnected: Boolean = false,
    /**
     * True when the app is exempt from Doze/App Standby battery optimization.
     *
     * Background wake-word listening is a foreground service, but an optimized app
     * can still be frozen or have its service stopped by the system, so the user
     * needs a way to check and fix this.
     */
    val hasBatteryUnrestricted: Boolean = false,
    /**
     * True only when this build declares `MANAGE_EXTERNAL_STORAGE`.
     *
     * All-files access can never be granted without that declaration, so it must
     * not count toward the granted summary — otherwise Android 11+ (including
     * Android 15) shows a permanently unsatisfiable permission.
     */
    val allFilesAccessSupported: Boolean = false,
) {
    /** Permissions that are always grantable on every supported Android version. */
    private val alwaysRequired: List<Boolean>
        get() = listOf(
            hasMic, hasCalendar, hasNotifications, hasExactAlarm, hasBluetooth,
            hasAllMedia, hasModifySystemSettings, hasAccessibility, hasBatteryUnrestricted
        )

    val totalCount: Int
        get() = alwaysRequired.size + if (allFilesAccessSupported) 1 else 0

    val grantedCount: Int
        get() = alwaysRequired.count { it } +
            if (allFilesAccessSupported && hasAllFiles) 1 else 0

    val allGranted: Boolean
        get() = grantedCount == totalCount
}

internal class PermissionActions(
    val onRequestAll: () -> Unit,
    val onRequestMic: () -> Unit,
    val onRequestCalendar: () -> Unit,
    val onRequestNotifications: () -> Unit,
    val onRequestExactAlarm: () -> Unit,
    val onRequestBluetooth: () -> Unit,
    val onRequestMedia: () -> Unit,
    val onRequestAllFiles: () -> Unit,
    val onRequestModifySystemSettings: () -> Unit,
    val onRequestBatteryUnrestricted: () -> Unit,
    val onOpenAccessibility: () -> Unit,
    val onOpenAppSettings: () -> Unit,
    val onOpenPermissions: () -> Unit
)

@RequiresApi(Build.VERSION_CODES.R)
internal fun checkPermissions(context: Context): PermissionStatus {
    val hasMic = ContextCompat.checkSelfPermission(
        context, Manifest.permission.RECORD_AUDIO
    ) == PackageManager.PERMISSION_GRANTED

    val hasCalendar = ContextCompat.checkSelfPermission(
        context, Manifest.permission.READ_CALENDAR
    ) == PackageManager.PERMISSION_GRANTED && ContextCompat.checkSelfPermission(
        context, Manifest.permission.WRITE_CALENDAR
    ) == PackageManager.PERMISSION_GRANTED

    val hasNotifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.areNotificationsEnabled() != false
    }

    val hasExactAlarm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        am?.canScheduleExactAlarms() != false
    } else true

    val hasBluetooth = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || ContextCompat.checkSelfPermission(
        context, Manifest.permission.BLUETOOTH_CONNECT
    ) == PackageManager.PERMISSION_GRANTED

    val mediaPermissions = mediaReadPermissions()
    // Selected-visual-media access is partial access, so it must not count
    // toward the full-library permission check. It is only added to the list
    // on Android 14 and later by mediaReadPermissions().
    val fullMediaPermissions = mediaPermissions.filterNot {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            it == Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
        } else {
            TODO("VERSION.SDK_INT < UPSIDE_DOWN_CAKE")
        }
    }
    val grantedMediaCount = fullMediaPermissions.count {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }
    val hasAllMedia = fullMediaPermissions.isNotEmpty() && grantedMediaCount == fullMediaPermissions.size
    val hasSelectedVisualMedia = Build.VERSION.SDK_INT >= 34 && ContextCompat.checkSelfPermission(
        context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
    ) == PackageManager.PERMISSION_GRANTED
    val hasMedia = hasAllMedia || hasSelectedVisualMedia || grantedMediaCount > 0
    val allFilesAccessSupported = isAllFilesAccessSupported(context)
    // Not needed below Android 11; above it, only "granted" once the app both
    // declares MANAGE_EXTERNAL_STORAGE and the user allowed all-files access.
    val hasAllFiles = !allFilesAccessSupported || Environment.isExternalStorageManager()
    val hasModifySystemSettings = AndroidSettings.System.canWrite(context)
    val hasAccessibility = NairaAccessibilityService.isEnabledInSettings(context)
    val hasBatteryUnrestricted = isIgnoringBatteryOptimizations(context)

    return PermissionStatus(
        hasMic = hasMic,
        hasCalendar = hasCalendar,
        hasNotifications = hasNotifications,
        hasExactAlarm = hasExactAlarm,
        hasBluetooth = hasBluetooth,
        hasMedia = hasMedia,
        hasAllMedia = hasAllMedia,
        hasAllFiles = hasAllFiles,
        hasSharedStorageAccess = SandboxSharedStorageAccess.isGranted(context),
        hasModifySystemSettings = hasModifySystemSettings,
        hasAccessibility = hasAccessibility,
        accessibilityConnected = NairaAccessibilityService.isRunning,
        hasBatteryUnrestricted = hasBatteryUnrestricted,
        allFilesAccessSupported = allFilesAccessSupported,
    )
}

/**
 * Whether the app is exempt from Doze/App Standby battery optimization.
 *
 * An app that does not hold the exemption is optimized, so `true` here means
 * "unrestricted". Below API 23 the whole concept does not exist and background
 * work is not restricted this way, so it reports `true` to keep the summary
 * honest on the app's minimum supported version (API 26 devices always reach
 * the real API, this branch only guards the declared contract).
 */
internal fun isIgnoringBatteryOptimizations(context: Context): Boolean {
    val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        ?: return true
    return powerManager.isIgnoringBatteryOptimizations(context.packageName)
}

internal fun mediaReadPermissions(): List<String> = when {
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> buildList {
        add(Manifest.permission.READ_MEDIA_IMAGES)
        add(Manifest.permission.READ_MEDIA_VIDEO)
        add(Manifest.permission.READ_MEDIA_AUDIO)
        if (Build.VERSION.SDK_INT >= 34) add(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    }
    Build.VERSION.SDK_INT <= Build.VERSION_CODES.Q -> listOf(
        Manifest.permission.READ_EXTERNAL_STORAGE,
        Manifest.permission.WRITE_EXTERNAL_STORAGE
    )
    else -> listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

/**
 * True when the installed build declares `MANAGE_EXTERNAL_STORAGE`.
 *
 * `Environment.isExternalStorageManager()` can only ever be true for apps that
 * declare the permission, and `ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION`
 * does not list apps that omit it. Checking the merged manifest keeps the
 * settings UI honest if the permission is added or removed in the future.
 */
@RequiresApi(Build.VERSION_CODES.R)
internal fun isAllFilesAccessSupported(context: Context): Boolean = runCatching {
    val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()),
        )
    } else {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
    }
    packageInfo.requestedPermissions?.contains(Manifest.permission.MANAGE_EXTERNAL_STORAGE) == true
}.getOrDefault(false)

/**
 * The media access an Android permission request actually produced.
 */
internal enum class MediaAccessLevel {
    /** No media permission was granted. */
    NONE,

    /** Android 14+ partial access: only the photos/videos the user picked are readable. */
    PARTIAL,

    /** Full photo/video library access (plus audio when it was requested). */
    FULL,
}

/**
 * Classifies a `RequestMultiplePermissions` result for the media permissions.
 *
 * On Android 14+ (API 34) the photo permission dialog offers "Allow all" and
 * "Select photos and videos". "Allow all" grants `READ_MEDIA_IMAGES`/`VIDEO` and
 * *declines* `READ_MEDIA_VISUAL_USER_SELECTED`, while "Select …" grants only
 * `READ_MEDIA_VISUAL_USER_SELECTED`. Both answers give the app working media
 * access, so a plain "every value is true" check reports a successful request
 * as a failure on Android 14 and 15.
 */
internal fun mediaAccessLevel(results: Map<String, Boolean>): MediaAccessLevel {
    if (results[Manifest.permission.READ_MEDIA_IMAGES] == true ||
        results[Manifest.permission.READ_MEDIA_VIDEO] == true
    ) {
        return MediaAccessLevel.FULL
    }
    return if (results[Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED] == true) {
        MediaAccessLevel.PARTIAL
    } else {
        MediaAccessLevel.NONE
    }
}

/**
 * How a runtime permission request ended, from the user's point of view.
 */
internal enum class PermissionRequestOutcome {
    /** Nothing was requested, so there is nothing to report. */
    EMPTY,

    /** Every requested permission was granted. */
    GRANTED,

    /** Media access was granted only for the picked photos and videos. */
    PARTIAL_MEDIA,

    /** At least one requested permission was denied. */
    DENIED,
}

/**
 * Turns a `RequestMultiplePermissions` result into user-facing feedback.
 *
 * The media permissions need special handling on Android 14+:
 *  - "Allow all" grants `READ_MEDIA_IMAGES`/`VIDEO` and *declines*
 *    `READ_MEDIA_VISUAL_USER_SELECTED` (it is no longer needed).
 *  - "Select photos and videos" grants `READ_MEDIA_VISUAL_USER_SELECTED` and
 *    declines `READ_MEDIA_IMAGES`/`VIDEO`.
 *
 * Both answers give the app working media access, so a plain "all values are
 * true" check wrongly reports a successful request as denied on Android 14 and
 * Android 15. The permission that the user's choice made redundant is therefore
 * excluded from the denial check.
 */
@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
internal fun permissionRequestOutcome(results: Map<String, Boolean>): PermissionRequestOutcome {
    if (results.isEmpty()) return PermissionRequestOutcome.EMPTY

    val satisfiedByUserChoice = when (mediaAccessLevel(results)) {
        MediaAccessLevel.FULL -> setOf(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        MediaAccessLevel.PARTIAL -> setOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
        )
        MediaAccessLevel.NONE -> emptySet()
    }
    val denied = results.filterValues { granted -> !granted }.keys - satisfiedByUserChoice

    return when {
        denied.isNotEmpty() -> PermissionRequestOutcome.DENIED
        mediaAccessLevel(results) == MediaAccessLevel.PARTIAL -> PermissionRequestOutcome.PARTIAL_MEDIA
        else -> PermissionRequestOutcome.GRANTED
    }
}

internal fun openAppSettings(context: Context) {
    runCatching {
        val intent = Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(context, "Unable to open app settings.", Toast.LENGTH_SHORT).show()
    }
}

internal fun isDefaultAssistant(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
    val roleManager = context.getSystemService(RoleManager::class.java) ?: return false
    return roleManager.isRoleAvailable(RoleManager.ROLE_ASSISTANT) &&
        roleManager.isRoleHeld(RoleManager.ROLE_ASSISTANT)
}

internal fun openDefaultAssistantSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val roleManager = context.getSystemService(RoleManager::class.java)
        if (roleManager?.isRoleAvailable(RoleManager.ROLE_ASSISTANT) == true) {
            runCatching {
                context.startActivity(roleManager.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT))
            }.onFailure {
                openDefaultAppsSettings(context)
            }
            return
        }
    }
    openDefaultAppsSettings(context)
}

private fun openDefaultAppsSettings(context: Context) {
    runCatching {
        context.startActivity(Intent(AndroidSettings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
    }.onFailure {
        Toast.makeText(
            context,
            "Open Android Settings > Apps > Default apps > Digital assistant app.",
            Toast.LENGTH_LONG,
        ).show()
    }
}

internal fun openExactAlarmSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val intent = Intent(AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }.recoverCatching { openAppSettings(context) }
    } else {
        Toast.makeText(context, "Exact alarm permission is granted by default on this version.", Toast.LENGTH_SHORT).show()
    }
}

internal fun openNotificationSettings(context: Context) {
    val intent = Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(AndroidSettings.EXTRA_APP_PACKAGE, context.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }.recoverCatching { openAppSettings(context) }
}

internal fun openAllFilesAccessSettings(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
    val appIntent = Intent(AndroidSettings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
        data = Uri.fromParts("package", context.packageName, null)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(appIntent) }.recoverCatching {
        val fallback = Intent(AndroidSettings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(fallback)
    }.onFailure {
        Toast.makeText(context, "Unable to open all-files access settings.", Toast.LENGTH_SHORT).show()
    }
}

/**
 * Opens the system list where the user can exempt this app from battery optimization.
 *
 * Uses `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`, the settings list any app may
 * open. `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` would show a one-tap dialog,
 * but it requires holding `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, which Google Play
 * restricts to specific exempt categories. Opening the list keeps the flow honest
 * without asking for a policy-restricted permission.
 */
internal fun openBatteryOptimizationSettings(context: Context) {
    val intent = Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
        .recoverCatching { openAppSettings(context) }
        .onFailure {
            Toast.makeText(
                context,
                "Open Android Settings > Apps > $context.packageName > Battery > Unrestricted.",
                Toast.LENGTH_LONG,
            ).show()
        }
}

internal fun openModifySystemSettings(context: Context) {
    if (AndroidSettings.System.canWrite(context)) return
    val intent = Intent(AndroidSettings.ACTION_MANAGE_WRITE_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
        .recoverCatching { openAppSettings(context) }
        .onFailure {
            Toast.makeText(context, "Unable to open system settings access.", Toast.LENGTH_SHORT).show()
        }
}

internal fun openAccessibilitySettings(context: Context) {
    val intent = Intent(AndroidSettings.ACTION_ACCESSIBILITY_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }.recoverCatching { openAppSettings(context) }
        .onFailure {
            Toast.makeText(context, "Unable to open accessibility settings.", Toast.LENGTH_SHORT).show()
        }
}
