package com.naira.assistant.sandbox.packages

import com.naira.assistant.sandbox.download.DownloadProgress
import java.io.File

/** Downloads and merges the APKINDEX of every repository the mirror publishes. */
internal class AlpineIndexFetcher(
    private val repositories: List<String>,
    private val cacheDir: File,
    private val downloads: AlpineDownloads = AlpineDownloads(),
) {
    /**
     * Returns the newest entry of each package and the real package behind each virtual name.
     * Alpine splits its archive between `main` and `community`; `py3-pip`, `npm` and most language
     * tooling live in `community`, so both indexes are read.
     */
    suspend fun fetch(
        installed: Set<String>,
        onProgress: (String) -> Unit,
        onDownloadProgress: (DownloadProgress?) -> Unit = {},
    ): Pair<Map<String, FullPkgEntry>, Map<String, String>> {
        onProgress("Fetching package index...")
        cacheDir.mkdirs()
        val packages = mutableMapOf<String, FullPkgEntry>()
        val providers = mutableMapOf<String, String>()
        repositories.forEach { base ->
            val index = File(cacheDir, "APKINDEX-${base.substringAfterLast('/')}.tar.gz")
            try {
                downloads.fetch(
                    "$base/aarch64/APKINDEX.tar.gz", index,
                    onProgress = onProgress, onDownloadProgress = onDownloadProgress,
                )
                val (repositoryPackages, repositoryProviders) =
                    AlpineApkIndex.parse(index, preferredPackages = installed, repositoryBase = base)
                repositoryPackages.forEach { (name, entry) ->
                    val existing = packages[name]
                    // A newer version wins; on a tie the earlier repository (main) keeps the record.
                    if (existing == null ||
                        AlpineVersions.compare(entry.version, existing.version) > 0
                    ) {
                        packages[name] = entry
                    }
                }
                repositoryProviders.forEach { (alias, name) -> providers.putIfAbsent(alias, name) }
            } finally {
                index.delete()
            }
        }
        return packages to providers
    }
}
