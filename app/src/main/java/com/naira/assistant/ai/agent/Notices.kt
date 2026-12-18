package com.naira.assistant.ai.agent

import com.naira.assistant.ai.chat.UIMessage
import com.naira.assistant.ai.chat.UIMessagePart

/**
 * Splits the [UIMessagePart.Notice] entries inside a message into user messages at their original positions;
 * call it last when assembling a request.
 *
 * A Notice in an assistant message was taken mid-round, so it only appears at the beginning or after a batch of
 * tools has finished executing. Splitting keeps the rounds consistent with what the model saw:
 * `[Tool, Notice, Text]` becomes assistant(tool_use) -> user(tool_result) -> user(notice) -> assistant(text).
 * A Notice taken when starting a new round is stored separately as a user message (see [UIMessage.isNoticeOnly]).
 *
 * Called by the caller when assembling a request rather than placed inside the agent loop: requests that bypass
 * [runAgent], such as compaction, need it too, otherwise the request prefix would not match.
 */
fun List<UIMessage>.expandNotices(): List<UIMessage> = flatMap { message ->
    if (message.parts.none { it is UIMessagePart.Notice }) {
        return@flatMap listOf(message)
    }
    buildList {
        val buffer = mutableListOf<UIMessagePart>()
        fun flush() {
            if (buffer.isNotEmpty()) add(message.copy(parts = buffer.toList()))
            buffer.clear()
        }
        message.parts.forEach { part ->
            if (part is UIMessagePart.Notice) {
                flush()
                add(UIMessage.user(part.text).copy(createdAt = message.createdAt, isSynthetic = true))
            } else {
                buffer.add(part)
            }
        }
        flush()
    }
}
