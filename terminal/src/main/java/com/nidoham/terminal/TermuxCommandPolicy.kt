package com.nidoham.terminal

object TermuxCommandPolicy {
    const val MAX_COMMAND_LENGTH = 2_048

    private val packageNamePattern = Regex("^[a-z0-9][a-z0-9+.-]{0,127}$")
    private val packageSpecPattern = Regex("^[a-z0-9][a-z0-9+.-]{0,127}(=[A-Za-z0-9.+:~_-]+)?$")
    private val forbiddenShellCharacters = setOf(';', '|', '&', '<', '>', '`', '$', '\\', '\n', '\r', '(', ')')

    private val blockedCommands = setOf(
        "adb",
        "builtin",
        "busybox",
        "chroot",
        "command",
        "dd",
        "doas",
        "env",
        "eval",
        "exec",
        "fastboot",
        "fdisk",
        "flash",
        "halt",
        "init",
        "iptables",
        "ip6tables",
        "losetup",
        "mkfs",
        "mount",
        "nc",
        "ncat",
        "netcat",
        "nice",
        "nsenter",
        "parted",
        "parallel",
        "poweroff",
        "reboot",
        "resetprop",
        "run-as",
        "sfdisk",
        "setprop",
        "socat",
        "shutdown",
        "su",
        "sudo",
        "sysctl",
        "tsu",
        "timeout",
        "umount",
        "unshare",
        "toybox",
        "xargs",
        "nohup",
    )
    private val blockedSecurityTools = setOf(
        "hydra",
        "masscan",
        "metasploit",
        "msfconsole",
        "nmap",
        "nikto",
        "sqlmap",
    )
    private val protectedSystemRoots = setOf(
        "apex",
        "bin",
        "boot",
        "dev",
        "etc",
        "proc",
        "product",
        "root",
        "sbin",
        "system",
        "sys",
        "usr",
        "vendor",
    )
    private val sensitiveDataRoots = setOf("data", "mnt", "sdcard", "storage")
    private val phoneInfoCommands = setOf(
        "dumpsys",
        "df",
        "free",
        "getprop",
        "id",
        "ip",
        "pm",
        "ps",
        "settings",
        "top",
        "uname",
        "uptime",
        "whoami",
    )
    private val scriptInterpreters = setOf(
        "bash",
        "dash",
        "fish",
        "ksh",
        "lua",
        "luajit",
        "node",
        "nodejs",
        "perl",
        "php",
        "python",
        "python2",
        "python3",
        "ruby",
        "sh",
        "zsh",
    )
    private val interpreterScriptExtensions = mapOf(
        "bash" to setOf("sh", "bash"),
        "dash" to setOf("sh"),
        "fish" to setOf("fish", "sh"),
        "ksh" to setOf("sh", "ksh"),
        "lua" to setOf("lua"),
        "luajit" to setOf("lua"),
        "node" to setOf("js", "mjs", "cjs"),
        "nodejs" to setOf("js", "mjs", "cjs"),
        "perl" to setOf("pl", "pm"),
        "php" to setOf("php"),
        "python" to setOf("py", "pyw"),
        "python2" to setOf("py", "pyw"),
        "python3" to setOf("py", "pyw"),
        "ruby" to setOf("rb"),
        "sh" to setOf("sh"),
        "zsh" to setOf("sh", "zsh"),
    )
    private val directScriptExtensions = setOf(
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
    private val packageManagerCommands = setOf("apt", "apt-get", "pkg")
    private val packageManagerActions = setOf(
        "autoremove",
        "clean",
        "dist-upgrade",
        "files",
        "full-upgrade",
        "info",
        "install",
        "list",
        "list-all",
        "list-installed",
        "purge",
        "remove",
        "reinstall",
        "search",
        "show",
        "update",
        "upgrade",
        "uninstall",
    )
    private val packageManagerFlags = setOf(
        "-q",
        "-qq",
        "-s",
        "-y",
        "--no-install-recommends",
        "--no-upgrade",
        "--quiet",
        "--simulate",
        "--installed",
        "--upgradable",
        "--yes",
    )
    private val packageSearchPattern = Regex("^[A-Za-z0-9._+ -]{1,128}$")
    private val blockedSecurityPackages = setOf(
        "hydra",
        "masscan",
        "metasploit",
        "nmap",
        "ncat",
        "netcat",
        "netcat-openbsd",
        "netcat-traditional",
        "nikto",
        "sqlmap",
        "socat",
    )
    private val lowRiskCommands = setOf(
        "cat",
        "cut",
        "date",
        "du",
        "echo",
        "file",
        "grep",
        "head",
        "ls",
        "mkdir",
        "printf",
        "pwd",
        "sort",
        "stat",
        "tail",
        "touch",
        "tr",
        "tree",
        "uniq",
        "wc",
        "which",
    )
    private val approvalCommands = setOf(
        "chmod",
        "chown",
        "cp",
        "curl",
        "find",
        "git",
        "ln",
        "mv",
        "perl",
        "ping",
        "python",
        "python2",
        "python3",
        "ruby",
        "scp",
        "sed",
        "sftp",
        "sh",
        "ssh",
        "tee",
        "wget",
        "xargs",
    )
    private val safeWorkspaceWriteCommands = setOf("mkdir", "touch")

    fun validationError(command: String): String? = assess(command).blockedReason

    fun requiresApproval(command: String): Boolean = assess(command).requiresApproval

    fun packageValidationError(packageName: String): String? = when {
        packageName in blockedSecurityPackages ->
            "Installing security-scanning or exploitation packages is blocked."
        !packageNamePattern.matches(packageName) ->
            "Use one valid Termux package name."
        else -> null
    }

    fun termuxPackageName(packageName: String): String? {
        if (packageValidationError(packageName) != null) return null
        return when (packageName) {
            "java" -> "openjdk-17"
            else -> packageName
        }
    }

    fun packageCommand(packageName: String, install: Boolean): String? {
        val termuxPackage = termuxPackageName(packageName) ?: return null
        val action = if (install) "install" else "uninstall"
        return "pkg $action -y $termuxPackage"
    }

    fun nonInteractiveCommand(command: String): String {
        val tokens = tokenize(command) ?: return command
        val executable = commandName(tokens.first())
        val action = tokens.getOrNull(1)
        if (executable !in packageManagerCommands ||
            action !in setOf(
                "install",
                "reinstall",
                "remove",
                "uninstall",
                "purge",
                "upgrade",
                "full-upgrade",
                "dist-upgrade",
                "autoremove",
            )
        ) {
            return command
        }
        if (tokens.drop(2).any { it in setOf("-y", "--yes") }) return command
        return "$command -y"
    }

    private fun assess(command: String): CommandAssessment {
        val tokens = tokenize(command) ?: return CommandAssessment(
            blockedReason = "Use one command at a time; shell chaining, expansion, and redirection are blocked.",
        )
        val executable = commandName(tokens.first())

        if (executable in blockedCommands ||
            executable in blockedSecurityTools ||
            executable.startsWith("mkfs.")
        ) {
            return CommandAssessment(blockedReason = "This root-level or security-sensitive command is blocked.")
        }
        if (hasBlockedWrapperTarget(executable, tokens)) {
            return CommandAssessment(blockedReason = "Root-level commands cannot be invoked through wrappers.")
        }
        if (tokens.any(::isParentTraversal)) {
            return CommandAssessment(blockedReason = "Parent-directory traversal is blocked.")
        }
        if (tokens.any(::isProtectedSystemPath)) {
            return CommandAssessment(blockedReason = "Commands targeting Android system or root paths are blocked.")
        }
        if (tokens.any(::isRootOption)) {
            return CommandAssessment(blockedReason = "Commands cannot change the system root or package database root.")
        }
        if (executable == "find" && "-exec" in tokens) {
            return CommandAssessment(blockedReason = "find -exec is blocked.")
        }
        if (executable in scriptInterpreters && hasInlineCodeOption(executable, tokens)) {
            return CommandAssessment(blockedReason = "Inline interpreter code is blocked; use a script file instead.")
        }
        if (executable in scriptInterpreters && !isScriptInvocation(executable, tokens)) {
            val versionOnly = tokens.drop(1).all { it in setOf("--version", "-v", "-V") }
            if (versionOnly) return CommandAssessment()
            return CommandAssessment(
                blockedReason = "Interactive shells and interpreters cannot run through this command tool.",
            )
        }
        if (isSafeWorkspaceScriptInvocation(executable, tokens)) {
            return CommandAssessment()
        }
        if (executable in setOf("cat", "grep", "head", "tail") &&
            (tokens.size == 1 || "-" in tokens.drop(1))
        ) {
            return CommandAssessment(blockedReason = "Commands waiting for interactive input are not supported.")
        }
        if (executable in setOf("nano", "vi", "vim", "less", "more", "top", "htop", "watch", "tmux", "screen")) {
            return CommandAssessment(blockedReason = "Interactive terminal programs must be run in the terminal session.")
        }
        if (executable == "tail" && tokens.drop(1).any { it == "-f" || it == "--follow" }) {
            return CommandAssessment(blockedReason = "Long-running follow commands are not supported by this tool.")
        }
        if (isBlockedSecurityPackageOperation(executable, tokens)) {
            return CommandAssessment(
                blockedReason = "Installing or running security-scanning and exploitation tools is blocked.",
            )
        }

        if (isPackageManagerOperation(executable, tokens)) {
            return CommandAssessment()
        }
        if (isPackageManagerCommand(executable, tokens)) {
            return CommandAssessment(
                blockedReason = "Use normal repository package operations and package names only.",
            )
        }
        if (executable == "dpkg-query" || executable == "dpkg") {
            if (tokens.drop(1).any { it in setOf("-W", "-l", "--list", "--show", "--get-selections") }) {
                return CommandAssessment()
            }
        }
        if (executable in phoneInfoCommands ||
            executable.startsWith("termux-") ||
            tokens.any(::isSensitiveDataPath) ||
            isScriptInvocation(executable, tokens) ||
            executable in approvalCommands ||
            tokens.any(::hasGlob)
        ) {
            return CommandAssessment(requiresApproval = true)
        }
        if (executable in safeWorkspaceWriteCommands && tokens.drop(1).isNotEmpty()) {
            return CommandAssessment()
        }
        if (executable in lowRiskCommands) {
            return CommandAssessment()
        }
        return CommandAssessment(requiresApproval = true)
    }

    private fun tokenize(command: String): List<String>? {
        if (command.isBlank() || command.length > MAX_COMMAND_LENGTH || '\u0000' in command) return null
        if (command.any { it in forbiddenShellCharacters }) return null

        val tokens = mutableListOf<String>()
        val token = StringBuilder()
        var quote: Char? = null
        var tokenStarted = false
        command.forEach { character ->
            when {
                quote != null && character == quote -> quote = null
                quote != null -> token.append(character)
                character == '\'' || character == '"' -> {
                    quote = character
                    tokenStarted = true
                }
                character.isWhitespace() -> {
                    if (tokenStarted) {
                        tokens += token.toString()
                        token.clear()
                        tokenStarted = false
                    }
                }
                else -> {
                    token.append(character)
                    tokenStarted = true
                }
            }
        }
        if (quote != null) return null
        if (tokenStarted) tokens += token.toString()
        return tokens.takeIf { it.isNotEmpty() }
    }

    private fun commandName(token: String): String =
        token.substringAfterLast('/').lowercase()

    private fun isParentTraversal(token: String): Boolean {
        val path = token.substringAfter('=', token)
        return path.split('/').any { it == ".." }
    }

    private fun isProtectedSystemPath(token: String): Boolean {
        val path = token.substringAfter('=', token)
        if (!path.startsWith('/')) return false
        val firstSegment = path.split('/').firstOrNull(String::isNotEmpty)
            ?.takeWhile { it.isLetterOrDigit() || it == '_' || it == '-' }
            ?.lowercase()
            ?: return true
        return protectedSystemRoots.any { root ->
            root == firstSegment || root.startsWith(firstSegment) || firstSegment.startsWith(root)
        }
    }

    private fun isSensitiveDataPath(token: String): Boolean {
        val path = token.substringAfter('=', token).lowercase()
        if (path.startsWith('~')) return true
        if (path.startsWith('/')) return true
        val pathSegments = path.split('/')
        return pathSegments.any { segment ->
            segment in sensitiveDataRoots ||
                    segment in setOf("dcim", "documents", "downloads", "movies", "music", "pictures")
        }
    }

    private fun isRootOption(token: String): Boolean {
        val option = token.substringBefore('=')
        return option in setOf(
            "--admindir",
            "--instdir",
            "--option",
            "--root",
            "--root-dir",
            "--root-prefix",
        ) || option == "-o"
    }

    private fun hasInlineCodeOption(executable: String, tokens: List<String>): Boolean {
        val options = when (executable) {
            "bash", "dash", "fish", "ksh", "sh", "zsh" -> setOf("-c", "--command")
            "node", "nodejs" -> setOf("-e", "--eval", "-p", "--print")
            "perl", "ruby" -> setOf("-e", "--eval")
            else -> setOf("-c")
        }
        return tokens.drop(1).any { token ->
            token in options ||
                    options.any { option -> token.startsWith(option) && token != option }
        }
    }

    private fun isScriptInvocation(executable: String, tokens: List<String>): Boolean {
        if (executable in scriptInterpreters) {
            return tokens.drop(1).any { argument ->
                isSupportedScriptPath(argument)
            }
        }
        return directScriptExtension(executable) != null
    }

    private fun isSafeWorkspaceScriptInvocation(executable: String, tokens: List<String>): Boolean {
        if (executable in scriptInterpreters) {
            val allowedExtensions = interpreterScriptExtensions[executable].orEmpty()
            return scriptArguments(executable, tokens).any { argument ->
                val extension = scriptPathExtension(argument)
                extension in allowedExtensions && isSafeWorkspacePath(argument)
            }
        }
        val extension = directScriptExtension(executable)
            ?: return false
        if (extension !in directScriptExtensions) return false
        val path = tokens.first()
        return path.startsWith("./") && isSafeWorkspacePath(path)
    }

    private fun scriptArguments(executable: String, tokens: List<String>): List<String> {
        val optionsWithValue = when (executable) {
            "python", "python2", "python3" -> setOf("-W", "-X")
            else -> emptySet()
        }
        val arguments = mutableListOf<String>()
        var index = 1
        while (index < tokens.size) {
            val token = tokens[index]
            if (token == "--") {
                arguments += tokens.drop(index + 1)
                break
            }
            if (token.startsWith("-")) {
                index += if (token in optionsWithValue) 2 else 1
                continue
            }
            arguments += token
            index++
        }
        return arguments
    }

    private fun isSupportedScriptPath(argument: String): Boolean {
        val extension = scriptPathExtension(argument) ?: return false
        return extension in directScriptExtensions
    }

    private fun scriptPathExtension(path: String): String? {
        val cleaned = path.substringBefore('=')
        if (cleaned.isEmpty() || cleaned.endsWith('/')) return null
        val name = cleaned.substringAfterLast('/')
        val dot = name.lastIndexOf('.')
        if (dot <= 0 || dot == name.lastIndex) return null
        return name.substring(dot + 1).lowercase()
    }

    private fun directScriptExtension(executable: String): String? {
        val dot = executable.lastIndexOf('.')
        if (dot <= 0 || dot == executable.lastIndex) return null
        return executable.substring(dot + 1).lowercase()
    }

    private fun isSafeWorkspacePath(path: String): Boolean {
        val cleaned = path.substringBefore('=')
        if (cleaned.isBlank()) return false
        if (cleaned.startsWith('/') || cleaned.startsWith('~')) return false
        val segments = cleaned.split('/')
        if (segments.any { it == ".." }) return false
        if (segments.any { it in sensitiveDataRoots }) return false
        return isSupportedScriptPath(cleaned)
    }

    private fun hasBlockedWrapperTarget(executable: String, tokens: List<String>): Boolean {
        if (executable !in setOf("busybox", "nice", "nohup", "parallel", "timeout", "toybox")) {
            return false
        }
        return tokens.drop(1).any { commandName(it) in blockedCommands }
    }

    private fun isBlockedSecurityPackageOperation(executable: String, tokens: List<String>): Boolean {
        if (executable !in packageManagerCommands || tokens.getOrNull(1) !in packageManagerActions) {
            return false
        }
        return tokens.drop(2).any { token ->
            token.substringBefore('=').lowercase() in blockedSecurityPackages
        }
    }

    private fun isPackageManagerCommand(executable: String, tokens: List<String>): Boolean =
        executable in packageManagerCommands && tokens.getOrNull(1) in packageManagerActions

    private fun isPackageManagerOperation(executable: String, tokens: List<String>): Boolean {
        if (executable !in packageManagerCommands) return false
        val action = tokens.getOrNull(1) ?: return false
        if (action !in packageManagerActions) return false
        val arguments = tokens.drop(2)
        if (action in setOf("update", "upgrade", "full-upgrade", "dist-upgrade", "clean", "autoclean", "autoremove")) {
            return arguments.all { it in packageManagerFlags }
        }
        if (action in setOf("list", "list-all", "list-installed")) {
            return arguments.all { it in packageManagerFlags || packageSpecPattern.matches(it) }
        }
        if (action == "search") {
            return arguments.isNotEmpty() &&
                    arguments.all { it in packageManagerFlags || packageSearchPattern.matches(it) }
        }
        return arguments.isNotEmpty() &&
                arguments.all { it in packageManagerFlags || packageSpecPattern.matches(it) }
    }

    private fun hasGlob(token: String): Boolean = token.any { it == '*' || it == '?' || it == '[' }

    private data class CommandAssessment(
        val blockedReason: String? = null,
        val requiresApproval: Boolean = false,
    )
}
