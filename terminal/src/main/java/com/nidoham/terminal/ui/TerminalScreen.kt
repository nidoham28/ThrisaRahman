package com.nidoham.terminal.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import android.util.Log
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.nidoham.terminal.TerminalService
import com.termux.terminal.TerminalSession
import com.termux.view.TerminalView
import com.termux.view.TerminalViewClient

@Composable
fun TerminalScreen(
    modifier: Modifier = Modifier,
    reserveNavigationBarSpace: Boolean = true,
    reserveStatusBarSpace: Boolean = true,
    initialCommand: String? = null,
    readOnly: Boolean = false,
    showExtraKeys: Boolean = true,
    adjustForIme: Boolean = true,
) {
    val context = LocalContext.current
    var terminalView by remember { mutableStateOf<TerminalView?>(null) }
    var terminalSession by remember { mutableStateOf<TerminalSession?>(null) }
    var service by remember { mutableStateOf<TerminalService.TerminalBinder?>(null) }
    var statusMessage by remember { mutableStateOf("") }
    var controlKeyPressed by remember { mutableStateOf(false) }
    var altKeyPressed by remember { mutableStateOf(false) }
    var initialCommandSent by remember(initialCommand) { mutableStateOf(false) }
    val keyboardController = LocalSoftwareKeyboardController.current
    val terminalBackground = MaterialTheme.colorScheme.background
    val bootstrapLoadingMessage = when {
        statusMessage.startsWith("Extracting terminal bootstrap") -> "Unzipping terminal files…"
        statusMessage.startsWith("Preparing cached terminal rootfs") -> "Preparing saved terminal files…"
        statusMessage.startsWith("Installing terminal bootstrap") -> "Preparing terminal files…"
        else -> null
    }

    val listener = remember(initialCommand) {
        object : TerminalService.Listener {
            override fun onBootstrapStatusChanged(message: String) {
                statusMessage = message
            }

            override fun onBootstrapFailed(message: String) {
                statusMessage = "Bootstrap failed: $message"
            }

            override fun onSessionReady(session: TerminalSession) {
                terminalSession = session
                terminalView?.let { view ->
                    view.attachSession(session)
                    setTerminalBackground(view, terminalBackground)
                }
                statusMessage = ""
            }

            override fun onSessionUpdated(session: TerminalSession) {
                terminalView
                    ?.takeIf { it.currentSession === session }
                    ?.onScreenUpdated()
            }

            override fun onSessionFinished(session: TerminalSession) {
                statusMessage = "Session exited (${session.exitStatus})"
                terminalView
                    ?.takeIf { it.currentSession === session }
                    ?.onScreenUpdated()
            }

            override fun onCursorStateChanged(enabled: Boolean) {
                terminalView?.setTerminalCursorBlinkerState(enabled, false)
            }
        }
    }

    val connection = remember(context, listener) {
        object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                val terminalBinder = binder as? TerminalService.TerminalBinder ?: return
                service = terminalBinder
                terminalBinder.attachListener(listener)
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                service = null
                terminalSession = null
                statusMessage = "Terminal service disconnected"
            }
        }
    }

    DisposableEffect(context, connection, listener) {
        val bound = context.bindService(
            Intent(context, TerminalService::class.java),
            connection,
            Context.BIND_AUTO_CREATE,
        )
        if (!bound) {
            statusMessage = "Unable to connect to terminal service"
        }
        onDispose {
            terminalView?.setTerminalCursorBlinkerState(false, false)
            service?.detachListener(listener)
            if (bound) context.unbindService(connection)
        }
    }

    LaunchedEffect(terminalSession, terminalView, readOnly) {
        if (!readOnly && terminalSession != null && terminalView != null) {
            terminalView?.requestFocus()
            keyboardController?.show()
        }
    }

    LaunchedEffect(service, terminalSession, terminalView, initialCommand) {
        val terminalBinder = service ?: return@LaunchedEffect
        if (terminalSession != null &&
            terminalView != null &&
            !initialCommandSent &&
            !initialCommand.isNullOrBlank()
        ) {
            terminalBinder.sendInput("$initialCommand\n")
            initialCommandSent = true
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .then(if (reserveStatusBarSpace) Modifier.statusBarsPadding() else Modifier)
            .then(if (reserveNavigationBarSpace) Modifier.navigationBarsPadding() else Modifier)
            .then(if (!readOnly && adjustForIme) Modifier.imePadding() else Modifier)
            .background(terminalBackground)
    ) {
        if (statusMessage.startsWith("Bootstrap failed")) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = statusMessage,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
                TextButton(onClick = { service?.retryBootstrap() }) {
                    Text("Retry")
                }
            }
        }

        val session = terminalSession
        if (session == null) {
            // TerminalView draws black before its emulator session is attached.
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(terminalBackground),
            )
        } else {
            AndroidView(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(terminalBackground),
                factory = { viewContext ->
                    TerminalView(viewContext, null).apply {
                        isFocusable = !readOnly
                        isFocusableInTouchMode = !readOnly
                        setBackgroundColor(terminalBackground.toArgb())
                        setTerminalViewClient(
                            createTerminalViewClient(
                                viewContext,
                                this,
                                readOnly,
                                { controlKeyPressed },
                                { altKeyPressed },
                                { controlKeyPressed = false },
                                { altKeyPressed = false },
                            ),
                        )
                        setTextSize(17)
                        setTerminalCursorBlinkerRate(500)
                        terminalView = this
                        attachSession(session)
                        setTerminalBackground(this, terminalBackground)
                    }
                },
                update = { view ->
                    if (view.currentSession !== session) {
                        view.attachSession(session)
                    }
                    setTerminalBackground(view, terminalBackground)
                },
            )
        }

        if (!readOnly && showExtraKeys) {
            TerminalExtraKeys(
                controlKeyPressed = controlKeyPressed,
                altKeyPressed = altKeyPressed,
                onKeyPressed = { key ->
                    if (key.isControlModifier) {
                        controlKeyPressed = !controlKeyPressed
                    } else if (key.isAltModifier) {
                        altKeyPressed = !altKeyPressed
                    } else {
                        service?.sendInput(key.input)
                    }
                },
            )
        }
    }

    if (bootstrapLoadingMessage != null) {
        BootstrapLoadingDialog(bootstrapLoadingMessage)
    }
}

private fun setTerminalBackground(view: TerminalView, background: Color) {
    val backgroundColor = background.toArgb()
    view.setBackgroundColor(backgroundColor)
    val terminalColors = view.mEmulator?.mColors?.mCurrentColors ?: return
    if (terminalColors[TERMINAL_BACKGROUND_COLOR_INDEX] != backgroundColor) {
        terminalColors[TERMINAL_BACKGROUND_COLOR_INDEX] = backgroundColor
        view.onScreenUpdated()
    }
}

// Termux reserves palette index 257 for the default terminal background.
private const val TERMINAL_BACKGROUND_COLOR_INDEX = 257

@Composable
private fun BootstrapLoadingDialog(message: String) {
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
    ) {
        Surface(
            modifier = Modifier.widthIn(min = 280.dp, max = 320.dp),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF25262B),
            shadowElevation = 12.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 22.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(28.dp),
                    color = Color(0xFF3390EC),
                    strokeWidth = 3.dp,
                )
                Spacer(Modifier.width(20.dp))
                Column(verticalArrangement = Arrangement.Center) {
                    Text(
                        text = "Loading terminal",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = message,
                        color = Color(0xFFB7B8BD),
                        fontSize = 14.sp,
                    )
                }
            }
        }
    }
}

private data class TerminalExtraKey(
    val label: String,
    val input: String = "",
    val isControlModifier: Boolean = false,
    val isAltModifier: Boolean = false,
)

private val terminalExtraKeyRows = listOf(
    listOf(
        TerminalExtraKey("ESC", "\u001b"),
        TerminalExtraKey("/", "/"),
        TerminalExtraKey("-", "-"),
        TerminalExtraKey("HOME", "\u001b[H"),
        TerminalExtraKey("↑", "\u001b[A"),
        TerminalExtraKey("END", "\u001b[F"),
        TerminalExtraKey("PGUP", "\u001b[5~"),
    ),
    listOf(
        TerminalExtraKey("TAB", "\t"),
        TerminalExtraKey("CTRL", isControlModifier = true),
        TerminalExtraKey("ALT", isAltModifier = true),
        TerminalExtraKey("←", "\u001b[D"),
        TerminalExtraKey("↓", "\u001b[B"),
        TerminalExtraKey("→", "\u001b[C"),
        TerminalExtraKey("PGDN", "\u001b[6~"),
    ),
)

@Composable
private fun TerminalExtraKeys(
    controlKeyPressed: Boolean,
    altKeyPressed: Boolean,
    onKeyPressed: (TerminalExtraKey) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(bottom = 2.dp),
    ) {
        terminalExtraKeyRows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                row.forEach { key ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .clickable(
                                role = Role.Button,
                                onClick = { onKeyPressed(key) },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = key.label,
                            color = if ((key.isControlModifier && controlKeyPressed) ||
                                (key.isAltModifier && altKeyPressed)
                            ) {
                                Color(0xFF9AA0B4)
                            } else {
                                Color.White
                            },
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            letterSpacing = 1.sp,
                        )
                    }
                }
            }
        }
    }
}

private fun createTerminalViewClient(
    context: Context,
    view: TerminalView,
    readOnly: Boolean,
    isControlKeyPressed: () -> Boolean,
    isAltKeyPressed: () -> Boolean,
    onControlKeyConsumed: () -> Unit,
    onAltKeyConsumed: () -> Unit,
) =
    object : TerminalViewClient {
        override fun onScale(scale: Float): Float = scale

        override fun onSingleTapUp(event: MotionEvent) {
            if (readOnly) return
            val inputMethodManager =
                context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            view.requestFocus()
            view.post {
                inputMethodManager.showSoftInput(view, 0)
            }
        }

        override fun shouldBackButtonBeMappedToEscape(): Boolean = false

        override fun shouldEnforceCharBasedInput(): Boolean = true

        override fun shouldUseCtrlSpaceWorkaround(): Boolean = false

        override fun isTerminalViewSelected(): Boolean = true

        override fun copyModeChanged(copyMode: Boolean) = Unit

        override fun onKeyDown(keyCode: Int, event: KeyEvent, session: TerminalSession): Boolean =
            readOnly

        override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean = readOnly

        override fun onLongPress(event: MotionEvent): Boolean = false

        override fun readControlKey(): Boolean = isControlKeyPressed()

        override fun readAltKey(): Boolean = isAltKeyPressed()

        override fun readShiftKey(): Boolean = false

        override fun readFnKey(): Boolean = false

        override fun onCodePoint(codePoint: Int, ctrlDown: Boolean, session: TerminalSession): Boolean {
            if (readOnly) return true
            if (ctrlDown) onControlKeyConsumed()
            if (isAltKeyPressed()) onAltKeyConsumed()
            return false
        }

        override fun onEmulatorSet() {
            view.setTerminalCursorBlinkerState(true, false)
        }

        override fun logError(tag: String, message: String) {
            Log.e(tag, message)
        }

        override fun logWarn(tag: String, message: String) {
            Log.w(tag, message)
        }

        override fun logInfo(tag: String, message: String) {
            Log.i(tag, message)
        }

        override fun logDebug(tag: String, message: String) {
            Log.d(tag, message)
        }

        override fun logVerbose(tag: String, message: String) {
            Log.v(tag, message)
        }

        override fun logStackTraceWithMessage(tag: String, message: String, exception: Exception) {
            Log.e(tag, message, exception)
        }

        override fun logStackTrace(tag: String, exception: Exception) {
            Log.e(tag, exception.message, exception)
        }
    }
