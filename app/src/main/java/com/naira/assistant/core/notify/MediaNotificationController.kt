package com.naira.assistant.core.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.ui.PlayerNotificationManager
import com.naira.assistant.MainActivity
import com.naira.assistant.R
import com.naira.assistant.core.sound.AppMediaPlayer
import com.naira.assistant.core.sound.MediaSessionController

/**
 * Presents the active audio player using Media3's standard media notification UI.
 *
 * The manager is attached to the same Media3 player as the in-app controls and
 * Android media session, so its actions and progress always reflect live state.
 */
object MediaNotificationController {

    private const val TAG = "MediaNotification"
    const val CHANNEL_ID = "naira_media_playback"

    private const val CHANNEL_NAME = "Naira playback"
    private const val CHANNEL_DESCRIPTION = "Playback controls for audio Naira is playing."
    private const val NOTIFICATION_ID = 4_500
    private const val OPEN_APP_REQUEST_CODE = 4_501
    private const val MAX_TITLE_CHARS = 60

    private var notificationManager: PlayerNotificationManager? = null
    private var attachedPlayer: Player? = null
    private var lastArtworkUrl: String? = null
    private var artworkAvailable = false

    /** Attaches Media3's notification to the active player, or removes it when unavailable. */
    fun sync(context: Context) {
        val appContext = context.applicationContext
        val state = AppMediaPlayer.state.value
        val player = AppMediaPlayer.notificationPlayer()
        val sessionToken = MediaSessionController.token

        if (!state.isActive || player == null || sessionToken == null || !canNotify(appContext)) {
            notificationManager?.setPlayer(null)
            attachedPlayer = null
            lastArtworkUrl = null
            artworkAvailable = false
            return
        }

        try {
            ensureChannel(appContext)
            val manager = getOrCreateManager(appContext) ?: return
            manager.setMediaSessionToken(sessionToken)
            if (attachedPlayer !== player) {
                manager.setPlayer(player)
                attachedPlayer = player
                lastArtworkUrl = AppMediaPlayer.current()?.thumbnailUrl
                artworkAvailable = MediaSessionController.cachedArtwork(lastArtworkUrl) != null
            }

            val artworkUrl = AppMediaPlayer.current()?.thumbnailUrl
            if (artworkUrl != lastArtworkUrl) {
                lastArtworkUrl = artworkUrl
                artworkAvailable = false
            }
            if (!artworkAvailable && MediaSessionController.cachedArtwork(artworkUrl) != null) {
                artworkAvailable = true
                manager.invalidate()
            }
        } catch (error: SecurityException) {
            Log.w(TAG, "Notification permission is unavailable", error)
            runCatching { notificationManager?.setPlayer(null) }
                .onFailure { Log.w(TAG, "Unable to detach the notification player", it) }
            attachedPlayer = null
            lastArtworkUrl = null
            artworkAvailable = false
        } catch (error: IllegalStateException) {
            Log.w(TAG, "Unable to update the playback notification", error)
        }
    }

    /** Detaches a player before it is released, as required by Media3. Main thread only. */
    internal fun detachPlayer(player: Player) {
        if (attachedPlayer !== player) return
        notificationManager?.setPlayer(null)
        attachedPlayer = null
        lastArtworkUrl = null
        artworkAvailable = false
    }

    /** Removes the notification and forgets the attached player. */
    fun dismiss(context: Context) {
        val player = attachedPlayer
        if (player != null) {
            detachPlayer(player)
        } else {
            notificationManager?.setPlayer(null)
        }
        NotificationManagerCompat.from(context.applicationContext).cancel(NOTIFICATION_ID)
    }

    private fun getOrCreateManager(context: Context): PlayerNotificationManager? {
        notificationManager?.let { return it }

        return runCatching {
            PlayerNotificationManager.Builder(context, NOTIFICATION_ID, CHANNEL_ID)
                .setMediaDescriptionAdapter(descriptionAdapter(context))
                .setNotificationListener(object : PlayerNotificationManager.NotificationListener {
                    override fun onNotificationCancelled(
                        notificationId: Int,
                        dismissedByUser: Boolean,
                    ) {
                        if (dismissedByUser) AppMediaPlayer.stop()
                    }
                })
                .setSmallIconResourceId(R.drawable.ic_stat_assistant)
                .build()
                .apply {
                    setUseChronometer(true)
                    setUseNextAction(false)
                    setUsePreviousAction(false)
                    setUseRewindActionInCompactView(true)
                    setUseFastForwardActionInCompactView(true)
                    setUseStopAction(true)
                    setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                }
                .also { notificationManager = it }
        }.onFailure {
            Log.w(TAG, "Unable to create the Media3 notification manager", it)
        }.getOrNull()
    }

    private fun descriptionAdapter(context: Context) =
        object : PlayerNotificationManager.MediaDescriptionAdapter {
            override fun createCurrentContentIntent(player: Player): PendingIntent =
                openAppIntent(context)

            override fun getCurrentContentTitle(player: Player): CharSequence =
                AppMediaPlayer.current()?.title?.take(MAX_TITLE_CHARS)
                    ?.takeIf { it.isNotBlank() }
                    ?: "Naira audio"

            override fun getCurrentContentText(player: Player): CharSequence? =
                AppMediaPlayer.current()?.channel?.takeIf { it.isNotBlank() }

            override fun getCurrentLargeIcon(
                player: Player,
                callback: PlayerNotificationManager.BitmapCallback,
            ) = MediaSessionController.cachedArtwork(AppMediaPlayer.current()?.thumbnailUrl)
        }

    private fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    private fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = CHANNEL_DESCRIPTION
                setShowBadge(false)
            },
        )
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
}
