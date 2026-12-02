package com.naira.assistant.core.notify

import android.app.Activity
import android.app.Application
import android.os.Bundle
import java.util.concurrent.atomic.AtomicInteger

/**
 * Tracks whether Naira currently has a visible screen.
 *
 * A toast is only reliable while an app activity is visible: with no visible UI the user
 * cannot see it, and the platform also restricts toasts posted from the background. Knowing
 * this lets [AssistantNotifier] pick the channel the user will actually notice.
 *
 * Counting started activities (rather than tracking one "current" activity) is rotation-safe
 * and multi-window-safe: a configuration change or a second window keeps the count above zero
 * only while a screen is really visible.
 */
object AppVisibilityTracker : Application.ActivityLifecycleCallbacks {

    private val startedActivities = AtomicInteger(0)

    /**
     * True while at least one Naira activity is started.
     *
     * Defaults to false before [install] runs: with no tracking installed, a notification is
     * the delivery channel that cannot be silently missed.
     */
    val isForeground: Boolean get() = startedActivities.get() > 0

    /** Registers this tracker for the whole process lifetime. Safe to call once from [Application.onCreate]. */
    fun install(application: Application) {
        application.registerActivityLifecycleCallbacks(this)
    }

    override fun onActivityStarted(activity: Activity) {
        startedActivities.incrementAndGet()
    }

    override fun onActivityStopped(activity: Activity) {
        // A negative count would report a visible screen forever, so it can never go below zero.
        startedActivities.updateAndGet { count -> if (count > 0) count - 1 else 0 }
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

    override fun onActivityResumed(activity: Activity) = Unit

    override fun onActivityPaused(activity: Activity) = Unit

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

    override fun onActivityDestroyed(activity: Activity) = Unit
}
