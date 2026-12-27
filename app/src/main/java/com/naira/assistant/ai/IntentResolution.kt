package com.naira.assistant.ai

/**
 * One reading of the newest user message, plus the tool signals that follow from it.
 *
 * Produced by [IntentResolver.resolve] before a chat turn starts, so a short or indirect
 * message ("torch", "battery dying", "and tomorrow?", "টর্চ জ্বালাও") still reaches the
 * right tool instead of forcing the user to restate the request in full sentences.
 *
 * @param message the user's message exactly as typed.
 * @param reading plain-language description of what the message most likely asks for.
 * @param searchQuery contextual text used to improve skill-guidance searches for terse or
 *        multilingual requests.
 * @param inferredTools exact registered tool names that informed [reading], highest priority
 *        first. Tool selection and invocation remain with the model.
 * @param interpretation line handed to the model for this turn, or `null` when the message
 *        already reads unambiguously and needs no note.
 */
data class ResolvedRequest(
    val message: String,
    val reading: String,
    val searchQuery: String,
    val inferredTools: List<String> = emptyList(),
    val interpretation: String? = null,
) {
    /** True when the resolver had to interpret the message rather than take it literally. */
    val isInterpreted: Boolean get() = interpretation != null
}

/**
 * Maps a user message onto the app's registered tools using deterministic rules.
 *
 * This is deliberately not a model call: it is cheap, offline, explainable, and unit tested.
 * It never selects or executes a tool — it only supplies context so the model can act on a short
 * request instead of asking the user to repeat it with complete detail.
 */
internal object IntentResolver {

    /** Messages at or below this word count are treated as terse when a capability is inferred. */
    private const val TERSE_WORD_LIMIT = 5

    /** Upper bound on tool hints per message: enough to disambiguate, small enough to stay cheap. */
    internal const val MAX_HINTS = 3

    fun resolve(current: String, previousUserTurn: String?): ResolvedRequest {
        val message = current.trim()
        val normalized = normalizeText(message)
        if (normalized.isEmpty()) {
            return ResolvedRequest(message = message, reading = message, searchQuery = message)
        }

        // A follow-up such as "same for mom" or "and tomorrow?" carries the previous request's
        // capability forward, otherwise the model has to ask the user what they mean.
        val carried = carriedCapability(normalized, previousUserTurn)
        val expanded = if (carried.isEmpty()) normalized else "$normalized $carried"

        val matched = IntentRule.catalog.filter { rule -> rule.matches(expanded) }
        val inferred = matched.distinctBy(IntentRule::tool).take(MAX_HINTS)

        val reading = inferred.firstOrNull()?.reading ?: message
        val searchQuery = buildList {
            add(expanded)
            inferred.forEach { rule ->
                add(rule.reading)
                add(rule.tool.replace('_', ' '))
            }
        }.joinToString(" ")

        return ResolvedRequest(
            message = message,
            reading = reading,
            searchQuery = searchQuery,
            inferredTools = inferred.map(IntentRule::tool),
            interpretation = interpretationFor(
                matched = inferred,
                asksForAction = message.hasActionVerb(),
                isTerse = tokenize(message).size <= TERSE_WORD_LIMIT,
                isFollowUp = carried.isNotEmpty(),
            ),
        )
    }

    /**
     * Returns the capability wording of the previous request when the current message can only
     * be understood relative to it, or an empty string otherwise.
     */
    private fun carriedCapability(normalized: String, previousUserTurn: String?): String {
        if (previousUserTurn.isNullOrBlank()) return ""
        if (!normalized.isFollowUp()) return ""

        val previousNormalized = normalizeText(previousUserTurn)
        if (previousNormalized.isEmpty()) return ""

        return IntentRule.catalog
            .filter { rule -> rule.matches(previousNormalized) }
            .distinctBy(IntentRule::tool)
            .take(MAX_HINTS)
            .joinToString(" ") { rule -> "${rule.reading} ${rule.tool.replace('_', ' ')}" }
    }

    /**
     * Only annotate the turn when a reading actually had to happen. A clear instruction
     * ("turn on the torch", "set an alarm for 6am") needs no note, so the prompt stays small
     * and the model is not nudged to second-guess an unambiguous command. A bare noun
     * ("torch", "battery", "টর্চ") is exactly the case that used to stall, so it always gets
     * one. Each branch completes the sentence "the message reads as: ...".
     */
    private fun interpretationFor(
        matched: List<IntentRule>,
        asksForAction: Boolean,
        isTerse: Boolean,
        isFollowUp: Boolean,
    ): String? {
        val primary = matched.firstOrNull() ?: return null
        if (asksForAction && !isFollowUp && matched.size == 1) return null
        return when {
            isFollowUp -> "${primary.reading}, and it continues what the user just asked for"
            isTerse -> "${primary.reading} (the detail is left out)"
            else -> primary.reading
        }
    }
}

/**
 * One deterministic message→capability mapping.
 *
 * @param tool exact registered tool name the wording implies.
 * @param reading plain-language description of the need behind the wording.
 * @param triggers lowercase words or short word groups that indicate [tool]. ASCII triggers
 *        match whole tokens ("torch" does not fire on "torches"); non-ASCII triggers match as
 *        substrings so inflected Bangla forms such as "টর্চটা" still count.
 */
private class IntentRule(
    val tool: String,
    val reading: String,
    triggers: List<String>,
) {
    private val triggers: List<String> = triggers.map { it.trim().lowercase() }
        .filter(String::isNotEmpty)

    /** True when the message names this capability in the words the rule expects. */
    fun matches(normalized: String): Boolean =
        triggers.any { trigger -> normalized.matchesPhrase(trigger) }

    companion object {
        /**
         * Ordered by specificity so alarm/reminder management is suggested for relevant requests.
         */
        val catalog: List<IntentRule> = listOf(
            IntentRule("set_timer", "set a timer", listOf(
                "set a timer", "timer", "countdown", "টাইমার",
            )),
            IntentRule("create_alarm", "set an alarm", listOf(
                "alarm", "wake me", "wake up at", "জাগাও", "জাগাবেন", "ঘুম থেকে",
                "এলার্ম", "অ্যালার্ম",
            )),
            IntentRule("list_alarms", "manage alarms", listOf(
                "my alarms", "list alarms", "show alarms",
            )),
            IntentRule("create_reminder", "set a reminder", listOf(
                "remind", "রিমাইন্ডার", "মনে করিয়ে", "মনে করান",
            )),
            IntentRule("list_reminders", "manage reminders", listOf(
                "my reminders", "list reminders", "reminder",
            )),
            IntentRule("create_note", "save a note", listOf(
                "take a note", "make a note", "save a note", "new note", "write a note",
                "নোট কর", "নোট লিখ",
            )),
            IntentRule("list_notes", "manage saved notes", listOf(
                "my notes", "list notes", "show notes", "নোটগুলো", "নোট দেখাও",
            )),
            IntentRule("live_weather_report", "check the weather", listOf(
                "weather", "forecast", "rain", "raining", "will it rain",
                "আবহাওয়া", "বৃষ্টি", "রোদ",
            )),
            IntentRule("control_flashlight", "a flashlight request", listOf(
                "flashlight", "torch", "lights on", "light on", "lights off", "light off",
                "turn on the light", "turn off the light", "dark", "power cut",
                "টর্চ", "টর্চলাইট", "লাইট", "আলো জ্বালাও", "আলো দাও", "অন্ধকার",
            )),
            IntentRule("control_wifi", "switch Wi-Fi", listOf(
                "wifi", "wi fi", "internet", "ওয়াইফাই", "ইন্টারনেট",
            )),
            IntentRule("control_bluetooth", "switch Bluetooth", listOf(
                "bluetooth", "ব্লুটুথ",
            )),
            IntentRule("open_quick_settings", "open quick settings", listOf(
                "quick settings",
            )),
            IntentRule("show_notification", "show a notification", listOf(
                "show notification", "show a notification", "post a notification",
                "send a notification", "ফোনে নোটিফিকেশন",
            )),
            IntentRule("capture_screen", "capture the screen", listOf(
                "screenshot", "screen shot", "capture screen", "স্ক্রিনশট",
            )),
            IntentRule("read_screen", "read what is on the screen", listOf(
                "read the screen", "on the screen", "স্ক্রিনে কী",
            )),
            IntentRule("list_installed_apps", "list the installed apps", listOf(
                "installed apps", "list apps", "which apps",
            )),
            IntentRule("open_app", "open an app", listOf(
                "open app", "open", "launch app", "launch", "start app", "খোলো", "ওপেন করো", "চালু করো",
            )),
            IntentRule("get_device_info", "check the device status", listOf(
                "battery", "charging", "storage", "device info", "phone info",
                "ব্যাটারি", "চার্জ", "স্টোরেজ",
            )),
            IntentRule("get_current_time", "tell the current time", listOf(
                "current time", "what time", "time is it", "today's date", "what date",
                "what day is it", "কয়টা বাজে", "সময় কত", "আজকের তারিখ", "আজ কী বার",
            )),
            IntentRule("compose_text_message", "draft a text message", listOf(
                "text message", "send a text", "send a message", "sms", "মেসেজ", "এসএমএস",
            )),
            IntentRule("find_email_contact", "find an email contact", listOf(
                "find email contact", "email address for", "email contact",
            )),
            IntentRule("share_text", "share text", listOf(
                "share this text", "share the text", "share this message",
            )),
            IntentRule("compose_email", "prepare an email", listOf(
                "email", "e mail", "mail", "ইমেইল", "মেইল",
            )),
            IntentRule("media_playback_control", "control playback", listOf(
                "play music", "play a song", "pause", "resume", "next song",
                "previous song", "গান", "সঙ্গীত", "বাজাও", "প্লে",
            )),
            IntentRule("media_volume_control", "change the volume", listOf(
                "volume", "louder", "quieter", "mute", "unmute", "ভলিউম", "জোরে", "আওয়াজ",
            )),
            IntentRule("control_phone_alert", "ring the phone", listOf(
                "find my phone", "ring the phone", "where is my phone", "phone is missing",
                "ফোন বাজাও", "ফোন কোথায়",
            )),
            IntentRule("get_live_cricket_scores", "check live cricket scores", listOf(
                "cricket", "live score", "match score", "ক্রিকেট", "ম্যাচ", "স্কোর",
            )),
            IntentRule("create_calendar_event", "add a calendar event", listOf(
                "meeting", "appointment", "schedule a", "book a", "মিটিং", "অ্যাপয়েন্টমেন্ট",
            )),
            IntentRule("list_calendar_events", "manage calendar events", listOf(
                "calendar", "ক্যালেন্ডার",
            )),
            IntentRule("long_press_screen", "long-press the screen", listOf(
                "long press",
            )),
            IntentRule("set_text", "enter text on the screen", listOf(
                "set text", "type on screen",
            )),
            IntentRule("scroll_screen", "scroll the screen", listOf(
                "scroll",
            )),
            IntentRule("swipe_screen", "swipe the screen", listOf(
                "swipe",
            )),
            IntentRule("navigate_back", "go back", listOf(
                "go back", "back button",
            )),
            IntentRule("navigate_home", "go home", listOf(
                "go home", "home screen",
            )),
            IntentRule("open_recents", "open recent apps", listOf(
                "recent apps",
            )),
            IntentRule("open_notifications", "open notifications", listOf(
                "notification shade",
            )),
            IntentRule("tap_screen", "control the phone screen", listOf(
                "tap screen", "tap the screen",
            )),
            IntentRule("get_media_status", "check media status", listOf(
                "media status", "what is playing", "what's playing", "is music playing",
            )),
            IntentRule("random_boolean", "flip a coin", listOf(
                "coin flip", "flip a coin", "yes or no", "heads or tails",
            )),
            IntentRule("random_picture", "pick a random photo", listOf(
                "random photo", "random picture", "surprise me with a photo",
            )),
            IntentRule("random_number", "pick a random number", listOf(
                "random number", "random",
            )),
            IntentRule("shell_exec", "run a Linux terminal command", listOf(
                "terminal", "shell command", "bash", "linux command", "command line",
                "run command", "run a command", "install package", "list files",
                "grep", "find files", "working directory", "টার্মিনাল", "শেল",
                "টার্মিনালে", "কমান্ড চালাও",
            )),
        )
    }
}

/**
 * Unambiguous continuation wording: these only make sense relative to the previous message,
 * so they always carry its capability forward.
 */
private val STRONG_FOLLOW_UP_MARKERS = listOf(
    "again", "same", "too", "also", "another", "one more", "instead",
    "tomorrow", "yesterday", "later",
    "আবার", "ওটাই", "সেটাই", "তাকেও", "এটাও", "আরেকটা", "কাল",
)

/**
 * Pronouns that continue a previous request only in a short message ("for him", "that one").
 * In a full sentence ("is it going to rain") they are ordinary grammar, not a follow-up.
 */
private val WEAK_FOLLOW_UP_MARKERS = listOf("it", "that", "this", "them", "him", "her")

/**
 * Verbs that make a message an explicit command. When one is present the user has already
 * said what they want, so no interpretation note is needed.
 */
private val ACTION_VERBS = listOf(
    "turn", "set", "start", "stop", "open", "close", "send", "read", "check", "show", "list",
    "play", "pause", "resume", "call", "ring", "remind", "add", "create", "make", "save",
    "write", "delete", "remove", "update", "change", "calculate", "capture", "take",
    "increase", "decrease", "enable", "disable", "switch",
    "জ্বালাও", "নেভাও", "দাও", "করো", "খোলো", "চালু", "বন্ধ", "পাঠাও", "দেখাও", "বলো",
)

private fun String.hasActionVerb(): Boolean {
    val tokens = tokenize(this)
    if (tokens.isEmpty()) return false
    return ACTION_VERBS.any { verb ->
        if (verb.isAscii()) tokens.contains(verb) else contains(verb)
    }
}

/** Whole-token match for ASCII text; substring match for scripts such as Bangla. */
private fun String.matchesPhrase(trigger: String): Boolean {
    if (trigger.isBlank()) return false
    if (!trigger.isAscii()) return contains(trigger)
    val triggerTokens = tokenize(trigger)
    if (triggerTokens.isEmpty()) return false
    return tokenize(this).containsAll(triggerTokens)
}

private fun String.isFollowUp(): Boolean {
    val tokens = tokenize(this)
    val strong = STRONG_FOLLOW_UP_MARKERS.any { marker ->
        if (marker.isAscii()) tokens.containsAll(tokenize(marker)) else contains(marker)
    }
    if (strong) return true

    val short = tokens.size <= SHORT_FOLLOW_UP_WORDS
    return short && WEAK_FOLLOW_UP_MARKERS.any { tokens.contains(it) }
}

/** A message this short with only a pronoun cannot stand on its own. */
private const val SHORT_FOLLOW_UP_WORDS = 4

private fun String.isAscii(): Boolean = all { it.code < 128 }

/**
 * Lowercases and strips punctuation so triggers match the way people actually type.
 * Combining marks (`\p{M}`) are kept on purpose: Bangla vowel signs and hasants are marks,
 * not letters, so dropping them would split "টর্চ" into pieces and break the match.
 */
private fun normalizeText(text: String): String = text
    .lowercase()
    .replace(Regex("[\u2018\u2019\u201C\u201D]"), "")
    .replace(Regex("[^\\p{L}\\p{M}\\p{N}]+"), " ")
    .trim()

private fun tokenize(text: String): List<String> = Regex("[\\p{L}\\p{M}\\p{N}]+")
    .findAll(text)
    .map { it.value }
    .toList()
