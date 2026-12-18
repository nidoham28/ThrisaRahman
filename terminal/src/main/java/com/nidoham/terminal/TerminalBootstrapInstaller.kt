package com.nidoham.terminal

import android.content.Context
import android.os.Build
import android.system.Os
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.util.zip.ZipInputStream

private const val BOOTSTRAP_ARM_ASSET = "bootstrap-arm.zip"
private const val BOOTSTRAP_AARCH64_ASSET = "bootstrap-aarch64.zip"

internal fun bootstrapAssetForAbis(supportedAbis: Array<String>): String? =
    supportedAbis.firstNotNullOfOrNull { abi ->
        when (abi) {
            "arm64-v8a" -> BOOTSTRAP_AARCH64_ASSET
            "armeabi-v7a" -> BOOTSTRAP_ARM_ASSET
            else -> null
        }
    }

internal fun updateAlternativesWrapper(prefix: String): String = """
    #!$prefix/bin/bash
    readonly prefix="$prefix"
    exec "${'$'}prefix/bin/update-alternatives.real" \
        --admindir "${'$'}prefix/var/lib/dpkg/alternatives" \
        --altdir "${'$'}prefix/etc/alternatives" \
        --instdir "${'$'}prefix" \
        --log "${'$'}prefix/var/log/alternatives.log" \
        "${'$'}@"
""".trimIndent() + "\n"

internal class TerminalBootstrapInstaller(private val context: Context) {
    private val prefixDirectory = File(context.filesDir, "usr")
    private val stagingDirectory = File(context.filesDir, ".usr-bootstrap-staging")
    private val setupMarker = File(context.filesDir, ".oneide-rootfs-ready")
    private val symlinks = mutableListOf<Pair<String, String>>()

    fun hasInstalledRootfs(): Boolean = isInstalled(prefixDirectory)

    fun hasPreparedRootfs(): Boolean =
        isInstalled(prefixDirectory) &&
                setupMarker.isFile &&
                setupMarker.readText(Charsets.UTF_8) == ROOTFS_SETUP_MARKER

    fun installIfNeeded(): File {
        if (hasPreparedRootfs()) {
            return prefixDirectory
        }
        if (isInstalled(prefixDirectory)) {
            prepareInstalledRootfs()
            writeSetupMarker()
            return prefixDirectory
        }
        val bootstrapAsset = bootstrapAssetForAbis(Build.SUPPORTED_ABIS)
            ?: throw IOException(
                "The bundled bootstrap is only available for armeabi-v7a and arm64-v8a.",
            )

        if (stagingDirectory.exists() && !stagingDirectory.deleteRecursively()) {
            throw IOException("Unable to clear the incomplete bootstrap staging directory.")
        }
        ensureDirectory(stagingDirectory)
        symlinks.clear()

        var installed = false
        try {
            extractBootstrap(bootstrapAsset)
            relocateTextFiles(stagingDirectory)
            relocateAptShellPaths(stagingDirectory)
            installUpdateAlternatives(stagingDirectory)
            createSymlinks()
            prepareAptDirectories(stagingDirectory)
            writePackageRebaseHook(stagingDirectory)
            writeAptConfiguration(stagingDirectory)

            if (!isInstalled(stagingDirectory)) {
                throw IOException("The bootstrap archive is missing executable bash, pkg, or apt files.")
            }

            removeEmptyPlaceholderPrefix()
            if (!stagingDirectory.renameTo(prefixDirectory)) {
                throw IOException("Unable to move the extracted bootstrap into the terminal prefix.")
            }
            writeSetupMarker()
            installed = true
            return prefixDirectory
        } finally {
            if (!installed && stagingDirectory.exists()) {
                stagingDirectory.deleteRecursively()
            }
        }
    }

    private fun prepareInstalledRootfs() {
        relocateTextFiles(prefixDirectory)
        relocateAptShellPaths(prefixDirectory)
        installUpdateAlternatives(prefixDirectory)
        prepareAptDirectories(prefixDirectory)
        writePackageRebaseHook(prefixDirectory)
        writeAptConfiguration(prefixDirectory)
    }

    private fun writeSetupMarker() {
        setupMarker.writeText(ROOTFS_SETUP_MARKER, Charsets.UTF_8)
    }

    private fun extractBootstrap(bootstrapAsset: String) {
        var entryCount = 0
        var extractedBytes = 0L
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)

        context.assets.open(bootstrapAsset).use { asset ->
            ZipInputStream(asset.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    entryCount++
                    if (entryCount > MAX_ENTRIES) {
                        throw IOException("The bootstrap archive contains too many entries.")
                    }

                    if (entry.name == SYMLINKS_FILE) {
                        readSymlinks(zip)
                    } else {
                        val relativePath = normalizeArchivePath(entry.name)
                        val target = resolveArchiveFile(relativePath)
                        if (entry.isDirectory) {
                            ensureDirectory(target)
                        } else {
                            ensureDirectory(target.parentFile
                                ?: throw IOException("Invalid bootstrap entry: ${entry.name}"))
                            FileOutputStream(target).use { output ->
                                while (true) {
                                    val count = zip.read(buffer)
                                    if (count < 0) break
                                    extractedBytes += count
                                    if (extractedBytes > MAX_UNPACKED_BYTES) {
                                        throw IOException("The bootstrap archive exceeds the extraction limit.")
                                    }
                                    output.write(buffer, 0, count)
                                }
                            }
                            setExecutableIfNeeded(relativePath, target)
                        }
                    }
                    zip.closeEntry()
                }
            }
        }

        if (symlinks.isEmpty()) {
            throw IOException("The bootstrap archive does not contain its symlink table.")
        }
    }

    private fun readSymlinks(zip: ZipInputStream) {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var size = 0
        while (true) {
            val count = zip.read(buffer)
            if (count < 0) break
            size += count
            if (size > MAX_SYMLINKS_BYTES) {
                throw IOException("The bootstrap symlink table is too large.")
            }
            output.write(buffer, 0, count)
        }

        val content = output.toString(Charsets.UTF_8.name())
        content.lineSequence().filter { it.isNotBlank() }.forEach { line ->
            val parts = line.split(SYMLINK_SEPARATOR, limit = 2)
            if (parts.size != 2 || parts[0].isBlank()) {
                throw IOException("Malformed bootstrap symlink entry.")
            }
            symlinks += parts[0] to normalizeArchivePath(parts[1])
        }
    }

    private fun relocateTextFiles(rootDirectory: File) {
        val oldDataDirectory = BOOTSTRAP_SOURCE_DATA_DIRECTORY
        val newDataDirectory = context.applicationInfo.dataDir
        val textDirectories = listOf(
            File(rootDirectory, "bin"),
            File(rootDirectory, "etc"),
            File(rootDirectory, "lib/pkgconfig"),
            File(rootDirectory, "libexec"),
            File(rootDirectory, "var/lib/dpkg"),
        )

        textDirectories.filter { it.isDirectory }.forEach { directory ->
            directory.walkTopDown().forEach fileLoop@{ file ->
                if (!file.isFile || file.length() > MAX_TEXT_FILE_BYTES) return@fileLoop
                val relativePath = file.relativeTo(rootDirectory).invariantSeparatorsPath
                val shouldRelocate = relativePath.startsWith("etc/") ||
                        relativePath.startsWith("lib/pkgconfig/") ||
                        relativePath.startsWith("var/lib/dpkg/") ||
                        file.isShellScript()
                if (!shouldRelocate) return@fileLoop
                val bytes = file.readBytes()
                if (isElfFile(bytes) || bytes.any { it == 0.toByte() }) return@fileLoop
                val text = String(bytes, Charsets.UTF_8)
                if (text.contains(oldDataDirectory)) {
                    file.writeText(text.replace(oldDataDirectory, newDataDirectory), Charsets.UTF_8)
                }
            }
        }

        textDirectories.flatMap { directory ->
            if (directory.exists()) directory.walkTopDown().filter { it.isFile }.toList() else emptyList()
        }.forEach { file ->
            val relativePath = file.relativeTo(rootDirectory).invariantSeparatorsPath
            setExecutableIfNeeded(relativePath, file)
        }
    }

    private fun createSymlinks() {
        val oldPrefix = "$BOOTSTRAP_SOURCE_DATA_DIRECTORY/files/usr"
        val newPrefix = File(context.filesDir, "usr").absolutePath

        symlinks.forEach { (originalTarget, relativeLinkPath) ->
            val link = resolveArchiveFile(relativeLinkPath)
            ensureDirectory(link.parentFile
                ?: throw IOException("Invalid bootstrap symlink: $relativeLinkPath"))
            if (Files.exists(link.toPath(), LinkOption.NOFOLLOW_LINKS)) {
                throw IOException("Bootstrap symlink conflicts with an extracted file: $relativeLinkPath")
            }

            val target = when {
                originalTarget == oldPrefix -> newPrefix
                originalTarget.startsWith("$oldPrefix/") ->
                    newPrefix + originalTarget.removePrefix(oldPrefix)
                originalTarget.startsWith("/") ->
                    throw IOException("Unsupported absolute bootstrap symlink target.")
                else -> {
                    val root = stagingDirectory.absoluteFile.toPath().normalize()
                    val resolvedTarget = link.parentFile!!.toPath()
                        .resolve(originalTarget)
                        .normalize()
                    if (!resolvedTarget.startsWith(root)) {
                        throw IOException("Bootstrap symlink target escapes the terminal prefix.")
                    }
                    originalTarget
                }
            }

            Os.symlink(target, link.absolutePath)
        }
    }

    private fun prepareAptDirectories(rootDirectory: File) {
        listOf(
            "etc/apt",
            "var/lib/apt/lists/partial",
            "var/lib/dpkg",
            "var/lib/dpkg/updates",
            "var/lib/dpkg/info",
            "var/lib/dpkg/triggers",
            "var/cache/apt/archives/partial",
            "var/log/apt",
            "tmp",
        ).forEach { relativePath ->
            ensureDirectory(File(rootDirectory, relativePath))
        }
        val statusFile = File(rootDirectory, "var/lib/dpkg/status")
        if (!statusFile.exists()) {
            statusFile.createNewFile()
        }
        val availableFile = File(rootDirectory, "var/lib/dpkg/available")
        if (!availableFile.exists()) {
            availableFile.createNewFile()
        }
    }

    private fun writeAptConfiguration(rootDirectory: File) {
        val aptConfiguration = File(rootDirectory, "etc/apt/oneide.conf")
        val prefix = prefixDirectory.absolutePath
        val configuration = """
            Dir::Temp "$prefix/tmp";
            Dir::Etc "$prefix/etc/apt";
            Dir::Etc::main "apt.conf";
            Dir::Etc::parts "apt.conf.d";
            Dir::Etc::sourcelist "sources.list";
            Dir::Etc::sourceparts "sources.list.d";
            Dir::State "$prefix/var/lib/apt";
            Dir::State::status "$prefix/var/lib/dpkg/status";
            Dir::State::lists "$prefix/var/lib/apt/lists";
            Dir::Cache "$prefix/var/cache/apt";
            Dir::Cache::archives "$prefix/var/cache/apt/archives";
            Dir::Bin::apt-key "$prefix/bin/apt-key";
            Dir::Bin::bzip2 "$prefix/bin/bzip2";
            Dir::Bin::dpkg "$prefix/bin/dpkg";
            Dir::Bin::gzip "$prefix/bin/gzip";
            Dir::Bin::lzma "$prefix/bin/lzma";
            Dir::Bin::methods "$prefix/lib/apt/methods";
            Dir::Bin::xz "$prefix/bin/xz";
            Dir::Bin::zstd "$prefix/bin/zstd";
            Dir::Log "$prefix/var/log/apt";
            DPkg::Path "$prefix/bin:/system/bin:/system/xbin";
            DPkg::Options { "--admindir=$prefix/var/lib/dpkg"; };
            DPkg::Pre-Install-Pkgs { "$prefix/bin/bash $prefix/libexec/oneide-deb-rebase-hook"; };
            Acquire::https::CaInfo "$prefix/etc/tls/cert.pem";
        """.trimIndent()
        aptConfiguration.writeText(configuration, Charsets.UTF_8)
    }

    private fun writePackageRebaseHook(rootDirectory: File) {
        val obsoleteWrapper = File(rootDirectory, "libexec/oneide-dpkg")
        if (obsoleteWrapper.exists() && !obsoleteWrapper.delete()) {
            throw IOException("Unable to remove the obsolete dpkg wrapper.")
        }

        val hook = File(rootDirectory, "libexec/oneide-deb-rebase-hook")
        ensureDirectory(hook.parentFile
            ?: throw IOException("Invalid package rebase hook path."))

        val content = context.assets.open(DEB_REBASE_HOOK_ASSET).bufferedReader().use {
            it.readText()
        }
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .replace("@@PREFIX@@", prefixDirectory.absolutePath)
            .replace("@@APP_DATA_DIR@@", context.applicationInfo.dataDir)
            .replace("@@SOURCE_DATA_DIR@@", BOOTSTRAP_SOURCE_DATA_DIRECTORY)
        if (content.contains("@@")) {
            throw IOException("The package rebase hook contains an unresolved path placeholder.")
        }

        hook.writeText(content, Charsets.UTF_8)
        Os.chmod(hook.absolutePath, OWNER_READ_WRITE_EXECUTE)
    }

    /**
     * Rewrites the hardcoded Termux shell path inside apt's shared libraries to `/system/bin/sh`
     * (NUL-padded to the exact original length) so `DPkg::Pre-Install-Pkgs` hooks can spawn
     * without `/data/data/com.termux` existing on the device.
     */
    private fun relocateAptShellPaths(rootDirectory: File) {
        val source = "$BOOTSTRAP_SOURCE_DATA_DIRECTORY/files/usr/bin/sh\u0000".toByteArray(Charsets.US_ASCII)
        val targetPrefix = "/system/bin/sh\u0000".toByteArray(Charsets.US_ASCII)
        val replacement = ByteArray(source.size).also {
            System.arraycopy(targetPrefix, 0, it, 0, targetPrefix.size)
        }

        listOf("lib/libapt-pkg.so", "lib/libapt-private.so").forEach { relativePath ->
            val libraryFile = File(rootDirectory, relativePath)
            if (!libraryFile.isFile) return@forEach
            val bytes = libraryFile.readBytes()
            if (replaceFixedLengthBytes(bytes, source, replacement)) {
                libraryFile.writeBytes(bytes)
            }
        }
    }

    private fun installUpdateAlternatives(rootDirectory: File) {
        val binary = File(rootDirectory, "bin/update-alternatives")
        val originalBinary = File(rootDirectory, "bin/update-alternatives.real")

        if (binary.isFile && isElfFile(binary.readBytes())) {
            if (originalBinary.exists() && !originalBinary.delete()) {
                throw IOException("Unable to replace the previous update-alternatives binary.")
            }
            if (!binary.renameTo(originalBinary)) {
                throw IOException("Unable to preserve the update-alternatives binary.")
            }
        }
        if (!originalBinary.isFile) {
            throw IOException("The bootstrap is missing the update-alternatives binary.")
        }

        binary.writeText(updateAlternativesWrapper(prefixDirectory.absolutePath), Charsets.UTF_8)
        Os.chmod(binary.absolutePath, OWNER_READ_WRITE_EXECUTE)
    }

    private fun replaceFixedLengthBytes(
        buffer: ByteArray,
        pattern: ByteArray,
        replacement: ByteArray,
    ): Boolean {
        if (pattern.size != replacement.size || buffer.size < pattern.size) return false
        var modified = false
        var index = 0
        val limit = buffer.size - pattern.size
        while (index <= limit) {
            var matched = true
            for (offset in pattern.indices) {
                if (buffer[index + offset] != pattern[offset]) {
                    matched = false
                    break
                }
            }
            if (matched) {
                System.arraycopy(replacement, 0, buffer, index, replacement.size)
                modified = true
                index += pattern.size
            } else {
                index++
            }
        }
        return modified
    }

    private fun removeEmptyPlaceholderPrefix() {
        if (!prefixDirectory.exists()) return

        val allowedChildren = setOf("bin", "etc", "lib", "share", "var")
        val children = prefixDirectory.listFiles()
            ?: throw IOException("Unable to inspect the existing terminal prefix.")
        if (children.any { child ->
                child.name !in allowedChildren ||
                        !child.isDirectory ||
                        !child.listFiles().isNullOrEmpty()
            }) {
            throw IOException(
                "The existing terminal prefix contains files; refusing to replace it with the bootstrap.",
            )
        }

        children.forEach { child ->
            if (!child.delete()) {
                throw IOException("Unable to replace the existing terminal prefix.")
            }
        }
        if (!prefixDirectory.delete()) {
            throw IOException("Unable to replace the existing terminal prefix.")
        }
    }

    private fun isInstalled(directory: File): Boolean =
        listOf("bin/bash", "bin/pkg", "bin/apt", "bin/dpkg", "bin/dpkg-deb").all { relativePath ->
            File(directory, relativePath).let { it.isFile && it.canExecute() }
        }

    private fun normalizeArchivePath(path: String): String {
        val normalized = path.replace('\\', '/')
        if (normalized.isBlank() ||
            normalized.startsWith("/") ||
            normalized.matches(Regex("^[A-Za-z]:.*")) ||
            normalized.split('/').any { it == ".." }
        ) {
            throw IOException("Unsafe path in bootstrap archive.")
        }
        return normalized.split('/').filter { it.isNotEmpty() && it != "." }.joinToString("/")
    }

    private fun resolveArchiveFile(relativePath: String): File {
        val root = stagingDirectory.absoluteFile.toPath().normalize()
        val target = root.resolve(relativePath).normalize()
        if (target == root || !target.startsWith(root)) {
            throw IOException("Bootstrap archive path escapes the prefix.")
        }
        return target.toFile()
    }

    private fun isElfFile(bytes: ByteArray): Boolean =
        bytes.size >= 4 &&
                bytes[0] == 0x7f.toByte() &&
                bytes[1] == 'E'.code.toByte() &&
                bytes[2] == 'L'.code.toByte() &&
                bytes[3] == 'F'.code.toByte()

    private fun File.isShellScript(): Boolean =
        inputStream().use { input -> input.read() == '#'.code && input.read() == '!'.code }

    private fun ensureDirectory(directory: File) {
        if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory) {
            throw IOException("Unable to create terminal directory: ${directory.absolutePath}")
        }
    }

    private fun setExecutableIfNeeded(relativePath: String, file: File) {
        val executable = relativePath.startsWith("bin/") ||
                relativePath.startsWith("libexec/") ||
                relativePath == "lib/apt/apt-helper" ||
                relativePath.startsWith("lib/apt/methods/")
        val packageScript = relativePath.startsWith("var/lib/dpkg/info/") &&
                file.isShellScript()
        if ((executable || packageScript) && file.isFile) {
            Os.chmod(file.absolutePath, OWNER_READ_WRITE_EXECUTE)
        }
    }

    private companion object {
        private const val DEB_REBASE_HOOK_ASSET = "oneide-deb-rebase-hook.sh"
        private const val SYMLINKS_FILE = "SYMLINKS.txt"
        private const val SYMLINK_SEPARATOR = '←'
        private const val BOOTSTRAP_SOURCE_DATA_DIRECTORY = "/data/data/com.termux"
        private const val OWNER_READ_WRITE_EXECUTE = 0x1C0
        private const val MAX_ENTRIES = 10_000
        private const val MAX_SYMLINKS_BYTES = 2 * 1024 * 1024
        private const val MAX_TEXT_FILE_BYTES = 8 * 1024 * 1024L
        private const val MAX_UNPACKED_BYTES = 512 * 1024 * 1024L
        private const val ROOTFS_SETUP_MARKER = "oneide-rootfs-setup-v3"
    }
}