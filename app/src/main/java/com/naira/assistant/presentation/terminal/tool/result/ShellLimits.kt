package com.naira.assistant.presentation.terminal.tool.result

/** Size limits shared by the terminal shell and file tools; bytes unless the name says otherwise. */
internal object ShellLimits {

    const val FILE_READ_MAX_BYTES = 1_048_576L

    const val FILE_WRITE_MAX_BYTES = 1_048_576

    const val FILE_EDIT_MAX_BYTES = 16_777_216L

    const val FILE_GLOB_MAX_MATCHES = 1_000

    const val FILE_GREP_MAX_MATCHES = 500

    const val FILE_GREP_MAX_FILE_BYTES = 500L * 1024L

    const val FILE_GREP_MAX_CONTENT_CHARS = 500

    const val COMMAND_MAX_BYTES = 64 * 1024

    const val WORKDIR_MAX_BYTES = 32 * 1024

    const val COMMAND_OUTPUT_MAX_BYTES = 1 shl 20

    /** Maximum characters returned by one tool result (matches Naira's result budget). */
    const val RESULT_LENGTH_LIMIT = 100_000

    /** Maximum characters of plain text one terminal call sends to the model. */
    const val MODEL_TEXT_LENGTH_LIMIT = 48_000

    /** Maximum lines a head_lines/tail_lines selector may ask for. */
    const val OUTPUT_LINE_SELECTION_MAX = 5_000

    const val EDIT_MAX_OPERATIONS = 100

    const val GREP_MAX_CONTEXT_LINES = 10

    /** Version-control metadata directories that file search never descends into. */
    val FILE_SEARCH_SKIPPED_DIRS = setOf(".git", ".hg", ".svn")

}
