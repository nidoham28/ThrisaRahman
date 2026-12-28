package com.naira.assistant.sandbox.download

import java.io.FilterInputStream
import java.io.InputStream
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.ensureActive

/** Checks coroutine cancellation before and after every read, so a cancelled download stops promptly. */
internal class CancellationInputStream(input: InputStream, private val context: CoroutineContext) : FilterInputStream(input) {
    override fun read(): Int {
        context.ensureActive()
        return `in`.read().also { context.ensureActive() }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        context.ensureActive()
        return `in`.read(buffer, offset, length).also { context.ensureActive() }
    }

    override fun skip(count: Long): Long {
        context.ensureActive()
        return `in`.skip(count).also { context.ensureActive() }
    }
}
