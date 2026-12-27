package com.naira.assistant.terminal.sandbox.jobs

import kotlinx.coroutines.Job

/** One job in memory: its persisted record plus the live execution state that is never saved. */
internal class SandboxJobEntry(
    var record: SandboxJobRecord,
    var output: SandboxJobOutput? = null,
) {
    var job: Job? = null
    var checkpointNanos = 0L
    var persistenceFailure: String? = null
}
