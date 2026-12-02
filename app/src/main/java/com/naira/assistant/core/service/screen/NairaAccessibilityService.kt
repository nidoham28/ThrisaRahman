package com.naira.assistant.core.service.screen

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import androidx.core.graphics.scale

/**
 * The app's accessibility service — the engine behind the AI screen-access tools
 * (capture_screen / read_screen_text / perform_screen_action).
 *
 * It is enabled by the user in the system accessibility settings (never at
 * runtime), so app code reaches it through the static [instance] holder:
 * null whenever the service is off, non-null once the system binds it.
 *
 * Three capabilities, all gated on that user grant:
 *  - [takeScreenshot] of the active display (API 30+),
 *  - [readScreenText] from the active window's content tree,
 *  - gestures and global actions ([tap], [swipe], [performGlobal], [typeText]).
 */
class NairaAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "NairaA11y"

        /** Duration of a single tap / long-press stroke, in milliseconds. */
        private const val TAP_DURATION_MS = 50L

        /** Gap between the two strokes of a double-tap. */
        private const val DOUBLE_TAP_GAP_MS = 100L

        /**
         * The live service, or null while accessibility is disabled in system settings.
         *
         * `@Volatile` ensures the read/write barrier is visible to callers on
         * other threads (background coroutines using `isRunning` before
         * calling `instance?.foo()`).
         */
        @Volatile
        var instance: NairaAccessibilityService? = null
            private set

        /**
         * True when the user has enabled the service and the system has bound it.
         *
         * Because `instance` is only assigned in [onServiceConnected], this is
         * false during the short window where the service is enabled in system
         * settings but the system has not re-bound it yet (for example right
         * after the app process was killed or the app was reinstalled).
         * Callers that act on behalf of the user should use [awaitInstance]
         * instead of giving up on that transition.
         */
        val isRunning: Boolean get() = instance != null

        /**
         * How long [awaitInstance] waits for the system to (re)bind the service
         * before reporting that screen access is unavailable.
         */
        private const val BIND_WAIT_TIMEOUT_MS = 2_500L

        /** Poll interval used by [awaitInstance] while waiting for the bind. */
        private const val BIND_WAIT_POLL_MS = 100L

        /** Extra screenshot attempts made when Android rate-limits the request. */
        private const val SCREENSHOT_RETRY_ATTEMPTS = 2

        /** Backoff between rate-limited screenshot attempts, in milliseconds. */
        private const val SCREENSHOT_RETRY_DELAY_MS = 550L

        /** [lastError] value when the platform is too old for screenshot capture. */
        const val ERROR_NOT_SUPPORTED =
            "Screen capture needs Android 11 or newer. Use read_screen_text instead."

        /** [lastError] value when Android's ~1/second screenshot limit was hit. */
        const val ERROR_RATE_LIMITED =
            "Android is rate-limiting screenshots (about one per second). " +
                    "Wait a moment and capture again."

        /** User-facing text for "the toggle is off in Android settings". */
        const val ACCESS_NOT_ENABLED =
            "Screen access is disabled. Ask the user to enable " +
                    "'Naira AI Screen Access' for Naira in Android accessibility settings."

        /** User-facing text for "the toggle is on but Android has not bound the service". */
        const val ACCESS_NOT_CONNECTED =
            "Screen access is enabled in Android settings, but the system has not " +
                    "connected the service yet. Toggling 'Naira AI Screen Access' off and " +
                    "back on (or restarting the device) reconnects it."

        /**
         * Returns the live service, briefly waiting for the system to finish
         * (re)binding it when the service is enabled in settings.
         *
         * Android rebinds an enabled accessibility service asynchronously —
         * after an app update, a reinstall, a force-stop, or an OEM killing the
         * process the service is "on" in settings while [instance] is still
         * null. Reporting "screen access is disabled" at that moment is wrong,
         * so this waits up to [BIND_WAIT_TIMEOUT_MS] and then gives up.
         *
         * Returns null when the service is not enabled in settings at all
         * (checked first, so a disabled service never introduces a delay).
         */
        suspend fun awaitInstance(context: Context): NairaAccessibilityService? {
            instance?.let { return it }
            if (!isEnabledInSettings(context)) return null

            val deadline = SystemClock.elapsedRealtime() + BIND_WAIT_TIMEOUT_MS
            while (SystemClock.elapsedRealtime() < deadline) {
                delay(BIND_WAIT_POLL_MS)
                instance?.let { return it }
            }
            Log.w(
                TAG,
                "Accessibility service is enabled in settings but was not bound " +
                        "within ${BIND_WAIT_TIMEOUT_MS}ms",
            )
            return null
        }

        /**
         * True when the service is enabled in system settings, even if it is not
         * bound yet (just toggled, or waiting for a rebind).
         *
         * `Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES` is the authoritative
         * source: it is what the system itself reads to decide which services to
         * bind, and unlike
         * [AccessibilityManager.getEnabledAccessibilityServiceList] it is not
         * filtered by feedback type nor subject to the framework's cached view
         * of bound services. The `AccessibilityManager` list is kept as a
         * fallback because some OEM builds have been observed to leave the
         * secure setting in a non-colon-delimited form.
         */
        fun isEnabledInSettings(context: Context): Boolean {
            val expected = ComponentName(context, NairaAccessibilityService::class.java)
            return isListedInSecureSettings(context, expected) ||
                    isListedByAccessibilityManager(context, expected)
        }

        /**
         * Human-readable reason screen access is unavailable. Distinguishes
         * "never granted" from "granted but the system has not connected the
         * service yet", which need different user actions.
         */
        fun unavailableReason(context: Context): String =
            if (isEnabledInSettings(context)) ACCESS_NOT_CONNECTED else ACCESS_NOT_ENABLED

        /** Reads the enabled-services setting maintained by the system settings UI. */
        private fun isListedInSecureSettings(
            context: Context,
            expected: ComponentName,
        ): Boolean {
            val enabled = runCatching {
                Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                )
            }.getOrNull()
            return isServiceEnabledInList(
                enabledServices = enabled,
                packageName = expected.packageName,
                serviceClassName = expected.className,
            )
        }

        /** Fallback: the list of accessibility services the manager knows about. */
        private fun isListedByAccessibilityManager(
            context: Context,
            expected: ComponentName,
        ): Boolean {
            val manager = context.getSystemService(ACCESSIBILITY_SERVICE)
                    as? AccessibilityManager ?: return false
            return manager.getEnabledAccessibilityServiceList(
                AccessibilityServiceInfo.FEEDBACK_ALL_MASK
            ).any { info ->
                info.resolveInfo?.serviceInfo?.let {
                    it.packageName == expected.packageName && it.name == expected.className
                } == true
            }
        }
    }

    private val mainExecutor = Executor { runnable -> Handler(Looper.getMainLooper()).post(runnable) }

    /**
     * Reason the most recent [takeScreenshot] on this service returned null, or
     * null when it succeeded / was never called.
     *
     * Exposed to the tool layer so a capture failure reports *why* (rate limit,
     * secure window, revoked access) instead of a generic message that sends the
     * model and the user down the wrong path.
     */
    @Volatile
    var lastError: String? = null
        private set

    override fun onServiceConnected() {
        super.onServiceConnected()
        // A stale AccessibilityServiceInfo (kept by the framework across a
        // rebind on some OEM builds) can silently drop capabilities such as
        // canRetrieveWindowContent, which makes every read_screen_text call
        // return nothing even though the service is "on". Re-assert them on
        // every connect so an update/reinstall/rebind recovers by itself.
        restoreServiceCapabilities()
        instance = this
    }

    /**
     * `onRebind` fires when the system reconnects the service after the process
     * survived an unbind (typical after the app is backgrounded and the system
     * temporarily dropped the binding). The super implementation returns false,
     * which tells the framework the service does not want the binding back, so
     * the toggle stays on in settings while the service never runs. Accepting
     * the rebind and restoring capabilities keeps screen access working without
     * asking the user to re-toggle the permission.
     */
    override fun onRebind(intent: Intent?) {
        restoreServiceCapabilities()
        instance = this
        super.onRebind(intent)
    }

    /**
     * Re-applies the reading/gesture capabilities the service depends on.
     *
     * Only the flags are touched: event types, feedback type and timeout stay as
     * declared in `res/accessibility_service_config.xml`, because widening them
     * here would deliver far more events to a service that ignores them and
     * would cost battery for no benefit.
     */
    private fun restoreServiceCapabilities() {
        val current = runCatching { serviceInfo }.getOrNull() ?: return
        current.flags = current.flags or
                AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
                AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS or
                AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS
        runCatching { serviceInfo = current }
            .onFailure { Log.w(TAG, "Unable to refresh accessibility service info", it) }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Nothing to react to live; the AI polls on demand through its tools.
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        // Returning true requests onRebind() if the system reconnects the
        // service instead of a fresh onServiceConnected().
        return true
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    // ------------------------------------------------------------------
    // Screen capture
    // ------------------------------------------------------------------

    /**
     * Captures the active display and returns it as a downscaled JPEG, or null
     * when unavailable (service off, API < 30, rate-limited, secure window).
     *
     * Android limits screenshot frequency to roughly one per second and reports
     * [ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT] when a caller is faster than
     * that. A tool call that follows an action immediately is routinely inside
     * that window, so this retries the rate-limit error with a short backoff
     * instead of making the model fail and guess.
     *
     * [lastError] records the failure reason so tools can report an actionable
     * message instead of a generic "could not capture".
     *
     * Bitmap lifecycle: every bitmap allocated in this method is released on
     * every exit path — success, `null` return, and exception — because the
     * intermediate hardware bitmap, the software copy, and the JPEG-encoded
     * byte array must all release their native memory.
     */
    suspend fun takeScreenshot(maxDim: Int = 1536, quality: Int = 80): ByteArray? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            lastError = ERROR_NOT_SUPPORTED
            return null
        }

        lastError = null
        val raw = takeScreenshotBytes()
        if (raw == null) return null

        return withContext(Dispatchers.IO) {
            runCatching {
                val buffer = raw.hardwareBuffer
                var hardware: Bitmap? = null
                var software: Bitmap? = null
                try {
                    hardware = Bitmap.wrapHardwareBuffer(buffer, raw.colorSpace)
                        ?: return@runCatching null
                    software = hardware.copy(Bitmap.Config.ARGB_8888, false)
                        ?: return@runCatching null
                    software.downscaleAndCompress(maxDim, quality)
                } finally {
                    // `Bitmap.recycle()` is idempotent, so double-recycling
                    // after `downscaleAndCompress`'s own `recycle()` is safe.
                    // The point of doing it here is to guarantee release when
                    // the pipeline threw before reaching its internal cleanup.
                    software?.recycle()
                    hardware?.recycle()
                    buffer.close()
                }
            }.getOrNull()
        }
    }

    /**
     * Requests one screenshot, retrying only the rate-limit error.
     *
     * The retry budget stays inside the timeout the callers already tolerate
     * (the tool layer waits ~2.5 s) and stops immediately on errors that a retry
     * cannot fix, such as a secure window or an invalid display.
     */
    private suspend fun takeScreenshotBytes(): ScreenshotResult? {
        var attempt = 0
        while (true) {
            when (val outcome = takeScreenshotOnce()) {
                is ScreenshotOutcome.Success -> return outcome.result
                is ScreenshotOutcome.Failure -> {
                    if (outcome.code != ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT ||
                        attempt >= SCREENSHOT_RETRY_ATTEMPTS
                    ) {
                        lastError = if (outcome.code == ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT) {
                            ERROR_RATE_LIMITED
                        } else {
                            describeError(outcome.code)
                        }
                        return null
                    }
                    attempt++
                    delay(SCREENSHOT_RETRY_DELAY_MS)
                }
            }
        }
    }

    /** Dispatches a single screenshot request and awaits its callback. */
    private suspend fun takeScreenshotOnce(): ScreenshotOutcome =
        suspendCancellableCoroutine { continuation ->
            val resumed = AtomicBoolean(false)
            fun resumeOnce(value: ScreenshotOutcome) {
                if (resumed.compareAndSet(false, true)) continuation.resume(value)
            }
            val callback = object : TakeScreenshotCallback {
                override fun onSuccess(screenshot: ScreenshotResult) {
                    resumeOnce(ScreenshotOutcome.Success(screenshot))
                }

                override fun onFailure(errorCode: Int) {
                    Log.w(TAG, "takeScreenshot failed with code $errorCode")
                    resumeOnce(ScreenshotOutcome.Failure(errorCode))
                }
            }
            val dispatched = runCatching {
                takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, callback)
            }
            dispatched.onFailure {
                Log.w(TAG, "Unable to request a screenshot", it)
                resumeOnce(ScreenshotOutcome.Failure(ERROR_TAKE_SCREENSHOT_INTERNAL_ERROR))
            }
        }

    /** Maps a framework screenshot error code to an actionable explanation. */
    private fun describeError(errorCode: Int): String = when (errorCode) {
        ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT -> ERROR_RATE_LIMITED
        ERROR_TAKE_SCREENSHOT_NO_ACCESSIBILITY_ACCESS ->
            "Screen access was revoked while capturing. Re-enable 'Naira AI Screen Access'."
        ERROR_TAKE_SCREENSHOT_INVALID_DISPLAY ->
            "The display is unavailable right now. Try again."
        ERROR_TAKE_SCREENSHOT_INVALID_WINDOW ->
            "The current window cannot be captured. Try again."
        ERROR_TAKE_SCREENSHOT_SECURE_WINDOW ->
            "This window is marked secure by its app, so Android blocks screenshots. " +
                    "Use read_screen_text instead."
        else -> "Android could not capture the screen. Try again in a moment."
    }

    private sealed interface ScreenshotOutcome {
        data class Success(val result: ScreenshotResult) : ScreenshotOutcome
        data class Failure(val code: Int) : ScreenshotOutcome
    }

    /**
     * Downscales and JPEG-compresses [this], recycling **both** the intermediate
     * scaled bitmap and the receiver on success. Throws if the pipeline fails —
     * the caller is responsible for recycling the receiver on the failure path.
     */
    private fun Bitmap.downscaleAndCompress(maxDim: Int, quality: Int): ByteArray {
        val scale = maxOf(width, height).toFloat() / maxDim
        val output = if (scale > 1f) {
            this.scale((width / scale).toInt(), (height / scale).toInt())
        } else {
            this
        }
        try {
            return ByteArrayOutputStream().use { stream ->
                output.compress(Bitmap.CompressFormat.JPEG, quality, stream)
                stream.toByteArray()
            }
        } finally {
            // Only recycle the *intermediate* here. The receiver is owned by
            // the caller's outer `finally` — recycling it here on the exception
            // path would still be fine (idempotent), but keeping ownership in
            // one place makes the lifecycle easier to reason about.
            if (output !== this) output.recycle()
        }
    }

    // ------------------------------------------------------------------
    // Screen content tree
    // ------------------------------------------------------------------

    /**
     * Reads the visible text of the active window: one header line with the
     * foreground package, then the text / content description / resource-id of
     * up to [maxNodes] nodes, capped at [maxChars] characters.
     *
     * Returns **null** when no window exposes a readable tree *or* when the tree
     * contains no readable text. Callers should treat null as "no screen
     * content" rather than "empty screen".
     *
     * Every interactive window is read, not just [rootInActiveWindow]: dialogs,
     * IME windows, and the system permission prompt live in their own windows
     * and are routinely the only place the text of interest appears. The active
     * root is also transiently null right after an app switch, so a single
     * `rootInActiveWindow` read makes screen reading look broken at exactly the
     * moment the assistant needs it.
     */
    suspend fun readScreenText(maxNodes: Int = 150, maxChars: Int = 4000): String? =
        withContext(Dispatchers.Main.immediate) { readScreenTextBlocking(maxNodes, maxChars) }

    private fun readScreenTextBlocking(maxNodes: Int, maxChars: Int): String? {
        val roots = collectWindowRoots()
        if (roots.isEmpty()) return null

        val activeRoot = runCatching { rootInActiveWindow }.getOrNull()
        val activePackage = activeRoot?.packageName?.toString()
            ?: roots.firstNotNullOfOrNull { root ->
                runCatching { root.packageName?.toString() }.getOrNull()
            }

        val builder = StringBuilder()
        builder.append("Active app: ")
            .append(activePackage ?: "unknown")
            .append('\n')
        // Snapshot the header length so we can tell whether *content* was
        // added — the previous check (`length > "Active app: ".length + 2`)
        // passed even when the package name alone pushed length over the
        // threshold, returning a header-only string to the AI.
        val headerEnd = builder.length

        var visited = 0
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.addAll(roots)
        while (queue.isNotEmpty() && visited < maxNodes && builder.length < maxChars) {
            val node = queue.removeFirst()
            visited++
            node.text?.takeIf { it.isNotBlank() }?.let { text ->
                appendNodeLine(builder, node, text, maxChars)
            } ?: node.contentDescription?.takeIf { it.isNotBlank() }?.let { description ->
                appendNodeLine(builder, node, description, maxChars)
            } ?: node.viewIdResourceName?.takeIf { it.isNotBlank() && node.isClickable }?.let { id ->
                appendNodeLine(builder, node, id, maxChars)
            }
            for (index in 0 until node.childCount) {
                // A window can be replaced between the bounds read and the
                // child lookup; a stale node throws IllegalStateException.
                // Skipping the child keeps the rest of the screen readable.
                val child = runCatching { node.getChild(index) }.getOrNull() ?: continue
                if (runCatching { child.isVisibleToUser }.getOrDefault(false)) {
                    queue.add(child)
                }
            }
        }

        return if (builder.length > headerEnd) builder.toString() else null
    }

    /**
     * Roots of every window the service can currently see, active window first.
     *
     * A window without a root (or one that vanished) is skipped rather than
     * failing the read, and duplicates are avoided because the active window is
     * also part of [windows].
     */
    private fun collectWindowRoots(): List<AccessibilityNodeInfo> {
        val roots = LinkedHashSet<AccessibilityNodeInfo>()
        runCatching { rootInActiveWindow }.getOrNull()?.let(roots::add)

        // Focused windows come next: a dialog or the IME holds focus and carries
        // the text the user is looking at, even when it is not the active root
        // at the instant of the read.
        val windowList = runCatching { windows }.getOrNull().orEmpty()
        windowList.asSequence()
            .filter { window -> runCatching { window.isFocused }.getOrDefault(false) }
            .forEach { window ->
                runCatching { window.root }.getOrNull()?.let(roots::add)
            }
        // Then every remaining window, so system surfaces (permission prompts,
        // notification shade) stay readable. The traversal is bounded by the
        // caller's node budget.
        windowList.forEach { window ->
            runCatching { window.root }.getOrNull()?.let(roots::add)
        }
        return roots.toList()
    }

    private fun appendNodeLine(
        builder: StringBuilder,
        node: AccessibilityNodeInfo,
        content: CharSequence,
        maxChars: Int,
    ) {
        if (builder.length >= maxChars) return
        val id = node.viewIdResourceName?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
        val prefix = if (node.isEditable) "[input] " else if (node.isClickable) "[button] " else ""
        val details = buildList {
            if (id != null) add("id=$id")
            if (node.isScrollable) add("scrollable")
            if (node.isClickable || node.isEditable || node.isScrollable) {
                val bounds = Rect().also(node::getBoundsInScreen)
                add("bounds=${bounds.left},${bounds.top},${bounds.right},${bounds.bottom}")
            }
        }
        val suffix = details.takeIf { it.isNotEmpty() }?.joinToString(prefix = " (", postfix = ")").orEmpty()
        builder.append(prefix)
            .append(content.toString().lineSequence().firstOrNull() ?: "")
            .append(suffix)
            .append('\n')
        if (builder.length > maxChars) builder.setLength(maxChars)
    }

    /** Clicks a visible element by its text, content description, or resource ID. */
    suspend fun clickElement(target: String): Boolean = withContext(Dispatchers.Main.immediate) {
        var candidate = findNode(target) ?: return@withContext false
        var attempts = 0
        while (attempts < 6) {
            val current = candidate
            if (AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK in current.actionList &&
                current.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            ) {
                return@withContext true
            }
            candidate = current.parent
            attempts++
        }
        false
    }

    /**
     * Scrolls a named element (or the first scrollable element when unnamed)
     * using accessibility actions instead of guessing swipe coordinates.
     */
    suspend fun scrollElement(target: String?, forward: Boolean): Boolean =
        withContext(Dispatchers.Main.immediate) {
            val matched = target?.takeIf { it.isNotBlank() }?.let(::findNode)
            var candidate = matched
            if (candidate == null && target.isNullOrBlank()) {
                candidate = findNodes().firstOrNull { it.isScrollable }
            }
            var attempts = 0
            while (attempts < 6 && candidate != null) {
                val current = candidate
                if (current.isScrollable) {
                    val action = if (forward) {
                        AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                    } else {
                        AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
                    }
                    if (current.performAction(action)) return@withContext true
                }
                candidate = current.parent
                attempts++
            }
            false
        }

    private fun findNode(target: String): AccessibilityNodeInfo? {
        val normalized = target.trim().lowercase()
        if (normalized.isEmpty()) return null
        val nodes = findNodes()
        fun values(node: AccessibilityNodeInfo) = listOfNotNull(
            node.text?.toString(),
            node.contentDescription?.toString(),
            node.viewIdResourceName?.substringAfterLast('/'),
            node.viewIdResourceName,
        ).map { it.trim().lowercase() }
        return nodes.firstOrNull { node -> values(node).any { it == normalized } }
            ?: nodes.firstOrNull { node -> values(node).any { it.contains(normalized) } }
    }

    private fun findNodes(): List<AccessibilityNodeInfo> {
        val roots = collectWindowRoots()
        val result = mutableListOf<AccessibilityNodeInfo>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.addAll(roots)
        while (queue.isNotEmpty() && result.size < 500) {
            val node = queue.removeFirst()
            // Stale nodes throw on every property read once their window is
            // gone; skipping them keeps element lookup working while an app is
            // closing instead of aborting the whole action.
            if (!runCatching { node.isVisibleToUser }.getOrDefault(false)) continue
            result.add(node)
            for (index in 0 until node.childCount) {
                runCatching { node.getChild(index) }.getOrNull()?.let(queue::addLast)
            }
        }
        return result
    }

    // ------------------------------------------------------------------
    // Gestures & global actions
    // ------------------------------------------------------------------

    /** Taps at the given screen coordinates. Suspends until the gesture finishes. */
    suspend fun tap(x: Float, y: Float): Boolean =
        stroke(Path().apply { moveTo(x, y); lineTo(x + 0.1f, y + 0.1f) }, TAP_DURATION_MS)

    /** Long-presses at the given screen coordinates. */
    suspend fun longPress(x: Float, y: Float): Boolean =
        stroke(Path().apply { moveTo(x, y); lineTo(x + 0.1f, y + 0.1f) }, 600)

    /**
     * Double-taps at the given screen coordinates.
     *
     * Sent as a **single** [GestureDescription] with two strokes (0 ms and
     * [DOUBLE_TAP_GAP_MS]) rather than two separate taps. Two dispatches get
     * treated as independent single taps by some views because dispatch
     * overhead pushes the inter-tap interval past the double-tap timeout —
     * the fix is to let the OS see both strokes in the same gesture.
     */
    suspend fun doubleTap(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y); lineTo(x + 0.1f, y + 0.1f) }
        val gesture = GestureDescription.Builder()
            .addStroke(
                GestureDescription.StrokeDescription(path, 0L, TAP_DURATION_MS)
            )
            .addStroke(
                GestureDescription.StrokeDescription(path, DOUBLE_TAP_GAP_MS, TAP_DURATION_MS)
            )
            .build()
        return dispatchGestureAndWait(gesture)
    }

    /** Swipes from ([x1], [y1]) to ([x2], [y2]) over [durationMs] milliseconds. */
    suspend fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long = 300): Boolean {
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        return stroke(path, durationMs)
    }

    private suspend fun stroke(path: Path, durationMs: Long): Boolean {
        // GestureDescription requires duration > 0. Clamp defensively so a
        // caller passing 0 (or a computed negative) doesn't crash here with
        // an unrelated IllegalArgumentException.
        val gesture = GestureDescription.Builder()
            .addStroke(
                GestureDescription.StrokeDescription(path, 0L, durationMs.coerceAtLeast(1L))
            )
            .build()
        return dispatchGestureAndWait(gesture)
    }

    /** Dispatches [gesture] and suspends until the system reports completion or cancellation. */
    private suspend fun dispatchGestureAndWait(gesture: GestureDescription): Boolean {
        return suspendCancellableCoroutine<Boolean> { continuation ->
            val resumed = AtomicBoolean(false)
            fun resumeOnce(value: Boolean) {
                if (resumed.compareAndSet(false, true)) continuation.resume(value)
            }
            val dispatched = dispatchGesture(
                gesture,
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) =
                        resumeOnce(true)

                    override fun onCancelled(gestureDescription: GestureDescription?) =
                        resumeOnce(false)
                },
                null,
            )
            if (!dispatched) resumeOnce(false)
        }
    }

    /** Performs a global action such as GLOBAL_ACTION_BACK, HOME, RECENTS or NOTIFICATIONS. */
    fun performGlobal(action: Int): Boolean =
        try {
            performGlobalAction(action)
        } catch (t: Throwable) {
            Log.w(TAG, "performGlobalAction($action) failed", t)
            false
        }

    /**
     * Types [text] into the app's active text input via ACTION_SET_TEXT, which
     * replaces the field's content. Returns false when no text input can be
     * found (the model should tap the field and try again).
     *
     * Editable-state detection alone is unreliable on real apps — Compose text
     * fields and WebView inputs often report isEditable=false — so candidates
     * are also matched by ACTION_SET_TEXT support, in priority order: the
     * focused node, any visible editable node, any visible settable node.
     */
    suspend fun typeText(text: String, target: String? = null): Boolean {
        return withContext(Dispatchers.Main.immediate) {
            val input = findTextInput(target) ?: return@withContext false
            val arguments = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
            }
            input.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            input.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments)
        }
    }

    suspend fun pressImeEnter(): Boolean = withContext(Dispatchers.Main.immediate) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return@withContext false
        val input = findTextInput() ?: return@withContext false
        val action = AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER
        action in input.actionList && input.performAction(action.id)
    }

    /**
     * Searches every interactive window for the node the user's text should go
     * into, preferring the focused field and falling back to the first visible
     * input that can receive text.
     *
     * When [target] is specified and doesn't match any input, returns null —
     * writing into a *different* field would be worse than failing.
     */
    private fun findTextInput(target: String? = null): AccessibilityNodeInfo? {
        var focused: AccessibilityNodeInfo? = null
        var editable: AccessibilityNodeInfo? = null
        var settable: AccessibilityNodeInfo? = null
        var matching: AccessibilityNodeInfo? = null

        for (node in findNodes()) {
            if (node.isFocused) {
                focused = node
            }
            if (supportsSetText(node)) {
                if (editable == null && node.isVisibleToUser && node.isEditable) editable = node
                if (settable == null && node.isVisibleToUser) settable = node
                if (matching == null && !target.isNullOrBlank() &&
                    listOfNotNull(
                        node.text?.toString(),
                        node.contentDescription?.toString(),
                        node.viewIdResourceName,
                    ).any { it.contains(target, ignoreCase = true) }
                ) matching = node
            }
        }

        // Explicit target: only that field is a valid destination. If it wasn't
        // found, return null (a bad guess is worse than a clean failure).
        if (!target.isNullOrBlank()) return matching

        // No target: prefer the focused field if it can receive text; otherwise
        // the first visible editable / settable node (usually the only input on
        // screen). A focused but non-input node (a button, a scroll container)
        // must not hijack the target.
        return focused?.takeIf { it.isEditable || supportsSetText(it) }
            ?: editable
            ?: settable
    }

    private fun supportsSetText(node: AccessibilityNodeInfo): Boolean =
        AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_TEXT in node.actionList
}