package com.naira.assistant.terminal.sandbox.rootfs

import com.naira.assistant.terminal.sandbox.files.SandboxPathResolver
import java.io.File
import java.nio.file.Files

/** Creates directories and configuration files inside a rootfs, never following a guest link out of it. */
internal class RootfsFiles(val rootfs: File) {

    fun directory(path: String): File {
        val resolver = SandboxPathResolver(rootfs, rootfs, "", "") { null }
        val file = resolver.resolvePath("/$path")
        requireContained(file.canonicalFile)
        check(file.isDirectory || file.mkdirs()) { "Cannot create rootfs directory /$path" }
        return file
    }

    fun configurationFile(path: String): File {
        val parent = directory(path.substringBeforeLast('/', ""))
        val file = File(parent, path.substringAfterLast('/'))
        // resolv.conf may point at a runtime file. Never follow a guest absolute link on the host.
        if (Files.isSymbolicLink(file.toPath())) {
            check(file.delete()) { "Cannot replace rootfs configuration link /$path" }
        }
        requireContained(file.canonicalFile)
        return file
    }

    fun write(path: String, content: String, executable: Boolean = false) {
        configurationFile(path).apply {
            writeText(content)
            setReadable(true, false)
            setWritable(true, true)
            if (executable) check(setExecutable(true, false)) { "Cannot make /$path executable" }
        }
    }

    private fun requireContained(file: File) {
        val root = rootfs.canonicalFile.toPath()
        require(file.toPath().startsWith(root)) { "Rootfs configuration path escapes staging directory" }
    }
}
