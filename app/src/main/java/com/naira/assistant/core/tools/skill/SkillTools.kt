package com.naira.assistant.core.tools.skill

/**
 * Wire names of the five saved-skill tools, matching Agora's skill tools.
 *
 * Each name is also a registered independent [com.naira.assistant.tool.ManagedTool] in
 * `SkillManagement`; keeping the constants here lets the offer guidance and tests refer to the
 * exact wire contract without depending on the management class.
 */
object SkillTools {
    const val LIST = "skill_list"
    const val READ = "skill_read"
    const val CREATE = "skill_create"
    const val EDIT = "skill_edit"
    const val DELETE = "skill_delete"

    val ALL_TOOL_NAMES: List<String> = listOf(LIST, READ, CREATE, EDIT, DELETE)
}
