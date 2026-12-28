package com.naira.assistant.sandbox.packages

internal data class FullPkgEntry(
    val name: String,
    val version: String,
    val deps: List<String>,
    /** Repository base URL that owns this record, so the archive is fetched from the same index. */
    val repositoryBase: String = "",
    /** `C:` checksum and `S:` archive size from APKINDEX; used to verify the downloaded archive. */
    val checksum: String = "",
    val sizeBytes: Long = 0L,
)
