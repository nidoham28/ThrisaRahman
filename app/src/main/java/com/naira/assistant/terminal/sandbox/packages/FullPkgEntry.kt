package com.naira.assistant.terminal.sandbox.packages

internal data class FullPkgEntry(
    val name: String,
    val version: String,
    val deps: List<String>,
    /** Repository base URL that owns this record, so the archive is fetched from the same index. */
    val repositoryBase: String = "",
)
