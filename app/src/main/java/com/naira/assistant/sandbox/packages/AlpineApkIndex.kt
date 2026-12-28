package com.naira.assistant.sandbox.packages

import java.io.File

/** Parses the APKINDEX listing of available Alpine packages. */
internal object AlpineApkIndex {

    fun parse(
        indexFile: File,
        preferredPackages: Set<String> = emptySet(),
        repositoryBase: String = "",
    ): Pair<Map<String, FullPkgEntry>, Map<String, String>> {
        val result = mutableMapOf<String, FullPkgEntry>()
        val provides = mutableMapOf<String, List<String>>()
        val priorities = mutableMapOf<String, Int>()
        val soToPkg = mutableMapOf<String, String>()
        java.util.zip.GZIPInputStream(indexFile.inputStream()).use { gz ->
            org.apache.commons.compress.archivers.tar.TarArchiveInputStream(gz).use { tar ->
                var entry = tar.nextEntry
                while (entry != null) {
                    if (entry.name == "APKINDEX") {
                        val fields = mutableMapOf<Char, String>()
                        fun flushRecord() {
                            val name = fields['P'].orEmpty()
                            val version = fields['V'].orEmpty()
                            val provided = fields['p'].orEmpty()
                            if (name.startsWith("so:") && provided.isNotEmpty()) {
                                soToPkg[name] = provided
                            } else if (name.isNotEmpty() && version.isNotEmpty()) {
                                result[name] = FullPkgEntry(
                                    name,
                                    version,
                                    apkIndexWords(fields['D']),
                                    repositoryBase,
                                    checksum = fields['C'].orEmpty(),
                                    sizeBytes = fields['S']?.toLongOrNull() ?: 0L,
                                )
                                provides[name] = apkIndexWords(provided).map { it.substringBefore('=') }
                                priorities[name] = fields['k']?.toIntOrNull() ?: 0
                            }
                            fields.clear()
                        }
                        tar.readBytes().toString(Charsets.UTF_8).lineSequence().forEach { raw ->
                            val line = raw.trim()
                            if (line.isEmpty()) flushRecord()
                            else if (line.length >= 2 && line[1] == ':') fields[line[0]] = line.substring(2).trim()
                        }
                        flushRecord()
                    }
                    entry = tar.nextEntry
                }
            }
        }
        for ((name, aliases) in provides) {
            for (alias in aliases) {
                val previous = soToPkg[alias]
                val preferred = name in preferredPackages
                val previousPreferred = previous in preferredPackages
                val priority = priorities[name] ?: 0
                val previousPriority = priorities[previous] ?: 0
                val replace = when {
                    previous == null -> true
                    preferred != previousPreferred -> preferred
                    priority != previousPriority -> priority > previousPriority
                    else -> name < previous
                }
                if (replace) soToPkg[alias] = name
            }
        }
        return Pair(result, soToPkg)
    }

    fun apkIndexWords(value: String?): List<String> =
        value.orEmpty().split(Regex("\\s+")).filter(String::isNotEmpty)

}
