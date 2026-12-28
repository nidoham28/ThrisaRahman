package com.naira.assistant.core.tools.memory

/**
 * Wire names of the saved-memory tools.
 *
 * Each name is also a registered independent [com.naira.assistant.tool.ManagedTool] in
 * `MemoryManagement`; keeping the constants here lets the offer guidance and tests refer to the
 * exact wire contract without depending on the management class.
 */
object MemoryTools {
    const val LIST = "memory_list"
    const val READ = "memory_read"
    const val WRITE = "memory_write"
    const val EDIT = "memory_edit"
    const val DELETE = "memory_delete"
    const val REMEMBER = "memory_remember"

    val ALL_TOOL_NAMES: List<String> = listOf(LIST, READ, WRITE, EDIT, DELETE, REMEMBER)
}
