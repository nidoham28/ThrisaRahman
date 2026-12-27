package com.naira.assistant.sandbox.files

import com.naira.assistant.presentation.terminal.tool.result.ShellGrepMatch
import com.naira.assistant.presentation.terminal.tool.result.ShellGrepOptions
import com.naira.assistant.presentation.terminal.tool.result.ShellGrepResult
import com.naira.assistant.presentation.terminal.tool.result.ShellLimits
import com.naira.assistant.presentation.terminal.tool.result.output.ShellTextLines
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Glob and regex search over sandbox files that never leaves the sandbox. */
internal object SandboxFileSearch {

    suspend fun SandboxPathResolver.fileGlob(
        pattern: String,
        basePath: String,
        homeMountPath: String,
        depth: Int?,
    ): Pair<List<String>, Boolean> = withContext(Dispatchers.IO) {
        currentCoroutineContext().ensureActive()
        val virtualBase = basePath.ifBlank { homeMountPath }
        val base = resolveSandboxPath(virtualBase)
        val files = mutableListOf<String>()
        // null = legacy full recursion; <=0 = explicit unlimited; >=1 = max levels.
        val remaining = if (depth == null || depth <= 0) -1 else depth
        walkVirtualFiles(
            base.file, files, base.physicalRoot.canonicalPath, base.virtualRoot, remaining,
            virtualBasePath = virtualBase,
        )
        currentCoroutineContext().ensureActive()
        val matches = SandboxVirtualPaths.globMatch(files, pattern, virtualBase)
        matches.take(ShellLimits.FILE_GLOB_MAX_MATCHES) to
            (matches.size > ShellLimits.FILE_GLOB_MAX_MATCHES)
    }

    suspend fun SandboxPathResolver.fileGrep(
        pattern: String,
        basePath: String,
        homeMountPath: String,
        fileGlob: String,
        options: ShellGrepOptions,
    ): Result<ShellGrepResult> = withContext(Dispatchers.IO) {
        try {
            val regex = if (options.caseInsensitive) {
                Regex(pattern, RegexOption.IGNORE_CASE)
            } else {
                Regex(pattern)
            }
            val context = options.context.coerceIn(0, ShellLimits.GREP_MAX_CONTEXT_LINES)
            val virtualBase = basePath.ifBlank { homeMountPath }
            val base = resolveSandboxPath(virtualBase)
            val allFiles = mutableListOf<String>()
            walkVirtualFiles(
                base.file,
                allFiles,
                base.physicalRoot.canonicalPath,
                base.virtualRoot,
                virtualBasePath = virtualBase,
            )
            currentCoroutineContext().ensureActive()
            val files = if (fileGlob.isBlank()) allFiles else SandboxVirtualPaths.globMatch(allFiles, fileGlob, virtualBase)
            val matches = mutableListOf<ShellGrepMatch>()
            // Collect one extra match so truncated is exact rather than "hit the cap".
            val collectLimit = ShellLimits.FILE_GREP_MAX_MATCHES + 1
            var skippedLargeFiles = 0
            for (file in files) {
                currentCoroutineContext().ensureActive()
                if (matches.size >= collectLimit) break
                try {
                    val resolved = if (file.startsWith("/")) resolvePath(file) else resolvePath("/$file")
                    if (!resolved.isFile) continue
                    if (resolved.length() > ShellLimits.FILE_GREP_MAX_FILE_BYTES) {
                        skippedLargeFiles += 1
                        continue
                    }
                    val text = resolved.readText(Charsets.UTF_8)
                    // Skip binary files: a NUL byte in the content is the standard
                    // heuristic grep itself uses to avoid emitting garbage matches.
                    if (text.contains('\u0000')) continue
                    ShellTextLines.grep(file, text, regex, context, collectLimit, matches)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {}
            }
            Result.success(
                ShellGrepResult(
                    matches = matches.take(ShellLimits.FILE_GREP_MAX_MATCHES),
                    truncated = matches.size > ShellLimits.FILE_GREP_MAX_MATCHES,
                    skippedLargeFiles = skippedLargeFiles,
                ),
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

}
