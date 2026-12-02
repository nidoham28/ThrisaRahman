package com.naira.assistant.core.notify

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.naira.assistant.MainActivity
import com.naira.assistant.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger

/**
 * The one place that shows the user a short result message, on whichever surface is visible.
 *
 * Two delivery channels serve different states of the app:
 *
 *  - **Toast** while a Naira screen is visible. It is immediate and needs no permission,
 *    which is what the user expects right after asking something inside the app.
 *  - **Notification** while Naira has no visible screen. A hidden app cannot rely on a toast
 *    being seen, so the tray is the channel that survives the app being in the background.
 *
 * [Delivery.AUTO] implements that choice; a caller that already knows which surface the user
 * is looking at can pin one with [Delivery.TOAST] or [Delivery.NOTIFICATION].
 *
 * Posting is safe from any thread and several features can share this object: toasts are
 * posted on the main thread, and only a bounded number of result notifications stay in the
 * tray, so repeated messages cannot flood the user.
 */
object AssistantNotifier {

    /** Result notifications are informational, so they share one secondary channel. */
    const val CHANNEL_ID = "naira_result_updates"

    private const val CHANNEL_NAME = "Naira results"
    private const val CHANNEL_DESCRIPTION =
        "Result messages Naira posts while the app is in the background."

    /** Ids stay in the secondary range so they never collide with the voice-service notification. */
    private const val FIRST_NOTIFICATION_ID = 4_400
    private const val MAX_NOTIFICATION_ID = 4_430
    private const val MAX_VISIBLE_NOTIFICATIONS = 8
    private const val NOTIFICATION_REQUEST_CODE = 4_431

    /**
     * Android 12+ shows at most two lines and drops the rest, so a toast message is clipped
     * here rather than silently cut mid-word by the platform.
     */
    private const val TOAST_MAX_CHARS = 120
    private const val NOTIFICATION_MAX_CHARS = 700
    private const val MAX_TITLE_CHARS = 60

    private val nextNotificationId = AtomicInteger(FIRST_NOTIFICATION_ID)

    private const val TAG = "AssistantNotifier"

    /** Which surface a message is shown on. */
    enum class Delivery {
        /** Toast when a screen is visible, notification otherwise. */
        AUTO,

        /** Always a toast; use when the caller knows the UI is on screen. */
        TOAST,

        /** Always a tray notification; use for results produced in the background. */
        NOTIFICATION,
    }

    /** The surface a message was actually handed to. */
    enum class Surface { TOAST, NOTIFICATION }

    /** What happened, so a caller can report the truth instead of assuming a message appeared. */
    data class Outcome(
        val surface: Surface,
        val shown: Boolean,
        val reason: String? = null,
    )

    /**
     * Resolves [delivery] against the current app visibility.
     *
     * Side-effect free, so the choice can be asserted without a device.
     */
    fun resolveSurface(delivery: Delivery, isAppForeground: Boolean): Surface = when (delivery) {
        Delivery.TOAST -> Surface.TOAST
        Delivery.NOTIFICATION -> Surface.NOTIFICATION
        Delivery.AUTO -> if (isAppForeground) Surface.TOAST else Surface.NOTIFICATION
    }

    /**
     * Shortens a message for the target surface without ever producing an empty result.
     *
     * The input is untrusted (it can come straight from the model), so control characters and
     * runs of whitespace are collapsed before length is measured.
     */
    fun sanitizeMessage(message: String, surface: Surface): String {
        val flat = message
            .replace(Regex("[\\p{Cntrl}&&[^\\n\\t]]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        val limit = when (surface) {
            Surface.TOAST -> TOAST_MAX_CHARS
            Surface.NOTIFICATION -> NOTIFICATION_MAX_CHARS
        }
        if (flat.length <= limit) return flat

        // Prefer a word boundary so the cut does not land in the middle of a word.
        // A single code unit can split a surrogate pair (emoji), so that char is dropped.
        val clipped = flat.take(limit).let { candidate ->
            if (candidate.isNotEmpty() && candidate.last().isHighSurrogate()) {
                candidate.dropLast(1)
            } else {
                candidate
            }
        }
        val lastSpace = clipped.lastIndexOf(' ')
        val body = if (lastSpace > limit / 2) clipped.take(lastSpace) else clipped
        return body.trimEnd().trimEnd(',', ';', ':', '-').trimEnd() + "…"
    }

    /**
     * Shows [message] using [delivery] and reports what really happened.
     *
     * A missing capability is reported rather than thrown: a tool result must still be
     * returnable to the model when the user has not granted notifications.
     */
    suspend fun notify(
        context: Context,
        message: String,
        delivery: Delivery = Delivery.AUTO,
        title: String = "Naira",
        isAppForeground: Boolean = AppVisibilityTracker.isForeground,
    ): Outcome {
        val surface = resolveSurface(delivery, isAppForeground)
        val text = sanitizeMessage(message, surface)
        if (text.isBlank()) {
            return Outcome(surface, shown = false, reason = "The message was empty.")
        }

        return when (surface) {
            Surface.TOAST -> showToast(context, text)
            Surface.NOTIFICATION -> showNotification(context, title, text)
        }
    }

    /** Clears the result notifications this object posted, leaving other Naira notifications alone. */
    fun clearResultNotifications(context: Context) {
        val manager = NotificationManagerCompat.from(context.applicationContext)
        runCatching {
            for (id in FIRST_NOTIFICATION_ID..MAX_NOTIFICATION_ID) manager.cancel(id)
        }
    }

    // ------------------------------------------------------------------
    // Toast
    // ------------------------------------------------------------------

    private suspend fun showToast(context: Context, text: String): Outcome {
        val appContext = context.applicationContext
        return try {
            withContext(Dispatchers.Main) {
                Toast.makeText(appContext, text, Toast.LENGTH_LONG).show()
            }
            Outcome(Surface.TOAST, shown = true)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            // No main looper or a platform rejection: a notification still reaches the user,
            // so fall back instead of losing the message.
            Log.w(TAG, "Toast delivery failed; falling back to a notification.", error)
            showNotification(appContext, "Naira", text)
        }
    }

    // ------------------------------------------------------------------
    // Notification
    // ------------------------------------------------------------------

    private suspend fun showNotification(context: Context, title: String, text: String): Outcome {
        val appContext = context.applicationContext
        val manager = NotificationManagerCompat.from(appContext)
        notificationBlocker(appContext, manager)?.let { blocker ->
            Log.i(TAG, "Result notification skipped: $blocker")
            return Outcome(Surface.NOTIFICATION, shown = false, reason = blocker)
        }

        return try {
            ensureChannel(appContext)
            withContext(Dispatchers.IO) {
                manager.notify(
                    nextAvailableNotificationId(manager),
                    buildNotification(appContext, title, text),
                )
            }
            Outcome(Surface.NOTIFICATION, shown = true)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w(TAG, "Result notification failed.", error)
            Outcome(
                Surface.NOTIFICATION,
                shown = false,
                reason = error.message?.takeIf(String::isNotBlank)
                    ?: "The notification could not be posted.",
            )
        }
    }

    /**
     * Returns a user-facing reason when nothing can be posted, or null when a notification
     * will be shown.
     *
     * Both checks matter: the runtime permission controls whether the app may notify at all,
     * and the channel importance controls whether it still shows after the user muted it.
     */
    private fun notificationBlocker(context: Context, manager: NotificationManagerCompat): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return "Notification permission is not granted. Enable it in Settings → Permissions."
        }
        if (!manager.areNotificationsEnabled()) {
            return "Notifications are turned off for Naira in Android settings."
        }
        val channelImportance = context
            .getSystemService(NotificationManager::class.java)
            ?.getNotificationChannel(CHANNEL_ID)
            ?.importance
        if (channelImportance == NotificationManager.IMPORTANCE_NONE) {
            return "The '$CHANNEL_NAME' notification channel is turned off in Android settings."
        }
        return null
    }

    private fun ensureChannel(context: Context) {
        // Channels exist from API 26, which is this app's minSdk, so creation is unconditional.
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            CHANNEL_NAME,
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = CHANNEL_DESCRIPTION
            setShowBadge(true)
            enableVibration(true)
        }
        manager.createNotificationChannel(channel)
    }

    /**
     * Rotates inside the reserved id range so consecutive results stack instead of
     * overwriting each other, while the tray still stays bounded.
     */
    private fun nextAvailableNotificationId(manager: NotificationManagerCompat): Int {
        val candidate = nextNotificationId.getAndUpdate { current ->
            if (current >= MAX_NOTIFICATION_ID) FIRST_NOTIFICATION_ID else current + 1
        }
        // Once the whole window is in use, the oldest card is replaced by the newest result.
        if (candidate == FIRST_NOTIFICATION_ID) {
            runCatching { manager.cancel(candidate + MAX_VISIBLE_NOTIFICATIONS - 1) }
        }
        return candidate
    }

    private fun buildNotification(context: Context, title: String, text: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_REQUEST_CODE,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_assistant)
            .setContentTitle(title.take(MAX_TITLE_CHARS))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            // Result text can quote private data, so it stays hidden on the lock screen.
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(openAppIntent)
            .setAutoCancel(true)
            .build()
    }
}
