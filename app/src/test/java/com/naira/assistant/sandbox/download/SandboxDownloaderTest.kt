package com.naira.assistant.sandbox.download

import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Pins retry, mirror fallback, HTTP Range resume and verification of the shared downloader. */
class SandboxDownloaderTest {

    private lateinit var directory: File

    @Before
    fun createDirectory() {
        directory = Files.createTempDirectory("naira-download").toFile()
    }

    @After
    fun deleteDirectory() {
        directory.deleteRecursively()
    }

    @Test
    fun `a transient server failure is retried and succeeds`() = runBlocking {
        val body = "hello".toByteArray()
        var attempts = 0
        val downloader = SandboxDownloader { url ->
            FakeConnection(url) {
                attempts++
                if (attempts == 1) Response(503, ByteArray(0)) else Response(200, body)
            }
        }
        val destination = File(directory, "archive.bin")

        val result = downloader.download(
            DownloadRequest(
                sources = listOf("https://one.example/archive.bin"),
                destination = destination,
                expectedBytes = body.size.toLong(),
                expectedSha256 = sha256(body),
            ),
        )

        assertEquals(2, attempts)
        assertEquals(body.size.toLong(), result.bytes)
        assertArrayEquals(body, destination.readBytes())
    }

    @Test
    fun `a failed source falls back to the next mirror`() = runBlocking {
        val body = "mirror".toByteArray()
        val requested = mutableListOf<String>()
        val downloader = SandboxDownloader { url ->
            requested.add(url.toString())
            FakeConnection(url) {
                if (url.host == "bad.example") Response(404, ByteArray(0))
                else Response(200, body)
            }
        }
        val destination = File(directory, "archive.bin")

        downloader.download(
            DownloadRequest(
                sources = listOf("https://bad.example/archive.bin", "https://good.example/archive.bin"),
                destination = destination,
                expectedBytes = body.size.toLong(),
            ),
        )

        assertEquals(
            listOf("https://bad.example/archive.bin", "https://good.example/archive.bin"),
            requested,
        )
        assertArrayEquals(body, destination.readBytes())
    }

    @Test
    fun `a checksum mismatch moves to the next source without retrying the bad mirror`() = runBlocking {
        val good = "correct".toByteArray()
        val counts = mutableMapOf<String, Int>()
        val downloader = SandboxDownloader { url ->
            FakeConnection(url) {
                counts[url.host] = (counts[url.host] ?: 0) + 1
                if (url.host == "corrupt.example") Response(200, "corrupt".toByteArray())
                else Response(200, good)
            }
        }
        val destination = File(directory, "archive.bin")

        downloader.download(
            DownloadRequest(
                sources = listOf("https://corrupt.example/archive.bin", "https://good.example/archive.bin"),
                destination = destination,
                expectedBytes = good.size.toLong(),
                expectedSha256 = sha256(good),
            ),
        )

        assertEquals(1, counts["corrupt.example"])
        assertEquals(1, counts["good.example"])
        assertArrayEquals(good, destination.readBytes())
    }

    @Test
    fun `a validation failure is not retried on the same source`() = runBlocking {
        var attempts = 0
        val downloader = SandboxDownloader { url ->
            FakeConnection(url) {
                attempts++
                Response(200, "not-an-apk".toByteArray())
            }
        }
        val destination = File(directory, "package.apk")

        try {
            downloader.download(
                DownloadRequest(
                    sources = listOf("https://mirror.example/package.apk"),
                    destination = destination,
                    validate = { "invalid archive" },
                ),
            )
            throw AssertionError("Expected validation to fail")
        } catch (expected: IOException) {
            assertEquals("invalid archive", expected.message)
        }

        assertEquals(1, attempts)
        assertFalse(destination.exists())
        assertFalse(File(directory, "package.apk.part").exists())
    }

    @Test
    fun `a partial download resumes with HTTP Range`() = runBlocking {
        val body = "hello world".toByteArray()
        val destination = File(directory, "archive.bin")
        File(directory, "archive.bin.part").writeBytes(body.copyOfRange(0, 3))
        val seenRange = mutableListOf<String?>()
        val downloader = SandboxDownloader { url ->
            FakeConnection(url) {
                seenRange.add(it.getRequestProperty("Range") ?: "")
                Response(
                    code = 206,
                    body = body.copyOfRange(3, body.size),
                    headers = mapOf(
                        "Content-Range" to "bytes 3-${body.size - 1}/${body.size}",
                        "Content-Length" to (body.size - 3).toString(),
                    ),
                )
            }
        }

        val result = downloader.download(
            DownloadRequest(
                sources = listOf("https://mirror.example/archive.bin"),
                destination = destination,
                expectedBytes = body.size.toLong(),
                expectedSha256 = sha256(body),
            ),
        )

        assertEquals(listOf("bytes=3-"), seenRange)
        assertEquals(body.size.toLong(), result.bytes)
        assertArrayEquals(body, destination.readBytes())
        assertFalse(File(directory, "archive.bin.part").exists())
    }

    @Test
    fun `a server that ignores Range restarts the download`() = runBlocking {
        val body = "hello world".toByteArray()
        val destination = File(directory, "archive.bin")
        File(directory, "archive.bin.part").writeBytes(body.copyOfRange(0, 3))
        val seenRange = mutableListOf("")
        val downloader = SandboxDownloader { url ->
            FakeConnection(url) {
                seenRange.add(it.getRequestProperty("Range") ?: "")
                Response(200, body)
            }
        }

        downloader.download(
            DownloadRequest(
                sources = listOf("https://mirror.example/archive.bin"),
                destination = destination,
                expectedBytes = body.size.toLong(),
            ),
        )

        assertEquals(listOf("", "bytes=3-"), seenRange)
        assertArrayEquals(body, destination.readBytes())
    }

    @Test
    fun `a truncated response is retried and resumes from the saved partial`() = runBlocking {
        val body = "abcdefghij".toByteArray()
        val destination = File(directory, "archive.bin")
        val ranges = mutableListOf<String>()
        val downloader = SandboxDownloader { url ->
            FakeConnection(url) { request ->
                val range = request.getRequestProperty("Range")
                ranges.add(range ?: "")
                if (range == null) {
                    // Claim 10 bytes but the stream ends after 4.
                    Response(200, body.copyOfRange(0, 4), headers = mapOf("Content-Length" to "10"))
                } else {
                    val offset = range.removePrefix("bytes=").removeSuffix("-").toInt()
                    Response(
                        code = 206,
                        body = body.copyOfRange(offset, body.size),
                        headers = mapOf(
                            "Content-Range" to "bytes $offset-${body.size - 1}/${body.size}",
                            "Content-Length" to (body.size - offset).toString(),
                        ),
                    )
                }
            }
        }

        downloader.download(
            DownloadRequest(
                sources = listOf("https://mirror.example/archive.bin"),
                destination = destination,
                expectedBytes = body.size.toLong(),
                retryDelayMillis = { 0 },
            ),
        )

        assertEquals(listOf("", "bytes=4-"), ranges)
        assertArrayEquals(body, destination.readBytes())
    }

    @Test
    fun `an already verified destination is reused without a request`() = runBlocking {
        val body = "cached".toByteArray()
        val destination = File(directory, "archive.bin").apply { writeBytes(body) }
        var connections = 0
        val downloader = SandboxDownloader { url ->
            connections++
            FakeConnection(url) { Response(200, body) }
        }

        val result = downloader.download(
            DownloadRequest(
                sources = listOf("https://mirror.example/archive.bin"),
                destination = destination,
                expectedBytes = body.size.toLong(),
                expectedSha256 = sha256(body),
            ),
        )

        assertEquals(0, connections)
        assertEquals(body.size.toLong(), result.bytes)
        assertArrayEquals(body, destination.readBytes())
    }

    @Test
    fun `an already verified partial is published without a request`() = runBlocking {
        val body = "complete".toByteArray()
        val destination = File(directory, "archive.bin")
        File(directory, "archive.bin.part").writeBytes(body)
        var connections = 0
        val downloader = SandboxDownloader { url ->
            connections++
            FakeConnection(url) { Response(200, body) }
        }

        val result = downloader.download(
            DownloadRequest(
                sources = listOf("https://mirror.example/archive.bin"),
                destination = destination,
                expectedBytes = body.size.toLong(),
                expectedSha256 = sha256(body),
            ),
        )

        assertEquals(0, connections)
        assertEquals(body.size.toLong(), result.bytes)
        assertArrayEquals(body, destination.readBytes())
        assertFalse(File(directory, "archive.bin.part").exists())
    }

    @Test
    fun `cancelling a blocked stream disconnects the connection`() = runBlocking {
        val destination = File(directory, "archive.bin")
        val connection = FakeConnection(URL("https://mirror.example/archive.bin")) {
            Response(200, ByteArray(0), blockingStream = true)
        }
        val downloader = SandboxDownloader { connection }
        val job = GlobalScope.launch(Dispatchers.IO) {
            downloader.download(
                DownloadRequest(
                    sources = listOf("https://mirror.example/archive.bin"),
                    destination = destination,
                ),
            )
        }
        delay(100)
        job.cancelAndJoin()

        assertTrue("Cancelling must disconnect the active connection", connection.disconnected)
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private data class Response(
        val code: Int,
        val body: ByteArray,
        val headers: Map<String, String> = emptyMap(),
        val blockingStream: Boolean = false,
    )

    private class FakeConnection(
        url: URL,
        private val respond: (FakeConnection) -> Response,
    ) : HttpURLConnection(url) {
        var disconnected = false
        private var response: Response? = null
        private var activeStream: InputStream? = null
        private val requestHeaders = mutableMapOf<String, String>()

        override fun connect() = Unit

        override fun disconnect() {
            disconnected = true
            activeStream?.close()
        }

        override fun usingProxy(): Boolean = false

        override fun setRequestProperty(key: String, value: String) {
            requestHeaders[key] = value
        }

        override fun getRequestProperty(key: String): String? = requestHeaders[key]

        override fun getResponseCode(): Int = response().code

        override fun getResponseMessage(): String = ""

        override fun getHeaderField(name: String?): String? = response().headers[name]

        override fun getContentLengthLong(): Long =
            response().headers["Content-Length"]?.toLongOrNull() ?: -1L

        override fun getInputStream(): InputStream {
            val current = response()
            return if (current.blockingStream) BlockingInputStream().also { activeStream = it }
            else ByteArrayInputStream(current.body)
        }

        private fun response(): Response = response ?: respond(this).also { response = it }
    }

    private class BlockingInputStream : InputStream() {
        @Volatile
        private var closed = false

        override fun read(): Int {
            while (!closed) {
                try {
                    Thread.sleep(10)
                } catch (_: InterruptedException) {
                    break
                }
            }
            return -1
        }

        override fun close() {
            closed = true
        }
    }
}
