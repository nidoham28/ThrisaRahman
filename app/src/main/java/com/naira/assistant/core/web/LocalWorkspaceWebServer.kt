package com.naira.assistant.core.web

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.util.concurrent.ConcurrentHashMap

/** One workspace folder exposed over loopback HTTP using its actual workspace-relative path. */
data class ServedWebSite(
    val port: Int,
    val workspaceRoot: File,
    val relativePath: String,
    val url: String,
) {
    val workspacePath: String get() = workspaceRoot.canonicalPath

    val projectDirectory: File
        get() = if (relativePath.isEmpty()) workspaceRoot else File(workspaceRoot, relativePath)

    val projectPath: String get() = projectDirectory.canonicalPath

    val baseUrl: String get() = "http://$LOOPBACK_HOST:$port/"
}

const val LOOPBACK_HOST = "127.0.0.1"

/**
 * Serves the Termux workspace as a static site on 127.0.0.1.
 *
 * URL paths map directly to workspace-relative paths (`/main/0/storage/` serves
 * `<workspace>/main/0/storage/index.html`), so the browser address always shows the actual
 * folder path instead of an invented `/index.html` route. Requests are read-only, confined to
 * the workspace root, and served with no-store caching so edits appear on refresh.
 */
object LocalWorkspaceWebServer {
    const val DEFAULT_PORT = 8080
    private const val MAX_PORT_SEARCH = 20
    private const val MAX_REQUEST_LINE = 8 * 1024
    private const val MAX_REQUEST_HEADERS = 64

    private data class RunningServer(
        val port: Int,
        val socket: ServerSocket,
        val thread: Thread,
        val workspaceRoot: File,
    )

    private val servers = ConcurrentHashMap<Int, RunningServer>()

    fun serve(
        workspaceRoot: File,
        relativePath: String = "",
        requestedPort: Int? = null,
    ): ServedWebSite {
        require(workspaceRoot.isDirectory || workspaceRoot.mkdirs()) {
            "The Termux workspace directory is not available."
        }
        val root = workspaceRoot.canonicalFile
        val normalized = normalizeRelativeDirectory(relativePath)
        val project = resolveDirectory(root, normalized)
        require(project.isDirectory) {
            if (normalized.isEmpty()) "The Termux workspace directory is not available."
            else "The workspace folder '$normalized' does not exist."
        }

        val running = synchronized(this) {
            if (requestedPort != null) {
                require(requestedPort in 0..65535) { "The port must be between 0 and 65535." }
                val existing = servers[requestedPort]
                if (existing != null) {
                    require(existing.workspaceRoot == root) {
                        "Port $requestedPort is already serving another workspace."
                    }
                    existing
                } else {
                    startServer(root, requestedPort)
                }
            } else {
                servers.values.firstOrNull { it.workspaceRoot == root }
                    ?: startServer(root, preferredPort = DEFAULT_PORT)
            }
        }

        return ServedWebSite(
            port = running.port,
            workspaceRoot = root,
            relativePath = normalized,
            url = buildSiteUrl(running.port, normalized),
        )
    }

    fun stop(port: Int): Boolean {
        val running = synchronized(this) { servers.remove(port) } ?: return false
        runCatching { running.socket.close() }
        running.thread.interrupt()
        return true
    }

    fun stopAll() {
        servers.keys.toList().forEach { stop(it) }
    }

    fun activePorts(): List<Int> = servers.keys.sorted()

    internal fun buildSiteUrl(port: Int, relativePath: String): String {
        val normalized = normalizeRelativeDirectory(relativePath)
        val path = if (normalized.isEmpty()) {
            "/"
        } else {
            "/" + normalized.split('/').joinToString("/") { encodeSegment(it) } + "/"
        }
        return "http://$LOOPBACK_HOST:$port$path"
    }

    internal fun normalizeRelativeDirectory(raw: String): String {
        val cleaned = raw.trim().replace('\\', '/').trim('/')
        if (cleaned.isEmpty()) return ""
        val segments = cleaned.split('/')
        require(segments.none { it.isEmpty() || it == "." || it == ".." }) {
            "Use a workspace-relative folder path without '.', '..', or empty segments."
        }
        return segments.joinToString("/")
    }

    private fun resolveDirectory(root: File, relativePath: String): File {
        val directory = if (relativePath.isEmpty()) root else File(root, relativePath)
        val canonical = directory.canonicalFile
        require(canonical == root || canonical.path.startsWith(root.path + File.separator)) {
            "The folder must stay inside the Termux workspace."
        }
        return canonical
    }

    private fun startServer(
        root: File,
        requestedPort: Int? = null,
        preferredPort: Int? = null,
    ): RunningServer {
        val socket = bindSocket(requestedPort, preferredPort)
        val port = socket.localPort
        val thread = Thread(
            { acceptLoop(socket, root) },
            "local-workspace-web-$port",
        ).apply {
            isDaemon = true
            start()
        }
        val running = RunningServer(port, socket, thread, root)
        servers[port] = running
        return running
    }

    private fun bindSocket(requestedPort: Int?, preferredPort: Int?): ServerSocket {
        if (requestedPort != null) {
            return tryBind(requestedPort)
                ?: throw IOException("Unable to start the local web server on port $requestedPort.")
        }
        val start = preferredPort ?: DEFAULT_PORT
        for (port in start until start + MAX_PORT_SEARCH) {
            tryBind(port)?.let { return it }
        }
        return tryBind(0)
            ?: throw IOException("Unable to start the local web server on an available port.")
    }

    private fun tryBind(port: Int): ServerSocket? = try {
        ServerSocket().apply {
            reuseAddress = true
            bind(InetSocketAddress(InetAddress.getByName(LOOPBACK_HOST), port))
        }
    } catch (_: IOException) {
        null
    }

    private fun acceptLoop(socket: ServerSocket, root: File) {
        while (!socket.isClosed) {
            try {
                val client = socket.accept()
                client.use { handleClient(it, root) }
            } catch (_: SocketException) {
                if (socket.isClosed) return
            } catch (_: IOException) {
                // A malformed or disconnected client must not stop the server.
            }
        }
    }

    private fun handleClient(client: Socket, root: File) {
        client.soTimeout = 5_000
        val input = client.getInputStream().buffered()
        val output = client.getOutputStream()
        val requestLine = readLine(input) ?: return
        var headerLines = 0
        while (headerLines < MAX_REQUEST_HEADERS) {
            val line = readLine(input) ?: break
            if (line.isEmpty()) break
            headerLines++
        }

        val parts = requestLine.trim().split(' ', limit = 3)
        if (parts.size < 2) {
            writeSimple(output, 400, "Bad Request", "Malformed request.", includeBody = false)
            return
        }
        val method = parts[0].uppercase()
        if (method != "GET" && method != "HEAD") {
            writeSimple(
                output,
                405,
                "Method Not Allowed",
                "Only GET and HEAD are supported.",
                includeBody = true,
                extraHeaders = "Allow: GET, HEAD\r\n",
            )
            return
        }

        val rawTarget = parts[1]
        val rawPath = rawTarget.substringBefore('?').substringBefore('#')
        val decodedPath = percentDecode(rawPath)
        if (decodedPath == null || '\u0000' in decodedPath || '\\' in decodedPath) {
            writeSimple(output, 400, "Bad Request", "Invalid request path.", includeBody = method == "GET")
            return
        }
        val segments = decodedPath.split('/').filter(String::isNotEmpty)
        if (segments.any { it == "." || it == ".." }) {
            writeSimple(output, 403, "Forbidden", "Path traversal is not allowed.", includeBody = method == "GET")
            return
        }

        val target = File(root, segments.joinToString(File.separator)).canonicalFile
        if (target != root && !target.path.startsWith(root.path + File.separator)) {
            writeSimple(output, 403, "Forbidden", "The path is outside the workspace.", includeBody = method == "GET")
            return
        }

        val includeBody = method == "GET"
        when {
            target.isDirectory -> {
                val index = File(target, "index.html")
                if (index.isFile) {
                    writeFile(output, index, includeBody)
                } else {
                    writeDirectoryListing(output, root, target, includeBody)
                }
            }
            target.isFile -> writeFile(output, target, includeBody)
            else -> writeSimple(output, 404, "Not Found", "The requested file or folder was not found.", includeBody)
        }
    }

    private fun readLine(input: InputStream): String? {
        val buffer = ByteArrayOutputStream()
        var sawAny = false
        while (true) {
            val byte = input.read()
            if (byte == -1) {
                return if (sawAny) String(buffer.toByteArray(), Charsets.UTF_8) else null
            }
            sawAny = true
            if (byte == '\n'.code) break
            if (byte == '\r'.code) continue
            if (buffer.size() >= MAX_REQUEST_LINE) return null
            buffer.write(byte)
        }
        return String(buffer.toByteArray(), Charsets.UTF_8)
    }

    private fun writeFile(output: OutputStream, file: File, includeBody: Boolean) {
        val bytes = runCatching { file.readBytes() }.getOrNull()
        if (bytes == null) {
            writeSimple(output, 500, "Internal Server Error", "Unable to read the requested file.", includeBody)
            return
        }
        val headers = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: ${contentType(file)}\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Cache-Control: no-store\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(headers.toByteArray(Charsets.UTF_8))
        if (includeBody) output.write(bytes)
        output.flush()
    }

    private fun writeDirectoryListing(
        output: OutputStream,
        root: File,
        directory: File,
        includeBody: Boolean,
    ) {
        val relative = directory.relativeTo(root).invariantSeparatorsPath
        val displayPath = if (relative.isEmpty()) "/" else "/$relative/"
        val basePath = if (relative.isEmpty()) {
            "/"
        } else {
            "/" + relative.split('/').joinToString("/") { encodeSegment(it) } + "/"
        }
        val entries = directory.listFiles()
            ?.sortedWith(
                compareBy<File>({ !it.isDirectory }, { it.name.lowercase() }),
            )
            .orEmpty()
        val items = buildString {
            if (relative.isNotEmpty()) {
                append("<li><a href=\"../\">../</a></li>")
            }
            entries.forEach { entry ->
                val name = escapeHtml(entry.name)
                val suffix = if (entry.isDirectory) "/" else ""
                append("<li><a href=\"").append(basePath).append(encodeSegment(entry.name)).append(suffix)
                append("\">").append(name).append(suffix).append("</a></li>")
            }
        }
        val html = "<!doctype html><html><head><meta charset=\"utf-8\">" +
            "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">" +
            "<title>Index of ${escapeHtml(displayPath)}</title>" +
            "<style>body{font-family:system-ui,sans-serif;margin:24px;line-height:1.5}" +
            "ul{list-style:none;padding:0}li{margin:6px 0}a{color:#0b6e69}</style></head>" +
            "<body><h1>Index of ${escapeHtml(displayPath)}</h1><ul>$items</ul></body></html>"
        val bytes = html.toByteArray(Charsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: text/html; charset=utf-8\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Cache-Control: no-store\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(headers.toByteArray(Charsets.UTF_8))
        if (includeBody) output.write(bytes)
        output.flush()
    }

    private fun writeSimple(
        output: OutputStream,
        status: Int,
        reason: String,
        message: String,
        includeBody: Boolean,
        extraHeaders: String = "",
    ) {
        val body = "$message\n".toByteArray(Charsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 $status $reason\r\n")
            append("Content-Type: text/plain; charset=utf-8\r\n")
            append("Content-Length: ${body.size}\r\n")
            append("Cache-Control: no-store\r\n")
            append(extraHeaders)
            append("Connection: close\r\n\r\n")
        }
        output.write(headers.toByteArray(Charsets.UTF_8))
        if (includeBody) output.write(body)
        output.flush()
    }

    private fun contentType(file: File): String = when (file.extension.lowercase()) {
        "html", "htm" -> "text/html; charset=utf-8"
        "css" -> "text/css; charset=utf-8"
        "js", "mjs", "cjs" -> "text/javascript; charset=utf-8"
        "json", "map" -> "application/json; charset=utf-8"
        "md", "txt", "log" -> "text/plain; charset=utf-8"
        "xml" -> "application/xml; charset=utf-8"
        "svg" -> "image/svg+xml"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "ico" -> "image/x-icon"
        "woff" -> "font/woff"
        "woff2" -> "font/woff2"
        "ttf" -> "font/ttf"
        "otf" -> "font/otf"
        "wasm" -> "application/wasm"
        "pdf" -> "application/pdf"
        else -> "application/octet-stream"
    }

    private fun encodeSegment(segment: String): String = buildString {
        segment.toByteArray(Charsets.UTF_8).forEach { byte ->
            val value = byte.toInt() and 0xFF
            val char = value.toChar()
            if (char.isLetterOrDigit() || char in "-._~") {
                append(char)
            } else {
                append('%')
                append(HEX_DIGITS[value shr 4])
                append(HEX_DIGITS[value and 0x0F])
            }
        }
    }

    private fun percentDecode(value: String): String? {
        val bytes = ByteArrayOutputStream()
        var index = 0
        while (index < value.length) {
            val char = value[index]
            if (char == '%') {
                if (index + 2 >= value.length) return null
                val high = hexValue(value[index + 1]) ?: return null
                val low = hexValue(value[index + 2]) ?: return null
                bytes.write((high shl 4) or low)
                index += 3
            } else {
                bytes.write(char.toString().toByteArray(Charsets.UTF_8))
                index++
            }
        }
        return String(bytes.toByteArray(), Charsets.UTF_8)
    }

    private fun hexValue(char: Char): Int? = when (char) {
        in '0'..'9' -> char - '0'
        in 'a'..'f' -> char - 'a' + 10
        in 'A'..'F' -> char - 'A' + 10
        else -> null
    }

    private fun escapeHtml(value: String): String = buildString {
        value.forEach { char ->
            when (char) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(char)
            }
        }
    }

    private const val HEX_DIGITS = "0123456789ABCDEF"
}
