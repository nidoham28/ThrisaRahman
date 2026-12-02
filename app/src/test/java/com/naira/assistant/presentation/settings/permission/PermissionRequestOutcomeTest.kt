package com.naira.assistant.presentation.settings.permission

import android.Manifest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Android 14+ returns a *partially denied* map for a successful media request,
 * which previously made the settings screen claim the user had denied access.
 */
class PermissionRequestOutcomeTest {

    private fun results(vararg pairs: Pair<String, Boolean>) = mapOf(*pairs)

    @Test
    fun `allow all on android 14 counts as granted`() {
        // "Allow all" grants images/video; the selected-visual permission is declined.
        val outcome = permissionRequestOutcome(
            results(
                Manifest.permission.READ_MEDIA_IMAGES to true,
                Manifest.permission.READ_MEDIA_VIDEO to true,
                Manifest.permission.READ_MEDIA_AUDIO to true,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED to false,
            )
        )
        assertEquals(PermissionRequestOutcome.GRANTED, outcome)
    }

    @Test
    fun `select photos on android 14 reports partial media access`() {
        // "Select photos and videos" grants only the selected-visual permission;
        // audio is a separate dialog and stays granted from an earlier request.
        val outcome = permissionRequestOutcome(
            results(
                Manifest.permission.READ_MEDIA_IMAGES to false,
                Manifest.permission.READ_MEDIA_VIDEO to false,
                Manifest.permission.READ_MEDIA_AUDIO to true,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED to true,
            )
        )
        assertEquals(PermissionRequestOutcome.PARTIAL_MEDIA, outcome)
    }

    @Test
    fun `select photos with audio also denied is still reported as denied`() {
        val outcome = permissionRequestOutcome(
            results(
                Manifest.permission.READ_MEDIA_IMAGES to false,
                Manifest.permission.READ_MEDIA_VIDEO to false,
                Manifest.permission.READ_MEDIA_AUDIO to false,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED to true,
            )
        )
        assertEquals(PermissionRequestOutcome.DENIED, outcome)
    }

    @Test
    fun `denying media entirely is reported as denied`() {
        val outcome = permissionRequestOutcome(
            results(
                Manifest.permission.READ_MEDIA_IMAGES to false,
                Manifest.permission.READ_MEDIA_VIDEO to false,
                Manifest.permission.READ_MEDIA_AUDIO to false,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED to false,
            )
        )
        assertEquals(PermissionRequestOutcome.DENIED, outcome)
    }

    @Test
    fun `denied non-media permission is not hidden by media success`() {
        val outcome = permissionRequestOutcome(
            results(
                Manifest.permission.READ_MEDIA_IMAGES to true,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED to false,
                Manifest.permission.RECORD_AUDIO to false,
            )
        )
        assertEquals(PermissionRequestOutcome.DENIED, outcome)
    }

    @Test
    fun `legacy pre android 13 storage request is evaluated normally`() {
        assertEquals(
            PermissionRequestOutcome.GRANTED,
            permissionRequestOutcome(results(Manifest.permission.READ_EXTERNAL_STORAGE to true)),
        )
        assertEquals(
            PermissionRequestOutcome.DENIED,
            permissionRequestOutcome(results(Manifest.permission.READ_EXTERNAL_STORAGE to false)),
        )
    }

    @Test
    fun `empty request reports nothing`() {
        assertEquals(PermissionRequestOutcome.EMPTY, permissionRequestOutcome(emptyMap()))
    }

    @Test
    fun `partial media access is not counted as full library access`() {
        assertEquals(
            MediaAccessLevel.PARTIAL,
            mediaAccessLevel(
                results(
                    Manifest.permission.READ_MEDIA_IMAGES to false,
                    Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED to true,
                )
            ),
        )
        assertEquals(
            MediaAccessLevel.FULL,
            mediaAccessLevel(results(Manifest.permission.READ_MEDIA_IMAGES to true)),
        )
        assertEquals(
            MediaAccessLevel.NONE,
            mediaAccessLevel(results(Manifest.permission.READ_MEDIA_IMAGES to false)),
        )
    }

    /* ---------------- PermissionStatus summary counting ---------------- */

    private fun allGrantedExcept(batteryUnrestricted: Boolean) = PermissionStatus(
        hasMic = true,
        hasCalendar = true,
        hasNotifications = true,
        hasExactAlarm = true,
        hasBluetooth = true,
        hasMedia = true,
        hasAllMedia = true,
        hasAllFiles = false,
        hasModifySystemSettings = true,
        hasAccessibility = true,
        hasBatteryUnrestricted = batteryUnrestricted,
        allFilesAccessSupported = false,
    )

    @Test
    fun `battery unrestriction counts toward the granted summary`() {
        val restricted = allGrantedExcept(batteryUnrestricted = false)
        assertEquals(9, restricted.totalCount)
        assertEquals(8, restricted.grantedCount)
        assertFalse(restricted.allGranted)

        val unrestricted = allGrantedExcept(batteryUnrestricted = true)
        assertEquals(9, unrestricted.totalCount)
        assertEquals(9, unrestricted.grantedCount)
        assertTrue(unrestricted.allGranted)
    }

    @Test
    fun `unsupported all-files access is excluded from the summary`() {
        // Without a MANAGE_EXTERNAL_STORAGE declaration the row can never be
        // granted, so it must not make the summary permanently incomplete.
        val status = allGrantedExcept(batteryUnrestricted = true)
        assertEquals(9, status.totalCount)
        assertTrue(status.allGranted)

        val declaring = status.copy(allFilesAccessSupported = true)
        assertEquals(10, declaring.totalCount)
        assertEquals(9, declaring.grantedCount)
        assertFalse(declaring.allGranted)

        assertTrue(declaring.copy(hasAllFiles = true).allGranted)
    }

    @Test
    fun `accessibility connection state is separate from the permission grant`() {
        // The toggle can be on while Android has not bound the service (normal
        // right after an update/reinstall). The grant still counts as granted —
        // otherwise the summary would demand a permission the user already gave —
        // but the connection flag lets the UI report the real state.
        val enabledButNotRunning = allGrantedExcept(batteryUnrestricted = true)
        assertTrue(enabledButNotRunning.hasAccessibility)
        assertFalse(enabledButNotRunning.accessibilityConnected)
        assertEquals(9, enabledButNotRunning.grantedCount)

        val connected = enabledButNotRunning.copy(accessibilityConnected = true)
        assertTrue(connected.allGranted)
    }
}
