package com.naira.assistant

import android.app.Application
import android.util.Log
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.naira.assistant.domain.settings.LegacySettingsCleanup
import com.naira.assistant.core.database.settings.SqliteSettingsDatabase
import com.naira.assistant.core.notify.AppVisibilityTracker
import com.naira.assistant.core.notify.MediaNotificationController
import com.naira.assistant.core.sound.AppMediaPlayer
import com.naira.assistant.presentation.main.AssistantViewModel
import com.naira.assistant.core.util.NewPipeExtractorInstance
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import com.naira.assistant.core.service.SupabaseAuthService

class NairaApplication : Application(), ViewModelStoreOwner {

    override val viewModelStore = ViewModelStore()

    private val assistantViewModelFactory = viewModelFactory {
        initializer { AssistantViewModel(this@NairaApplication) }
    }

    fun assistantViewModel(): AssistantViewModel =
        ViewModelProvider(this, assistantViewModelFactory)[AssistantViewModel::class.java]

    /**
     * Process-lifetime scope for fire-and-forget startup work.
     * [SupervisorJob] so one failure can't cancel unrelated init tasks.
     */
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        SupabaseAuthService.initialize(this)
        // Lets the message tools pick toast-vs-notification from real screen visibility.
        AppVisibilityTracker.install(this)
        AppMediaPlayer.initialize(this)
        cleanUpLegacySettings()
        NewPipeExtractorInstance.init(this)
        observePlaybackForNotification()
    }

    /**
     * Keeps the playback notification in step with [AppMediaPlayer].
     *
     * The observer lives at application scope (not in the ViewModel) so the
     * notification still updates — and still disappears when the track ends —
     * after the chat screen is gone. Media3 observes the player directly; this
     * observer attaches it when playback starts and detaches it when it ends.
     */
    private fun observePlaybackForNotification() {
        appScope.launch(Dispatchers.Main.immediate) {
            AppMediaPlayer.state.collect { state ->
                if (state.isActive) {
                    MediaNotificationController.sync(this@NairaApplication)
                } else {
                    MediaNotificationController.dismiss(this@NairaApplication)
                }
            }
        }
    }

    override fun onTerminate() {
        viewModelStore.clear()
        super.onTerminate()
    }

    /**
     * Runs once, off the main thread.
     *
     * This is fire-and-forget: any reader that touches settings between
     * [onCreate] and this completing may briefly observe legacy values.
     * If that's unacceptable, expose a `Deferred<Unit>` and await it at the
     * first read site instead of returning immediately.
     */
    private fun cleanUpLegacySettings() {
        appScope.launch {
            try {
                SqliteSettingsDatabase.migrateAllKnownPreferences(this@NairaApplication)
                LegacySettingsCleanup.clearUnsupportedSettings(this@NairaApplication)
                if (BuildConfig.DEBUG) {
                    Log.d(TAG, "Legacy settings cleanup completed")
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Throwable) {
                Log.e(TAG, "Legacy settings cleanup failed", error)
            }
        }
    }

    private companion object {
        const val TAG = "NairaApplication"
    }
}