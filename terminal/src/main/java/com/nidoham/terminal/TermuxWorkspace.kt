package com.nidoham.terminal

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardOpenOption

object TermuxWorkspace {
    const val DIRECTORY_NAME = "termux_workspace"
    const val MAX_TEXT_FILE_BYTES = 16 * 1024
    const val MAX_EDITABLE_TEXT_BYTES = 512 * 1024

    private val allowedTextExtensions = setOf(
        "bash",
        "c",
        "cjs",
        "cfg",
        "conf",
        "cpp",
        "css",
        "csv",
        "dart",
        "env",
        "fish",
        "go",
        "h",
        "hpp",
        "html",
        "ini",
        "java",
        "js",
        "jsx",
        "json",
        "ksh",
        "kt",
        "log",
        "lua",
        "md",
        "mjs",
        "php",
        "pl",
        "pm",
        "properties",
        "py",
        "pyw",
        "rb",
        "rs",
        "rst",
        "scss",
        "sh",
        "sql",
        "swift",
        "toml",
        "ts",
        "tsx",
        "txt",
        "vue",
        "xml",
        "yaml",
        "yml",
        "zsh",
    )
    private val executableScriptExtensions = setOf(
        "bash",
        "cjs",
        "fish",
        "js",
        "ksh",
        "lua",
        "mjs",
        "php",
        "pl",
        "pm",
        "py",
        "pyw",
        "rb",
        "sh",
        "zsh",
    )
    private val safeRelativePath = Regex("^[A-Za-z0-9._/-]+$")

    fun isSupportedTextExtension(extension: String): Boolean =
        extension.lowercase() in allowedTextExtensions

    fun isScriptExtension(extension: String): Boolean =
        extension.lowercase() in executableScriptExtensions

    fun createDirectory(workspace: File, relativePath: String): File {
        val directory = resolvePath(workspace, relativePath)
        Files.createDirectories(directory.toPath())
        require(directory.isDirectory) { "The requested path is not a directory." }
        return directory
    }

    fun writeTextFile(workspace: File, relativePath: String, content: String): File {
        val file = resolvePath(workspace, relativePath)
        require(isSupportedTextExtension(file.extension)) {
            "The file extension is not supported for workspace text files."
        }
        val bytes = content.toByteArray(Charsets.UTF_8)
        require(bytes.size <= MAX_TEXT_FILE_BYTES) {
            "Text files are limited to $MAX_TEXT_FILE_BYTES UTF-8 bytes."
        }
        file.parentFile?.let { Files.createDirectories(it.toPath()) }
        Files.write(
            file.toPath(),
            bytes,
            StandardOpenOption.CREATE_NEW,
            StandardOpenOption.WRITE,
        )
        if (isScriptExtension(file.extension)) {
            file.setExecutable(true, true)
        }
        return file
    }

    fun overwriteTextFile(workspace: File, relativePath: String, content: String): File {
        val file = resolveExistingPath(workspace, relativePath)
        require(file.isFile) { "The requested file does not exist." }
        val bytes = content.toByteArray(Charsets.UTF_8)
        require(bytes.size <= MAX_EDITABLE_TEXT_BYTES) {
            "Text files are limited to $MAX_EDITABLE_TEXT_BYTES UTF-8 bytes."
        }
        Files.write(
            file.toPath(),
            bytes,
            StandardOpenOption.TRUNCATE_EXISTING,
            StandardOpenOption.WRITE,
        )
        if (isScriptExtension(file.extension)) {
            file.setExecutable(true, true)
        }
        return file
    }

    private fun resolvePath(workspace: File, relativePath: String): File {
        require(relativePath.isNotBlank() && safeRelativePath.matches(relativePath)) {
            "Use a non-empty relative path with letters, numbers, dots, underscores, hyphens, or forward slashes."
        }
        require(relativePath.split('/').none { it.isEmpty() || it == "." || it == ".." }) {
            "Path traversal and empty path segments are not allowed."
        }

        val root = workspace.canonicalFile
        val target = File(root, relativePath).canonicalFile
        require(target.path.startsWith(root.path + File.separator)) {
            "The path must stay inside the Termux workspace."
        }
        return target
    }

    private fun resolveExistingPath(workspace: File, relativePath: String): File {
        require(relativePath.isNotBlank()) { "Use a non-empty relative path." }
        val normalized = relativePath.replace('\\', '/')
        val segments = normalized.split('/')
        require(segments.none { it.isEmpty() || it == "." || it == ".." }) {
            "Path traversal and empty path segments are not allowed."
        }
        val root = workspace.canonicalFile
        val target = File(root, normalized).canonicalFile
        require(target.path.startsWith(root.path + File.separator)) {
            "The path must stay inside the Termux workspace."
        }
        return target
    }
}
