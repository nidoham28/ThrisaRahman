package com.naira.assistant.sandbox.packages

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardOpenOption
import java.security.MessageDigest
import java.util.Base64
import java.util.zip.GZIPOutputStream
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** Pins the HTTPS host-source rule and the Alpine archive checksum verifier. */
class AlpineDownloadsTest {

    private lateinit var directory: File

    @Before
    fun createDirectory() {
        directory = Files.createTempDirectory("naira-alpine-download").toFile()
    }

    @After
    fun deleteDirectory() {
        directory.deleteRecursively()
    }

    @Test
    fun `host downloads always use https`() {
        val downloads = AlpineDownloads()

        assertEquals(
            "https://mirrors.aliyun.com/alpine/v3.21/main/aarch64/APKINDEX.tar.gz",
            downloads.httpsUrl("http://mirrors.aliyun.com/alpine/v3.21/main/aarch64/APKINDEX.tar.gz"),
        )
        assertEquals(
            "https://mirrors.aliyun.com/alpine/v3.21/main/aarch64/APKINDEX.tar.gz",
            downloads.httpsUrl("https://mirrors.aliyun.com/alpine/v3.21/main/aarch64/APKINDEX.tar.gz"),
        )
    }

    @Test
    fun `a package archive passes when one gzip member matches the APKINDEX checksum`() {
        val members = listOf(gzip("signature".toByteArray()), gzip("control".toByteArray()))
        val apk = apkWithMembers(members)
        val checksum = "Q1" + sha1Base64(members[1])

        assertNull(ApkArchiveVerifier.mismatch(apk, checksum))
    }

    @Test
    fun `a corrupted package archive is rejected`() {
        val apk = apkWithMembers(listOf(gzip("signature".toByteArray()), gzip("control".toByteArray())))
        val expected = "Q1" + sha1Base64("other".toByteArray())

        assertNotNull(ApkArchiveVerifier.mismatch(apk, expected))
    }

    @Test
    fun `a truncated package archive is rejected`() {
        val members = listOf(gzip("signature".toByteArray()), gzip("control".toByteArray()))
        val full = apkWithMembers(members).readBytes()
        val truncated = File(directory, "truncated.apk").apply { writeBytes(full.copyOf(full.size - 8)) }
        val checksum = "Q1" + sha1Base64(members[1])

        assertNotNull(ApkArchiveVerifier.mismatch(truncated, checksum))
    }

    @Test
    fun `an archive without a Q1 checksum is accepted`() {
        val apk = apkWithMembers(listOf(gzip("control".toByteArray())))

        assertNull(ApkArchiveVerifier.mismatch(apk, "Q2legacy"))
        assertNull(ApkArchiveVerifier.mismatch(apk, ""))
    }

    private fun apkWithMembers(members: List<ByteArray>): File =
        File(directory, "test.apk").apply {
            outputStream().use { out -> members.forEach { out.write(it) } }
        }

    private fun gzip(bytes: ByteArray): ByteArray =
        ByteArrayOutputStream().also { out ->
            GZIPOutputStream(out).use { it.write(bytes) }
        }.toByteArray()

    private fun sha1Base64(bytes: ByteArray): String =
        Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest(bytes))
}
