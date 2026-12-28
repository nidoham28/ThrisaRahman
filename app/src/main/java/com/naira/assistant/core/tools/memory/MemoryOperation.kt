package com.naira.assistant.core.tools.memory

/**
 * One memory change extracted by the model: which category to touch, how, and the content.
 *
 * The model chooses one or more categories for a fact (for example "always reply in Bangla"
 * can land in both `preferences` and `responses`) and one action:
 *
 * - [Action.INSERT] adds a new entry to the category, creating the category file when absent.
 * - [Action.UPDATE] replaces an existing entry matched by [match] (or [content] when omitted).
 * - [Action.REMOVE] deletes an existing entry matched by [match] (or [content]).
 * - [Action.MERGE] folds [content] into a similar existing entry, or inserts it when none fits.
 */
data class MemoryOperation(
    val category: String,
    val action: Action,
    val content: String = "",
    val match: String = "",
) {
    enum class Action(val wireName: String) {
        INSERT("insert"),
        UPDATE("update"),
        REMOVE("remove"),
        MERGE("merge"),
        ;

        companion object {
            fun fromWire(value: String?): Action? =
                entries.firstOrNull { it.wireName.equals(value?.trim(), ignoreCase = true) }
        }
    }
}
