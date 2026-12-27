package com.naira.assistant.terminal.sandbox

import android.Manifest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The permission rule behind the terminal's full access. Naira targets API 28, so Android keeps it
 * on legacy storage, where the write permission covers the whole shared storage. A scoped view
 * would only mirror the app's own files, so it must not count as access.
 */
class SandboxSharedStorageAccessTest {

    @Test
    fun `the write permission grants access on the legacy view of every android version`() {
        for (sdk in listOf(26, 28, 29, 30, 33, 35)) {
            assertTrue(
                "API $sdk",
                SandboxSharedStorageAccess.hasSharedStorageAccess(sdk, writeGranted = true, legacyView = true, allFilesAccess = false),
            )
        }
    }

    @Test
    fun `without the write permission nothing outside the sandbox is reachable`() {
        assertFalse(SandboxSharedStorageAccess.hasSharedStorageAccess(26, writeGranted = false, legacyView = true, allFilesAccess = false))
        assertFalse(SandboxSharedStorageAccess.hasSharedStorageAccess(30, writeGranted = false, legacyView = true, allFilesAccess = false))
    }

    @Test
    fun `a scoped storage view is no access even with the permission`() {
        assertFalse(SandboxSharedStorageAccess.hasSharedStorageAccess(30, writeGranted = true, legacyView = false, allFilesAccess = false))
    }

    @Test
    fun `all files access is accepted without the write permission`() {
        assertTrue(SandboxSharedStorageAccess.hasSharedStorageAccess(30, writeGranted = false, legacyView = false, allFilesAccess = true))
    }

    @Test
    fun `only permissions the manifest declares for the android version are requested`() {
        val readAndWrite = listOf(
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
        )
        assertEquals(readAndWrite, SandboxSharedStorageAccess.sharedStoragePermissions(26))
        assertEquals(readAndWrite, SandboxSharedStorageAccess.sharedStoragePermissions(32))
        // READ_EXTERNAL_STORAGE is capped at API 32 in the manifest; writing covers reading.
        assertEquals(listOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), SandboxSharedStorageAccess.sharedStoragePermissions(33))
    }

    @Test
    fun `the refusal and its check agree with each other`() {
        // The file tools recognise the resolver's message by its head, so both must stay in step.
        assertTrue(SandboxSharedStorageAccess.isSharedStorageRefusal(SandboxSharedStorageAccess.SHARED_STORAGE_UNREACHABLE))
        assertFalse(SandboxSharedStorageAccess.isSharedStorageRefusal("File not found"))
        assertFalse(SandboxSharedStorageAccess.isSharedStorageRefusal(null))
    }
}
