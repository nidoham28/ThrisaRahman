package com.naira.assistant.tool.builtin

import ai.koog.agents.core.tools.annotations.LLMDescription
import com.naira.assistant.tool.domain.ToolBlueprint
import com.naira.assistant.tool.domain.toolBlueprint
import com.naira.assistant.tool.domain.universalToolDescription
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

const val WEB_BROWSER_TOOL_NAME = "web_browser"
const val WEB_BROWSER_TOOL_TIMEOUT_MILLIS = 60 * 1_000L

@Suppress("EnumEntryName")
@Serializable
enum class WebBrowserAction {
    @SerialName("serve") serve,
    @SerialName("serve_and_open") serve_and_open,
    @SerialName("open") open,
    @SerialName("stop") stop,
    @SerialName("status") status,
}

@Serializable
data class WebBrowserArgs(
    @property:LLMDescription("Web preview operation to run.")
    val action: WebBrowserAction,
    @property:LLMDescription("Workspace-relative folder to serve, using its actual path such as main/0/storage. Omit or pass an empty string to serve the workspace root.")
    val path: String? = null,
    @property:LLMDescription("HTTP or HTTPS URL to open for the open action.")
    val url: String? = null,
    @property:LLMDescription("Optional localhost port; omitted reuses an active workspace server or picks a free port starting at 8080. For stop, omit port to stop every workspace server.")
    val port: Int? = null,
    @property:LLMDescription("Optional browser package name such as com.android.chrome, or chrome/default/any. Omit to prefer Chrome and fall back to the default browser.")
    val browser: String? = null,
)

fun webBrowserToolBlueprint(): ToolBlueprint = toolBlueprint<WebBrowserArgs>(
    name = WEB_BROWSER_TOOL_NAME,
    description = universalToolDescription(
        purpose = "Serves an actual folder inside the Termux workspace as a local static website and opens HTTP URLs in Chrome by default, falling back to any installed browser.",
        trigger = "The user asks to build, run, preview, serve, or open a workspace website or web app in a browser, especially Chrome.",
        notFor = "Do not use for non-HTTP(S) URLs, paths outside the Termux workspace, or arbitrary internet servers. Never open a file path like /main/index.html when the actual workspace folder URL http://127.0.0.1:<port>/<relative-path>/ is available.",
        prerequisite = "Create the project folder and its index.html inside the Termux workspace first. Call serve or serve_and_open with the workspace-relative folder path; the server maps that actual path directly and serves index.html automatically for the directory URL. Omit browser to prefer Chrome; pass a package name for another browser. The optional port must be between 1024 and 65535.",
    ),
    timeoutMillis = WEB_BROWSER_TOOL_TIMEOUT_MILLIS,
)
