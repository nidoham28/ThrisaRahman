package com.naira.assistant.core.prompt.user

import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/**
 * The current user's profile data passed to the system prompt.
 *
 * Every field is data about the signed-in user and their environment, never engine or character
 * policy. [build] renders that data as plain text; [com.naira.assistant.core.prompt.Instructions]
 * places the output inside its `<user>` block. Missing values render as explicit placeholders
 * instead of invented data, and optional contact fields appear only when the account has them.
 */
data class User(
    var username: String? = null,
    var gender: String? = null,
    var email: String? = null,
    var phoneNumber: String? = null,
) {
    /**
     * Renders the user profile as plain text.
     *
     * [currentDateTime] is formatted as an ISO zoned date-time and its zone id is listed so the
     * model can read dates in the user's timezone and call a time tool when it needs an exact
     * value.
     */
    fun build(currentDateTime: ZonedDateTime = ZonedDateTime.now()): String = buildList {
        add("name: ${username?.takeIf(String::isNotBlank) ?: "Not specified"}")
        add("gender: ${gender?.takeIf(String::isNotBlank) ?: "Not specified"}")
        email?.takeIf(String::isNotBlank)?.let { add("email: $it") }
        phoneNumber?.takeIf(String::isNotBlank)?.let { add("phone: $it") }
        add("local time: ${currentDateTime.format(DateTimeFormatter.ISO_ZONED_DATE_TIME)}")
        add("timezone: ${currentDateTime.zone.id}")
    }.joinToString("\n")
}
