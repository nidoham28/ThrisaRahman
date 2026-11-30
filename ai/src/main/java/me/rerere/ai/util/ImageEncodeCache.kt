package me.rerere.ai.util

import android.util.Log
import java.io.File
import java.security.MessageDigest

private const val TAG = "ImageEncodeCache"

/**
 * Disk cache of images compressed (JPEG bytes) before being sent to the model.
 *
 * Historical images are rebuilt into the request body on every round and after every tool call; without a cache,
 * each time would require a full-size decode followed by JPEG encoding.
 * The key includes the original image path, modification time, size, and compression parameters, so the key changes
 * automatically when the original image changes; old entries are evicted by least recent use.
 * The cache directory is initialized by [me.rerere.ai.provider.ProviderManager]; when it is not initialized (for
 * example in unit tests) nothing is cached.
 */
object ImageEncodeCache {
    // Bump when the compression logic changes so old cache entries are invalidated
    private const val VERSION = 1
    private const val MAX_TOTAL_BYTES = 256L * 1024 * 1024

    @Volatile
    private var dir: File? = null

    fun init(cacheDir: File) {
        dir = cacheDir.resolve("encoded_images")
    }

    internal fun get(key: String): File? {
        val file = fileOf(key) ?: return null
        if (!file.isFile || file.length() == 0L) return null
        file.setLastModified(System.currentTimeMillis())
        return file
    }

    internal fun put(key: String, bytes: ByteArray) {
        val target = fileOf(key) ?: return
        runCatching {
            val parent = target.parentFile ?: return
            parent.mkdirs()
            // Write to a temp file first and then rename, so concurrent requests never read a half-written cache file
            val temp = File.createTempFile("tmp_", ".part", parent)
            try {
                temp.writeBytes(bytes)
                if (!temp.renameTo(target)) {
                    target.delete()
                    check(temp.renameTo(target)) { "Failed to move cache file to $target" }
                }
            } finally {
                temp.delete()
            }
            trim(parent)
        }.onFailure {
            Log.w(TAG, "Failed to write encoded image cache", it)
        }
    }

    private fun fileOf(key: String): File? {
        val dir = dir ?: return null
        return dir.resolve("${sha256("$VERSION|$key")}.jpg")
    }

    @Synchronized
    private fun trim(dir: File) {
        val files = dir.listFiles()?.filter { it.isFile && it.extension == "jpg" } ?: return
        var total = files.sumOf { it.length() }
        if (total <= MAX_TOTAL_BYTES) return
        for (file in files.sortedBy { it.lastModified() }) {
            if (total <= MAX_TOTAL_BYTES) break
            val size = file.length()
            if (file.delete()) total -= size
        }
    }

    private fun sha256(input: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray())
            .joinToString("") { "%02x".format(it) }
}
