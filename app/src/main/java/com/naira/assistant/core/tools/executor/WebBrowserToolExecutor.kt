package com.naira.assistant.core.tools.executor

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.naira.assistant.core.web.LOOPBACK_HOST
import com.naira.assistant.core.web.LocalWorkspaceWebServer
import com.naira.assistant.domain.FunctionCall
import com.naira.assistant.tool.CommandExecution.jsonStringArg
import com.nidoham.terminal.TermuxWorkspace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import java.io.File
import java.net.URI

internal object WebBrowserToolExecutor {
    private val chromePackages = listOf(
        "com.android.chrome",
        "com.chrome.beta",
        "com.chrome.dev",
        "com.chrome.canary",
    )

    private data class BrowserLaunch(
        val packageName: String? = null,
        val label: String? = null,
        val error: String? = null,
    ) {
        val success: Boolean get() = error == null
    }

    suspend fun execute(call: FunctionCall, context: Context): JsonObject {
        val action = jsonStringArg(call, "action")?.trim()?.lowercase()
            ?: return fail("'action' is required and must be a string.")
        val workspace = File(
            context.applicationContext.filesDir,
            TermuxWorkspace.DIRECTORY_NAME,
        )

        return when (action) {
            "serve" -> serve(call, context, workspace, openBrowser = false)
            "serve_and_open" -> serve(call, context, workspace, openBrowser = true)
            "open" -> open(call, context)
            "stop" -> stop(call)
            "status" -> status(workspace)
            else -> fail("Unsupported web_browser action '$action'.")
        }
    }

    private suspend fun serve(
        call: FunctionCall,
        context: Context,
        workspace: File,
        openBrowser: Boolean,
    ): JsonObject {
        val path = optionalString(call, "path").orEmpty()
        val port = requestedPort(call)
            ?: return fail("'port' must be an integer between 1024 and 65535.")

        val site = try {
            withContext(Dispatchers.IO) {
                LocalWorkspaceWebServer.serve(
                    workspaceRoot = workspace,
                    relativePath = path,
                    requestedPort = port,
                )
            }
        } catch (exception: Exception) {
            return fail(exception.message ?: "Unable to start the local web server.")
        }

        if (!openBrowser) {
            return buildJsonObject {
                putSite(site)
                put("success", true)
                put("action", "serve")
                put(
                    "message",
                    "Serving the actual workspace path at ${site.url}. " +
                        "index.html is served automatically for this directory URL.",
                )
            }
        }

        val launch = launchBrowser(context, site.url, optionalString(call, "browser"))
        return buildJsonObject {
            putSite(site)
            put("success", launch.success)
            put("action", "serve_and_open")
            if (launch.success) {
                put("opened", true)
                launch.packageName?.let { put("browser_package", it) }
                launch.label?.let { put("browser_name", it) }
                put(
                    "message",
                    "Serving the actual workspace path at ${site.url} and opened it in " +
                        "${launch.label ?: launch.packageName ?: "the browser"}.",
                )
            } else {
                put("opened", false)
                put("error", launch.error ?: "Unable to open the URL in a browser.")
                put(
                    "note",
                    "The local server is running at ${site.url}; call web_browser action open with this url.",
                )
            }
        }
    }

    private fun open(call: FunctionCall, context: Context): JsonObject {
        val url = optionalString(call, "url")?.trim()
            ?: return fail("'url' is required for the open action.")
        validateHttpUrl(url)?.let { return fail(it) }

        val launch = launchBrowser(context, url, optionalString(call, "browser"))
        if (!launch.success) {
            return fail(launch.error ?: "Unable to open the URL in a browser.")
        }
        return buildJsonObject {
            put("success", true)
            put("action", "open")
            put("url", url)
            put("opened", true)
            launch.packageName?.let { put("browser_package", it) }
            launch.label?.let { put("browser_name", it) }
            put(
                "message",
                "Opened $url in ${launch.label ?: launch.packageName ?: "the browser"}.",
            )
        }
    }

    private fun stop(call: FunctionCall): JsonObject {
        if (!call.args.containsKey("port")) {
            LocalWorkspaceWebServer.stopAll()
            return buildJsonObject {
                put("success", true)
                put("action", "stop")
                put("message", "Stopped all local workspace web servers.")
            }
        }
        val port = requestedPort(call)
            ?: return fail("'port' must be an integer between 1024 and 65535.")
        val stopped = LocalWorkspaceWebServer.stop(port)
        return buildJsonObject {
            put("success", true)
            put("action", "stop")
            put("port", port)
            put("stopped", stopped)
            put(
                "message",
                if (stopped) "Stopped the local web server on port $port."
                else "No local web server was running on port $port.",
            )
        }
    }

    private fun status(workspace: File): JsonObject {
        val ports = LocalWorkspaceWebServer.activePorts()
        return buildJsonObject {
            put("success", true)
            put("action", "status")
            put("workspace_path", workspace.canonicalPath)
            put("servers", buildJsonArray {
                ports.forEach { port ->
                    add(buildJsonObject {
                        put("port", port)
                        put("base_url", "http://$LOOPBACK_HOST:$port/")
                    })
                }
            })
        }
    }

    private fun kotlinx.serialization.json.JsonObjectBuilder.putSite(
        site: com.naira.assistant.core.web.ServedWebSite,
    ) {
        put("url", site.url)
        put("port", site.port)
        put("relative_path", site.relativePath)
        put("workspace_path", site.workspacePath)
        put("project_path", site.projectPath)
    }

    private fun optionalString(call: FunctionCall, key: String): String? {
        if (!call.args.containsKey(key)) return null
        return jsonStringArg(call, key)?.trim()
    }

    private fun requestedPort(call: FunctionCall): Int? {
        if (!call.args.containsKey("port")) return null
        val primitive = call.args["port"] as? JsonPrimitive ?: return null
        val value = primitive.intOrNull
            ?: primitive.content.trim().toIntOrNull()
            ?: return null
        return value.takeIf { it in 1024..65535 }
    }

    private fun validateHttpUrl(url: String): String? {
        val uri = runCatching { URI(url) }.getOrNull()
            ?: return "Provide a valid HTTP or HTTPS URL."
        if (uri.scheme?.lowercase() !in setOf("http", "https") || uri.host.isNullOrBlank()) {
            return "Only valid HTTP and HTTPS URLs are supported."
        }
        return null
    }

    private fun launchBrowser(
        context: Context,
        url: String,
        requestedBrowser: String?,
    ): BrowserLaunch {
        val uri = Uri.parse(url)
        val candidates = buildList {
            when {
                requestedBrowser.isNullOrBlank() ||
                    requestedBrowser.equals("chrome", ignoreCase = true) -> addAll(chromePackages)
                requestedBrowser.equals("default", ignoreCase = true) ||
                    requestedBrowser.equals("any", ignoreCase = true) -> Unit
                else -> add(requestedBrowser)
            }
        }
        var lastError: String? = null
        val appContext = context.applicationContext

        candidates.forEach { packageName ->
            val intent = browserIntent(uri).setPackage(packageName)
            if (appContext.packageManager.resolveActivity(intent, 0) != null) {
                try {
                    appContext.startActivity(intent)
                    return BrowserLaunch(
                        packageName = packageName,
                        label = applicationLabel(appContext, packageName),
                    )
                } catch (exception: ActivityNotFoundException) {
                    lastError = "The browser '$packageName' is not available."
                } catch (exception: SecurityException) {
                    lastError = "Android denied permission to open '$packageName'."
                } catch (exception: Exception) {
                    lastError = exception.message ?: "Unable to open $packageName."
                }
            }
        }

        val fallback = browserIntent(uri)
        val resolved = runCatching {
            fallback.resolveActivity(appContext.packageManager)
        }.getOrNull()
        return try {
            appContext.startActivity(fallback)
            val resolvedPackage = resolved?.packageName
            BrowserLaunch(
                packageName = resolvedPackage,
                label = resolvedPackage?.let { applicationLabel(appContext, it) },
            )
        } catch (_: ActivityNotFoundException) {
            BrowserLaunch(
                error = lastError
                    ?: "No installed application can open HTTP links on this device.",
            )
        } catch (_: SecurityException) {
            BrowserLaunch(error = lastError ?: "Android denied permission to open a browser.")
        } catch (exception: Exception) {
            BrowserLaunch(error = lastError ?: exception.message ?: "Unable to open a browser.")
        }
    }

    private fun browserIntent(uri: Uri): Intent =
        Intent(Intent.ACTION_VIEW, uri).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    private fun applicationLabel(context: Context, packageName: String): String =
        runCatching {
            val info = context.packageManager.getApplicationInfo(packageName, 0)
            context.packageManager.getApplicationLabel(info).toString()
        }.getOrNull()?.takeIf(String::isNotBlank) ?: packageName

    private fun fail(message: String): JsonObject = buildJsonObject {
        put("success", false)
        put("error", message)
    }
}
