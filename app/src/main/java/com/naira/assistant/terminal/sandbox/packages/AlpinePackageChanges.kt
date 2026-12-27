package com.naira.assistant.terminal.sandbox.packages


/** Resolves which Alpine packages an install or upgrade adds, replaces or removes. */
internal object AlpinePackageChanges {

    /** Shared download closure for install and upgrade; apk validates the final transaction. */
    fun collect(
        requested: Collection<String>,
        packages: Map<String, FullPkgEntry>,
        providers: Map<String, String>,
        installed: Map<String, String>,
    ): Set<String> {
        val changes = linkedSetOf<String>()
        val visited = mutableSetOf<String>()
        fun collect(name: String) {
            if (!visited.add(name)) return
            val entry = packages[name] ?: return
            val installedVersion = installed[name]
            if (installedVersion == null || AlpineVersions.compare(entry.version, installedVersion) > 0) {
                changes.add(name)
            }
            for (dependency in entry.deps) {
                val dependencyName = dependency.takeWhile { it != '=' && it != '>' && it != '<' && it != '~' }
                if (dependencyName in packages) collect(dependencyName)
                else providers[dependencyName]?.let(::collect)
            }
        }
        requested.forEach(::collect)
        return changes
    }

}
