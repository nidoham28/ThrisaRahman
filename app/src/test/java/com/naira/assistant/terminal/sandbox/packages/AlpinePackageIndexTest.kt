package com.naira.assistant.terminal.sandbox.packages

import java.io.ByteArrayOutputStream
import java.io.File
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Pins the host-side Alpine index reader and dependency resolver used as the apk fallback. */
class AlpinePackageIndexTest {

    private val providerAlias = "so:libc.musl-aarch64.so.1"

    @Test
    fun `alpine versions compare numerically and honour pre-release suffixes`() {
        assertTrue(AlpineVersions.compare("1.2.3-r1", "1.2.3-r0") > 0)
        assertTrue(AlpineVersions.compare("1.10", "1.9") > 0)
        assertTrue(AlpineVersions.compare("1.2.3", "1.2.3") == 0)
        assertTrue(AlpineVersions.compare("1.2.3-r2", "1.2.3-r10") < 0)
        assertTrue(AlpineVersions.compare("1.0_rc1", "1.0") < 0)
        assertTrue(AlpineVersions.compare("1.0_alpha", "1.0_beta") < 0)
        assertTrue(AlpineVersions.compare("1.0_rc1", "1.0_pre1") > 0)
        assertTrue(AlpineVersions.compare("1.0_pre1-r0", "1.0_pre1-r0") == 0)
        assertTrue(AlpineVersions.compare("1.0_1", "1.0.1") < 0)
    }

    @Test
    fun `the index records dependencies and resolves shared-object providers`() {
        val index = apkIndex(
            """
            C:Q1
            P:python3
            V:3.12.0-r0
            D:$providerAlias

            C:Q1
            P:musl
            V:1.2.5-r0
            p:$providerAlias=1.2.5-r0
            k:1

            """.trimIndent(),
        )

        val (packages, providers) = AlpineApkIndex.parse(index, repositoryBase = "http://mirror/main")

        assertEquals(listOf(providerAlias), packages.getValue("python3").deps)
        assertEquals("3.12.0-r0", packages.getValue("python3").version)
        assertEquals("http://mirror/main", packages.getValue("python3").repositoryBase)
        assertEquals("musl", providers.getValue(providerAlias))
    }

    @Test
    fun `a provider already installed wins a tie, then priority, then name`() {
        fun record(name: String) = "P:$name\nV:1.0-r0\np:so:libfoo.so.1\n\n"
        val ties = apkIndex(record("providerB") + record("providerA"))

        val byName = AlpineApkIndex.parse(ties)
        assertEquals("providerA", byName.second.getValue("so:libfoo.so.1"))

        val preferred = AlpineApkIndex.parse(ties, preferredPackages = setOf("providerB"))
        assertEquals("providerB", preferred.second.getValue("so:libfoo.so.1"))
    }

    @Test
    fun `an install collects everything newer or missing along the dependency chain`() {
        val (packages, providers) = AlpineApkIndex.parse(
            apkIndex("P:python3\nV:3.12.0-r0\nD:$providerAlias\n\nP:musl\nV:1.2.5-r0\np:$providerAlias=1.2.5-r0\n\n"),
        )

        val upgrade = AlpinePackageChanges.collect(
            listOf("python3"), packages, providers, installed = mapOf("python3" to "3.11.0-r0"),
        )
        assertEquals(listOf("python3", "musl"), upgrade.toList())

        val current = AlpinePackageChanges.collect(
            listOf("python3"), packages, providers, installed = mapOf("python3" to "3.12.0-r0", "musl" to "1.2.5-r0"),
        )
        assertTrue(current.isEmpty())
    }

    @Test
    fun `an unreadable index fails instead of reporting an empty one`() {
        val broken = File.createTempFile("APKINDEX", ".tar.gz").apply { writeText("not gzip"); deleteOnExit() }

        try {
            AlpineApkIndex.parse(broken)
            fail("Expected the corrupt index to be rejected")
        } catch (expected: java.io.IOException) {
            // A gzip or tar failure is the expected shape; an AssertionError above is not an IOException.
        }
    }

    private fun apkIndex(records: String): File {
        val payload = records.toByteArray(Charsets.UTF_8)
        val bytes = ByteArrayOutputStream().also { out ->
            java.util.zip.GZIPOutputStream(out).use { gzip ->
                TarArchiveOutputStream(gzip).use { tar ->
                    tar.putArchiveEntry(TarArchiveEntry("APKINDEX").apply { size = payload.size.toLong() })
                    tar.write(payload)
                    tar.closeArchiveEntry()
                }
            }
        }.toByteArray()
        return File.createTempFile("APKINDEX", ".tar.gz").apply { writeBytes(bytes); deleteOnExit() }
    }
}
