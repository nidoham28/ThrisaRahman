package com.naira.assistant.core.sound

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.naira.assistant.core.notify.MediaNotificationController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/**
 * A single, app-wide audio playback session for the YouTube tools.
 *
 * It owns at most one [ExoPlayer], so "play a second track" replaces the first
 * instead of layering audio on top of it. Media3's notification manager and the
 * in-app controls both use this same player.
 *
 * All player access is applied on the main thread, as required by Media3.
 */
object AppMediaPlayer {

    private const val TAG = "AppMediaPlayer"

    /** Maximum time to wait for playback to begin before reporting a failure. */
    private const val PREPARE_TIMEOUT_MS = 12_000L

    /** How far the ±10 s buttons jump. */
    const val SKIP_STEP_MS = 10_000L

    /** How often the notification/UI position is refreshed while loaded. */
    private const val POSITION_TICK_MS = 1_000L

    private val mainHandler = Handler(Looper.getMainLooper())

    /** Immutable description of the track currently loaded, for status reporting. */
    data class NowPlaying(
        val title: String?,
        val channel: String?,
        val url: String?,
        val videoId: String?,
        /** Thumbnail URL, published to the media session as album art. */
        val thumbnailUrl: String? = null,
    )

    /**
     * Everything a control surface needs to render itself.
     *
     * [isActive] distinguishes "a track is loaded" from "playing right now", so a
     * paused track can still show its title and a resume button.
     */
    data class PlaybackState(
        val isActive: Boolean = false,
        val isPlaying: Boolean = false,
        val title: String? = null,
        val channel: String? = null,
        val videoId: String? = null,
        val positionMs: Long = 0L,
        val durationMs: Long = 0L,
    ) {
        /** Progress as a 0..1 fraction, or 0 when the duration is unknown. */
        val progress: Float
            get() = if (durationMs > 0L) {
                (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
    }

    private val _state = MutableStateFlow(PlaybackState())

    /** Observable playback state; collected by the notification and the UI. */
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    @Volatile
    private var player: ExoPlayer? = null

    @Volatile
    private var nowPlaying: NowPlaying? = null

    private var appContext: Context? = null
    private var isPreparing = false
    private var publishedTrack: NowPlaying? = null
    private var publishedDurationMs: Long = -1L

    /** Publishes position updates while a track is loaded, including while paused. */
    private val positionTicker = object : Runnable {
        override fun run() {
            publishState(updateSession = false)
            if (player != null) mainHandler.postDelayed(this, POSITION_TICK_MS)
        }
    }

    /** Snapshot of what is loaded right now, or null when nothing is loaded. */
    fun current(): NowPlaying? = nowPlaying

    /** True when a track is loaded and actively producing sound. */
    fun isPlaying(): Boolean = _state.value.isPlaying

    /** The live Media3 player used by [MediaNotificationController]. Main thread only. */
    internal fun notificationPlayer(): ExoPlayer? = player

    /** Captures the application context before any playback can be requested. */
    fun initialize(context: Context) {
        appContext = context.applicationContext
    }

    /** Stops playback and releases the player and its media session. */
    fun stop() {
        mainHandler.post { releasePlayer() }
    }

    /** Pauses a loaded track, keeping the decoder so [resume] is instant. */
    fun pause() {
        mainHandler.post {
            val active = player ?: return@post
            if (!active.isPlaying) return@post
            runCatching { active.pause() }
                .onFailure { Log.w(TAG, "pause failed", it) }
        }
    }

    /** Resumes a paused track. No-op when nothing is loaded. */
    fun resume() {
        mainHandler.post {
            val active = player ?: return@post
            if (active.playbackState == Player.STATE_ENDED) active.seekTo(0L)
            runCatching { active.play() }
                .onFailure { Log.w(TAG, "resume failed", it) }
        }
    }

    /** Toggles play/pause and reports the requested resulting state. */
    fun togglePlayPause(): Boolean {
        if (!_state.value.isActive) return false
        return if (_state.value.isPlaying) {
            pause()
            false
        } else {
            resume()
            true
        }
    }

    /** Jumps [deltaMs] relative to the current position, clamped to the track. */
    fun seekBy(deltaMs: Long) {
        mainHandler.post {
            val active = player ?: return@post
            val duration = durationOf(active)
            val target = (active.currentPosition + deltaMs).coerceAtLeast(0L)
                .let { if (duration > 0L) it.coerceAtMost(duration) else it }
            runCatching { active.seekTo(target) }
                .onFailure { Log.w(TAG, "seekTo($target) failed", it) }
        }
    }

    /** Seeks to an absolute position, clamped to the track duration. */
    fun seekTo(positionMs: Long) {
        mainHandler.post {
            val active = player ?: return@post
            val duration = durationOf(active)
            val target = positionMs.coerceAtLeast(0L)
                .let { if (duration > 0L) it.coerceAtMost(duration) else it }
            runCatching { active.seekTo(target) }
                .onFailure { Log.w(TAG, "seekTo($target) failed", it) }
        }
    }

    /** Re-reads the player and publishes a fresh snapshot to observers. */
    fun refresh() {
        mainHandler.post { publishState() }
    }

    /** Publishes track metadata and playback state to Android's system media UI. */
    private fun syncSession() {
        val context = appContext ?: return
        val active = player
        val track = nowPlaying
        if (active == null || track == null) {
            MediaSessionController.release()
            publishedTrack = null
            publishedDurationMs = -1L
            return
        }

        val duration = durationOf(active)
        if (track != publishedTrack || duration != publishedDurationMs) {
            MediaSessionController.publishMetadata(context, track, duration)
            publishedTrack = track
            publishedDurationMs = duration
        }
        MediaSessionController.publishPlaybackState(
            context = context,
            isPlaying = active.isPlaying,
            positionMs = active.currentPosition.coerceAtLeast(0L),
        )
    }

    /** Builds a safe public snapshot from the live player. Main thread only. */
    private fun publishState(updateSession: Boolean = true) {
        val active = player
        if (active == null) {
            _state.value = PlaybackState()
            if (updateSession) syncSession()
            return
        }

        _state.value = PlaybackState(
            isActive = true,
            isPlaying = active.isPlaying,
            title = nowPlaying?.title,
            channel = nowPlaying?.channel,
            videoId = nowPlaying?.videoId,
            positionMs = active.currentPosition.coerceAtLeast(0L),
            durationMs = durationOf(active),
        )
        if (updateSession) syncSession()
    }

    private fun durationOf(active: ExoPlayer): Long =
        active.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L

    /** Clears the player and the track bookkeeping. Main thread only. */
    private fun releasePlayer() {
        mainHandler.removeCallbacks(positionTicker)
        isPreparing = false
        nowPlaying = null
        _state.value = PlaybackState()
        val current = player
        if (current != null) {
            MediaNotificationController.detachPlayer(current)
            player = null
            current.removeListener(playerListener)
            runCatching { current.release() }
                .onFailure { Log.w(TAG, "player release failed", it) }
        }
        syncSession()
    }

    /**
     * Streams [url] and returns once playback has actually started, or false when
     * it could not be started (network error, unsupported codec, timeout).
     */
    suspend fun play(url: String, track: NowPlaying): Boolean =
        withContext(Dispatchers.Main.immediate) {
            releasePlayer()

            val context = appContext ?: return@withContext false
            val created = runCatching {
                ExoPlayer.Builder(context)
                    .setAudioAttributes(
                        androidx.media3.common.AudioAttributes.Builder()
                            .setUsage(C.USAGE_MEDIA)
                            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                            .build(),
                        true,
                    )
                    .setHandleAudioBecomingNoisy(true)
                    .setSeekBackIncrementMs(SKIP_STEP_MS)
                    .setSeekForwardIncrementMs(SKIP_STEP_MS)
                    .build()
            }.getOrElse { error ->
                Log.w(TAG, "Unable to create the media player", error)
                return@withContext false
            }

            player = created
            nowPlaying = track
            isPreparing = true
            created.addListener(playerListener)
            publishState()

            val started = try {
                created.setMediaItem(
                    MediaItem.Builder()
                        .setUri(Uri.parse(url))
                        .setMediaMetadata(
                            androidx.media3.common.MediaMetadata.Builder()
                                .setTitle(track.title)
                                .setArtist(track.channel)
                                .setArtworkUri(track.thumbnailUrl?.let(Uri::parse))
                                .build(),
                        )
                        .build(),
                )
                created.prepare()
                created.play()
                awaitPlaybackStarted(created)
            } catch (cancellation: CancellationException) {
                releasePlayer()
                throw cancellation
            } catch (error: Exception) {
                Log.w(TAG, "Unable to load the stream", error)
                false
            }

            if (!started) {
                releasePlayer()
                return@withContext false
            }

            startTicker()
            publishState()
            true
        }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            publishState()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            when {
                playbackState == Player.STATE_ENDED -> releasePlayer()
                playbackState == Player.STATE_READY -> {
                    isPreparing = false
                    publishState()
                }
                playbackState == Player.STATE_IDLE && !isPreparing && nowPlaying != null ->
                    releasePlayer()
                else -> publishState()
            }
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            publishState()
        }

        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            Log.w(TAG, "Playback error", error)
            mainHandler.post { releasePlayer() }
        }
    }

    /** Waits for actual playback to begin, or fails after the startup timeout. */
    private suspend fun awaitPlaybackStarted(created: ExoPlayer): Boolean =
        suspendCancellableCoroutine { continuation ->
            var settled = false
            lateinit var listener: Player.Listener
            lateinit var timeout: Runnable

            fun complete(value: Boolean) {
                if (settled) return
                settled = true
                mainHandler.removeCallbacks(timeout)
                created.removeListener(listener)
                if (continuation.isActive) continuation.resume(value)
            }

            timeout = Runnable { complete(false) }
            listener = object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    if (isPlaying) complete(true)
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED) complete(false)
                }

                override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                    complete(false)
                }
            }

            created.addListener(listener)
            continuation.invokeOnCancellation {
                mainHandler.post { complete(false) }
            }
            if (created.isPlaying) {
                complete(true)
            } else {
                mainHandler.postDelayed(timeout, PREPARE_TIMEOUT_MS)
            }
        }

    private fun startTicker() {
        mainHandler.removeCallbacks(positionTicker)
        mainHandler.postDelayed(positionTicker, POSITION_TICK_MS)
    }
}
