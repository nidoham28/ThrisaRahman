package com.nidoham.terminal

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardOpenOption

object TermuxWorkspace {
    const val DIRECTORY_NAME = "termux_workspace"
    const val MAX_TEXT_FILE_BYTES = 16 * 1024

    private val allowedTextExtensions = setOf(
        "conf",
        "css",
        "csv",
        "html",
        "ini",
        "java",
        "js",
        "json",
        "kt",
        "log",
        "md",
        "pl",
        "py",
        "rb",
        "sh",
        "sql",
        "toml",
        "ts",
        "txt",
        "xml",
        "yaml",
        "yml",
    )
    private val safeRelativePath = Regex("^[A-Za-z0-9._/-]+$")

    fun createDirectory(workspace: File, relativePath: String): File {
        val directory = resolvePath(workspace, relativePath)
        Files.createDirectories(directory.toPath())
        require(directory.isDirectory) { "The requested path is not a directory." }
        return directory
    }

    fun writeTextFile(workspace: File, relativePath: String, content: String): File {
        val file = resolvePath(workspace, relativePath)
        require(file.extension.lowercase() in allowedTextExtensions) {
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
}
