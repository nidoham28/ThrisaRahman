package com.naira.assistant.core.sound

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.naira.assistant.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.net.HttpURLConnection
import java.net.URL

/**
 * Owns the [MediaSession] that makes Naira look like a media app to Android.
 *
 * A session is what upgrades the playback notification from a plain card into
 * the system media notification: the media icon in the shade, lock-screen and
 * quick-settings controls, Bluetooth/car transport buttons, and — crucially —
 * a progress bar that Android animates itself from
 * `PlaybackState.Builder` state + position + speed.
 *
 * That animation is why this class does not push a position every second: one
 * `setState` with speed 1.0 tells the platform the playhead advances on its own
 * until the next update, so the UI stays smooth with a single binder call per
 * real state change.
 *
 * Every transport callback funnels into [AppMediaPlayer], so the notification,
 * the lock screen, a headset button and the AI tools all drive one player.
 */
object MediaSessionController {

    private const val TAG = "MediaSession"

    /** Longest artwork edge worth publishing; the shade renders it far smaller. */
    private const val MAX_ART_DIMEN = 512

    private const val ART_TIMEOUT_MS = 8_000

    private val mainHandler = Handler(Looper.getMainLooper())
    private val artScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var session: MediaSession? = null

    /** Cache keyed by thumbnail URL: re-downloading art for the same track is pointless. */
    private var artCacheKey: String? = null
    private var artCache: Bitmap? = null

    /** The artwork URL currently being downloaded, to avoid duplicate requests. */
    private var pendingArtUrl: String? = null

    /** The live session token for `Notification.MediaStyle`, or null. */
    val token: MediaSession.Token? get() = session?.sessionToken

    /** Cached thumbnail for Media3's notification adapter. Main thread only. */
    fun cachedArtwork(artUrl: String?): Bitmap? =
        artUrl?.takeIf { it == artCacheKey }?.let { artCache }

    /** Creates the session on first use. Safe to call repeatedly. Main thread only. */
    fun ensureSession(context: Context): MediaSession? {
        session?.let { return it }
        val appContext = context.applicationContext
        val created = runCatching {
            MediaSession(appContext, "NairaPlayback").apply {
                setSessionActivity(openAppIntent(appContext))
                setCallback(callback, mainHandler)
                setActive(true)
            }
        }.onFailure {
            Log.w(TAG, "Unable to create the media session", it)
        }.getOrNull()

        session = created
        return created
    }

    /** Releases the session and stops advertising an active player. */
    fun release() {
        session?.let { active ->
            runCatching { active.setActive(false) }
            runCatching { active.release() }
        }
        session = null
        artCacheKey = null
        artCache = null
        pendingArtUrl = null
    }

    private fun openAppIntent(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context,
            OPEN_APP_REQUEST_CODE,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private const val OPEN_APP_REQUEST_CODE = 4_510

    /**
     * Publishes the current track so the system shows its title, artist, length
     * and artwork.
     *
     * Artwork is fetched off the main thread and pushed in a second `setMetadata`
     * call, so a slow image download never delays the notification appearing.
     */
    fun publishMetadata(
        context: Context,
        track: AppMediaPlayer.NowPlaying,
        durationMs: Long,
    ) {
        val active = ensureSession(context) ?: return
        val artUrl = track.thumbnailUrl

        val builder = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, track.title.orEmpty())
            .putString(MediaMetadata.METADATA_KEY_ARTIST, track.channel.orEmpty())
            .putString(MediaMetadata.METADATA_KEY_ALBUM, "YouTube")
            .putLong(MediaMetadata.METADATA_KEY_DURATION, durationMs.coerceAtLeast(0L))

        // Reuse the decoded art for the same track instead of re-downloading it.
        val cached = if (artUrl != null && artCacheKey == artUrl) artCache else null
        cached?.let { builder.putBitmap(MediaMetadata.METADATA_KEY_ART, it) }
        artUrl?.let { builder.putString(MediaMetadata.METADATA_KEY_ART_URI, it) }

        runCatching { active.setMetadata(builder.build()) }
            .onFailure { Log.w(TAG, "Unable to publish metadata", it) }

        if (artUrl != null && cached == null && artUrl != pendingArtUrl) {
            pendingArtUrl = artUrl
            artScope.launch { loadArt(active, artUrl, builder) }
        }
    }

    /**
     * Publishes playback state.
     *
     * [speed] is 1.0 while playing and 0.0 while paused/stopped, which is the
     * signal the platform uses to advance the notification's scrubber by itself.
     * That is why position updates are only needed when the value actually
     * jumps (seek, pause, resume) rather than once per second.
     */
    fun publishPlaybackState(
        context: Context,
        isPlaying: Boolean,
        positionMs: Long,
        speed: Float = if (isPlaying) 1f else 0f,
    ) {
        val active = ensureSession(context) ?: return
        val state = if (isPlaying) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED
        val actions = PlaybackState.ACTION_PLAY or
                PlaybackState.ACTION_PAUSE or
                PlaybackState.ACTION_PLAY_PAUSE or
                PlaybackState.ACTION_STOP or
                PlaybackState.ACTION_REWIND or
                PlaybackState.ACTION_FAST_FORWARD or
                PlaybackState.ACTION_SEEK_TO

        val playbackState = PlaybackState.Builder()
            .setActions(actions)
            .setState(state, positionMs.coerceAtLeast(0L), speed)
            .build()

        runCatching { active.setPlaybackState(playbackState) }
            .onFailure { Log.w(TAG, "Unable to publish playback state", it) }
    }

    /**
     * Downloads and publishes the album art.
     *
     * The bitmap is capped at [MAX_ART_DIMEN] because the media notification
     * renders artwork as a thumbnail, and a full-size frame would waste several
     * megabytes of heap plus a large binder transaction.
     */
    private fun loadArt(active: MediaSession, artUrl: String, builder: MediaMetadata.Builder) {
        val bitmap = runCatching {
            val connection = (URL(artUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = ART_TIMEOUT_MS
                readTimeout = ART_TIMEOUT_MS
                instanceFollowRedirects = true
            }
            try {
                connection.inputStream.use { stream -> decodeCapped(stream.readBytes()) }
            } finally {
                connection.disconnect()
            }
        }.getOrNull()

        mainHandler.post {
            if (session !== active || pendingArtUrl != artUrl) return@post
            pendingArtUrl = null
            if (bitmap == null) return@post

            artCacheKey = artUrl
            artCache = bitmap
            builder.putBitmap(MediaMetadata.METADATA_KEY_ART, bitmap)
            runCatching { active.setMetadata(builder.build()) }
                .onFailure { Log.w(TAG, "Unable to publish album art", it) }
        }
    }

    /** Decodes [bytes] and shrinks it to [MAX_ART_DIMEN] on the long edge. */
    private fun decodeCapped(bytes: ByteArray): Bitmap? {
        // First pass reads only the bounds so a huge image is never fully decoded.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sampleSize * 2) >= MAX_ART_DIMEN) {
            sampleSize *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    /**
     * Routes system transport controls (notification buttons, lock screen,
     * headset, Bluetooth, Android Auto) into [AppMediaPlayer].
     */
    private val callback = object : MediaSession.Callback() {
        override fun onPlay() = AppMediaPlayer.resume()

        override fun onPause() = AppMediaPlayer.pause()

        override fun onStop() = AppMediaPlayer.stop()

        override fun onRewind() = AppMediaPlayer.seekBy(-AppMediaPlayer.SKIP_STEP_MS)

        override fun onFastForward() = AppMediaPlayer.seekBy(AppMediaPlayer.SKIP_STEP_MS)

        override fun onSeekTo(pos: Long) = AppMediaPlayer.seekTo(pos)
    }
}
