package com.naira.assistant.sandbox.packages

/** Reads the percent out of apt-get's `Progress: [ 42%]` status lines. */
internal object AptProgress {
    private val percentRegex = Regex("""Progress:\s*\[\s*(\d+)%]""")
    private val progressLineRegex = Regex("""Progress:\s*\[\s*\d+%].*""")

    /** Whole percent 0..100 when [line] is an apt progress line, otherwise null. */
    fun percent(line: String): Int? =
        percentRegex.find(line)?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 100)

    /** True for a progress line, which updates the bar instead of the output log. */
    fun isProgressLine(line: String): Boolean = progressLineRegex.matches(line.trim())
}
