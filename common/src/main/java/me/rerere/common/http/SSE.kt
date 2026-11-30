package me.rerere.common.http

import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import me.rerere.common.http.sse.newEventSource
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener

/**
 * Represents the various events in an SSE connection
 */
sealed class SseEvent {
    /**
     * The connection opened successfully
     */
    data object Open : SseEvent()

    /**
     * A concrete event was received
     * @param id Event ID
     * @param type Event type
     * @param data Event data
     */
    data class Event(val id: String?, val type: String?, val data: String) : SseEvent()

    /**
     * The connection was closed
     */
    data object Closed : SseEvent()

    /**
     * An error occurred
     * @param throwable The exception information
     * @param response The response at the time of the error (may be null)
     */
    data class Failure(val throwable: Throwable?, val response: Response?) : SseEvent()
}

/**
 * Extension function for creating an SSE (Server-Sent Events) connection from an OkHttpClient
 *
 * Wraps OkHttp's EventSource into a Kotlin Flow, providing a reactive stream of SSE events
 *
 * @param request The HTTP request used to establish the SSE connection
 * @return Flow<SseEvent> A reactive stream containing SSE events
 */
fun OkHttpClient.sseFlow(request: Request): Flow<SseEvent> {
    return callbackFlow {
        // 1. Create the EventSourceListener
        // Listen to the various SSE connection events and convert them into Flow events
        val listener = object : EventSourceListener() {
            override fun onOpen(eventSource: EventSource, response: Response) {
                // Safely send events to the Flow from the callback
                // Triggered when the connection is successfully established
                trySend(SseEvent.Open)
            }

            override fun onEvent(eventSource: EventSource, id: String?, type: String?, data: String) {
                // Triggered when a data event sent by the server is received
                // Wrap the event data and send it to the Flow
                trySend(SseEvent.Event(id, type, data))
            }

            override fun onClosed(eventSource: EventSource) {
                // Triggered when the connection closes normally
                trySend(SseEvent.Closed)
                channel.close() // Close the Flow channel
            }

            override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
                // Triggered when the connection fails
                trySend(SseEvent.Failure(t, response))
                channel.close(t) // Close the Flow channel with the exception
            }
        }

        // 2. Create the EventSource
        // Create an EventSource factory from the current OkHttpClient
        val eventSource = this@sseFlow.newEventSource(request, listener)

        // 3. awaitClose performs cleanup when the Flow is cancelled
        // This block is called when the coroutine collecting the Flow is cancelled
        awaitClose {
            // Close the SSE connection and release resources
            eventSource.cancel()
        }
    }
}
