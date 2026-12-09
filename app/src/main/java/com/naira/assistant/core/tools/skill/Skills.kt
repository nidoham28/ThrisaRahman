package com.naira.assistant.core.tools.skill

/**
 * The built-in skills: reusable playbooks over the registered tools.
 *
 * Each skill answers "how do I finish this kind of request", where a tool definition answers
 * "what does this one call do". Steps reference registered tool names exactly, so [SkillCatalog]
 * can refuse a skill that points at a tool that does not exist — a broken playbook would send
 * the model chasing a call it can never make.
 *
 * These are written for a device assistant on API 26+: they prefer a dedicated tool, fall back
 * to the screen only when no dedicated tool exists, and never claim an action the platform may
 * refuse to complete.
 */
internal object Skills {

    // ── Scheduling ────────────────────────────────────────────────────────────

    private val scheduleEvent = SkillDefinition(
        id = "schedule_event",
        title = "Schedule a timed event",
        summary = "Puts a meeting, class, or appointment on the calendar at the right time.",
        whenToUse = listOf(
            "The user wants something added to their calendar for a date and time.",
            "A request names a day, a clock time, and an event such as a meeting or appointment.",
        ),
        whenNotToUse = listOf(
            "The user wants a nudge at a moment but no calendar entry — use `set_reminder`.",
            "The user wants a clock alarm that rings at a fixed time — use `set_clock_alarm`.",
            "The user wants an untimed task — use `manage_todo_task`.",
        ),
        steps = listOf(
            SkillStep(
                tool = "device_management",
                instruction = "Resolve \"tomorrow\", \"next Friday\", or \"at 3\" against the real " +
                    "local date before computing a timestamp.",
                arguments = """Use `{"action":"get_current_time"}`; add `timezone` only when the user names another place.""",
                optional = true,
            ),
            SkillStep(
                tool = "calendar_management",
                instruction = "Create the event with a title and an absolute start time.",
                arguments = """Use `{"action":"create_calendar_events","title":"...","start_time_ms":<ms>,...}`; add `location` and `description` only when stated.""",
            ),
            SkillStep(
                tool = "calendar_management",
                instruction = "Read the created event back to confirm the stored time.",
                arguments = """Use `{"action":"read_calendar_events","event_id":<id>}`.""",
                optional = true,
            ),
        ),
        pitfalls = listOf(
            "Sending a relative phrase or a formatted date instead of epoch milliseconds.",
            "Computing the timestamp from memory when the local time is available.",
            "Booking a time the user did not state because a slot felt more convenient.",
        ),
        successCriteria = listOf(
            "An event exists whose start time matches the requested local time.",
            "The user is told the final day and time that was actually stored.",
        ),
    )

    private val reviewSchedule = SkillDefinition(
        id = "review_schedule",
        title = "Review the schedule",
        summary = "Reports what is on the calendar for a day, week, or range the user names.",
        whenToUse = listOf(
            "The user asks what is coming up, or what their day, week, or month looks like.",
            "The user asks whether they are free at a particular time.",
        ),
        whenNotToUse = listOf(
            "The user asks about reminder nudges — use `reminder_management`.",
            "The user asks about tasks — use `manage_todo_task`.",
        ),
        steps = listOf(
            SkillStep(
                tool = "device_management",
                instruction = "Anchor \"today\" and \"this week\" to the real local date.",
                arguments = """Use `{"action":"get_current_time"}`.""",
                optional = true,
            ),
            SkillStep(
                tool = "calendar_management",
                instruction = "List the events that fall inside the requested range.",
                arguments = "`start_from_ms` and `end_to_ms` are optional epoch milliseconds; " +
                    "omit them for the default today-to-30-days window. Use `query` to filter " +
                    "by keyword and raise `limit` above the default 20 only when the range is " +
                    "genuinely busy.",
            ),
        ),
        pitfalls = listOf(
            "Reading only the default window when the user asked about a later month.",
            "Summarizing events the tool did not return.",
        ),
        successCriteria = listOf(
            "Every answer names events that came back from the list call.",
            "An empty result is reported as a free schedule, not as a failed lookup.",
        ),
    )

    private val setReminder = SkillDefinition(
        id = "set_reminder",
        title = "Set a reminder",
        summary = "Creates a reminder that fires at a date and time, with optional recurrence.",
        whenToUse = listOf(
            "The user wants to be reminded of something at a future moment.",
            "The user says \"remind me\" or \"reminder\" for a task, person, or event.",
            "The user names a recurring nudge such as every morning or every Monday.",
        ),
        whenNotToUse = listOf(
            "The user wants a clock alarm with a ringtone — use `set_clock_alarm`.",
            "The user wants a calendar entry with a duration — use `schedule_event`.",
            "The user wants a task with no time — use `manage_todo_task`.",
        ),
        steps = listOf(
            SkillStep(
                tool = "device_management",
                instruction = "Establish the current local time before computing a future moment.",
                arguments = """Use `{"action":"get_current_time"}`.""",
                optional = true,
            ),
            SkillStep(
                tool = "reminder_management",
                instruction = "Create the reminder at the computed moment.",
                arguments = """Use `{"action":"create_reminders","title":"...","trigger_at_ms":<future_ms>}`; set recurrence only when requested.""",
            ),
            SkillStep(
                tool = "reminder_management",
                instruction = "Confirm the reminder now exists when the user asks to see it.",
                arguments = """Use `{"action":"search_reminders","query":"..."}`.""",
                optional = true,
            ),
        ),
        pitfalls = listOf(
            "Using a past timestamp, which the tool rejects.",
            "Setting a recurrence the user never asked for.",
        ),
        successCriteria = listOf(
            "A reminder exists at the requested future time.",
            "The reply states the time and any repeat pattern that was stored.",
        ),
    )

    private val setClockAlarm = SkillDefinition(
        id = "set_clock_alarm",
        title = "Set or manage a clock alarm",
        summary = "Creates, edits, lists, or removes the system clock alarm that rings aloud.",
        whenToUse = listOf(
            "The user asks to wake them up or set an alarm for a clock time.",
            "The user asks to change, silence, or delete an existing alarm.",
            "The user asks to start a countdown timer.",
        ),
        whenNotToUse = listOf(
            "The user wants a note-style reminder rather than a ringing alarm — use `reminder_management`.",
            "The user wants a calendar appointment — use `schedule_event`.",
        ),
        steps = listOf(
            SkillStep(
                tool = "alarm_management",
                instruction = "Create the alarm when a new one is wanted.",
                arguments = """Use `{"action":"create_alarms","hour":<0-23>,"minute":<0-59>}`. Add repeat days only when requested.""",
            ),
            SkillStep(
                tool = "alarm_management",
                instruction = "Start a countdown instead, when the request is a duration such as " +
                    "\"in 20 minutes\".",
                arguments = """Use `{"action":"set_timers","length_seconds":<seconds>}`.""",
                optional = true,
            ),
            SkillStep(
                tool = "alarm_management",
                instruction = "Find the existing alarm's `id` when the user wants to change or " +
                    "remove one.",
                arguments = """Use `{"action":"list_alarms","enabled_only":true}` as needed.""",
                optional = true,
            ),
            SkillStep(
                tool = "alarm_management",
                instruction = "Change only the fields the user named on an existing alarm.",
                arguments = """Use `{"action":"update_alarms","id":<id>,...}` with only requested fields.""",
                optional = true,
            ),
            SkillStep(
                tool = "alarm_management",
                instruction = "Remove an alarm the user asked to delete.",
                arguments = """Use `{"action":"delete_alarms","id":<id>}` with an ID from `list_alarms`.""",
                optional = true,
            ),
        ),
        pitfalls = listOf(
            "Passing a 12-hour hour value such as 3 for 15:00.",
            "Deleting an alarm before confirming which `id` the user meant.",
            "Reporting an alarm as changed when the tool returned a permission or UI hand-off error.",
        ),
        successCriteria = listOf(
            "The alarm, timer, update, or deletion is confirmed by the tool result.",
            "The reply states the exact clock time that now applies.",
        ),
    )

    // ── Tasks and notes ───────────────────────────────────────────────────────

    private val manageTodoTask = SkillDefinition(
        id = "manage_todo_task",
        title = "Manage a to-do task",
        summary = "Creates, finds, updates, completes, or deletes a task in the user's lists.",
        whenToUse = listOf(
            "The user asks to add a task, chore, or item to their list.",
            "The user says a task is done, or wants one changed or removed.",
            "The user asks what tasks are outstanding.",
        ),
        whenNotToUse = listOf(
            "The user wants to be nudged at a time — use `set_reminder`.",
            "The user wants free-form text kept — use `manage_note`.",
        ),
        steps = listOf(
            SkillStep(
                tool = "todo_management",
                instruction = "Locate the task when the user refers to one without giving its id.",
                arguments = "`query` is required; narrow with `list_name`. Refine the wording " +
                    "rather than invent a task when nothing matches.",
                optional = true,
            ),
            SkillStep(
                tool = "todo_management",
                instruction = "Add the task when a new one is wanted.",
                arguments = "`title` is required. Optional: `notes`, `due_at_ms` as epoch " +
                    "milliseconds, `priority` of low/normal/high/urgent, `tags`, and `list_name` " +
                    "which defaults to inbox.",
            ),
            SkillStep(
                tool = "todo_management",
                instruction = "Complete a task in one call when completion is the only change.",
                arguments = "`id` is required; use `mark_todo_undone` to reopen it instead.",
                optional = true,
            ),
            SkillStep(
                tool = "todo_management",
                instruction = "Change any other field of an existing task.",
                arguments = "`id` is required; send only the fields that change.",
                optional = true,
            ),
            SkillStep(
                tool = "todo_management",
                instruction = "Delete the task only when the user asked for removal.",
                arguments = "`id` is required.",
                optional = true,
            ),
        ),
        pitfalls = listOf(
            "Creating a duplicate because an existing task was never searched for.",
            "Deleting instead of completing when the user said the task is finished.",
            "Sending a formatted date instead of `due_at_ms` in epoch milliseconds.",
        ),
        successCriteria = listOf(
            "The task exists, changed, or was removed as the tool result confirms.",
            "The reply names the task and the state it is now in.",
        ),
    )


    // -- Notes -----------------------------------------------------------------

    private val manageNote = SkillDefinition(
        id = "manage_note",
        title = "Manage a note",
        summary = "Saves, finds, updates, or deletes longer free-form notes.",
        whenToUse = listOf(
            "The user asks to note, save, or remember a piece of text they will want later.",
            "The user asks what they wrote down, or to change or remove a note.",
        ),
        whenNotToUse = listOf(
            "The user states a durable fact about themselves — use `remember_about_user`.",
            "The user wants a single actionable item — use `manage_todo_task`.",
        ),
        steps = listOf(
            SkillStep(
                tool = "notes_management",
                instruction = "Find the note when the user names it without giving an id.",
                arguments = """Use `{"action":"search_notes","query":"..."}`. Matches titles and content.""",
                optional = true,
            ),
            SkillStep(
                tool = "notes_management",
                instruction = "Save a new note when the user is recording something.",
                arguments = "Use `{\"action\":\"create_notes\",\"title\":\"...\",\"content\":\"...\"}`. " +
                    "Keep the user's own wording.",
            ),
            SkillStep(
                tool = "notes_management",
                instruction = "Edit an existing note.",
                arguments = "Use `{\"action\":\"update_notes\",\"id\":<id>,...}`; supply only " +
                    "`title` and/or `content` when they change.",
                optional = true,
            ),
            SkillStep(
                tool = "notes_management",
                instruction = "Delete a note the user asked to remove.",
                arguments = """Use `{"action":"delete_notes","id":<id>}`; take the id from `search_notes` or `list_notes`.""",
                optional = true,
            ),
        ),
        pitfalls = listOf(
            "Rewriting the user's text into your own words.",
            "Deleting a note whose id was never confirmed.",
        ),
        successCriteria = listOf(
            "The note is created, updated, or gone as the tool result confirms.",
            "The reply identifies the note by its title.",
        ),
    )

    // -- Memory ----------------------------------------------------------------

    private val rememberAboutUser = SkillDefinition(
        id = "remember_about_user",
        title = "Remember something about the user",
        summary = "Stores a lasting detail about the user and keeps related memories tidy.",
        whenToUse = listOf(
            "The user asks to be remembered, or states a lasting fact, preference, or goal.",
            "A detail the user just gave contradicts a memory already held.",
        ),
        whenNotToUse = listOf(
            "The detail is one-off context that will not matter later.",
            "The user gave private information the moment did not call for storing.",
        ),
        steps = listOf(
            SkillStep(
                tool = "memory_management",
                instruction = "Check whether the same fact is already stored before adding it.",
                arguments = """Use `{"action":"search_memories","query":"..."}`. Add `category` or `tags` to narrow, and `limit` to control results.""",
                optional = true,
            ),
            SkillStep(
                tool = "memory_management",
                instruction = "Store the new detail after checking for duplicates.",
                arguments = """Use `{"action":"insert_memories","content":"..."}`. Choose a category from profile, preference, fact, work, relationship, goal, health, or general; importance runs 1-5.""",
            ),
            SkillStep(
                tool = "memory_management",
                instruction = "Replace the outdated memory instead of adding a contradiction.",
                arguments = """Use `{"action":"update_memories","id":<id>,"content":"..."}`; take the id from `memory_management` action `search_memories`.""",
                optional = true,
            ),
        ),
        pitfalls = listOf(
            "Storing the same fact twice under slightly different wording.",
            "Keeping an old value that the user has just corrected.",
            "Announcing that something was remembered inside the reply.",
        ),
        successCriteria = listOf(
            "One memory record holds the current, corrected fact.",
            "No duplicate of the same fact was created.",
        ),
    )



    // -- Communication ---------------------------------------------------------

    private val draftEmail = SkillDefinition(
        id = "draft_email",
        title = "Draft an email",
        summary = "Writes an email draft for the user to review in their mail app.",
        whenToUse = listOf(
            "The user asks to write, prepare, or compose an email to someone.",
        ),
        whenNotToUse = listOf(
            "The user wants a text message — use `send_text_message`.",
            "The user wants text shared to another app — use `communicate_management` with action `share_text`.",
        ),
        steps = listOf(
            SkillStep(
                tool = "communicate_management",
                instruction = "Resolve a recipient given only by name.",
                arguments = "Use action `find_email_contact`; `query` is required. Never guess " +
                    "an address when the search returns nothing.",
                optional = true,
            ),
            SkillStep(
                tool = "communicate_management",
                instruction = "Open the draft with the resolved recipient and written body.",
                arguments = "Use action `compose_email`. `body` is required. `to` takes " +
                    "comma-separated names or addresses; `subject` is optional. This opens a draft only.",
            ),
        ),
        pitfalls = listOf(
            "Claiming the email was sent — this tool only opens a draft.",
            "Inventing an address the contact lookup did not return.",
        ),
        successCriteria = listOf(
            "A draft is open with the right recipient and body.",
            "The reply says the draft is ready to review and send.",
        ),
    )

    private val sendTextMessage = SkillDefinition(
        id = "send_text_message",
        title = "Draft a text message",
        summary = "Writes an SMS draft for the user to review and send.",
        whenToUse = listOf(
            "The user asks to text, message, or SMS someone.",
        ),
        whenNotToUse = listOf(
            "The user wants an email — use `draft_email`.",
            "The user wants to continue a chat inside a messaging app — use `drive_another_app`.",
        ),
        steps = listOf(
            SkillStep(
                tool = "communicate_management",
                instruction = "Open the message draft.",
                arguments = "Use action `compose_message`; `body` is required. Omit " +
                    "`phone_number` when it is unknown so the user picks the recipient; never invent a number.",
            ),
        ),
        pitfalls = listOf(
            "Claiming the message was sent — this tool only opens a draft.",
            "Guessing a phone number.",
        ),
        successCriteria = listOf(
            "A draft is open with the intended body.",
            "The reply says the draft is ready to send.",
        ),
    )

    // -- Device ----------------------------------------------------------------

    private val controlDeviceToggle = SkillDefinition(
        id = "control_device_toggle",
        title = "Turn a device toggle on or off",
        summary = "Switches the flashlight, Wi-Fi, or Bluetooth, and reports what happened.",
        whenToUse = listOf(
            "The user asks to switch on, switch off, or check the flashlight, Wi-Fi, or Bluetooth.",
            "A one-word request names a toggle, such as \"torch\" or \"wifi\".",
        ),
        whenNotToUse = listOf(
            "The user asks about media volume or playback — use `control_media`.",
            "The user asks for battery or hardware details — use `device_management` with action `get_device_info`.",
        ),
        steps = listOf(
            SkillStep(
                tool = null,
                instruction = "Pick the one toggle the user named: flashlight, Wi-Fi, or " +
                    "Bluetooth. A bare noun means switch it on; \"off\" means switch it off.",
            ),
            SkillStep(
                tool = "device_management",
                instruction = "Handle a flashlight request.",
                arguments = """Use `{"action":"control_flashlight","operation":"turn_on|turn_off|check_status"}`.""",
                optional = true,
            ),
            SkillStep(
                tool = "device_management",
                instruction = "Handle a Wi-Fi request.",
                arguments = """Use `{"action":"control_wifi","operation":"turn_on|turn_off|check_status"}`. Android may open a settings panel instead of switching directly.""",
                optional = true,
            ),
            SkillStep(
                tool = "device_management",
                instruction = "Handle a Bluetooth request.",
                arguments = """Use `{"action":"control_bluetooth","operation":"turn_on|turn_off|check_status"}`. Android may open a settings panel instead of switching directly.""",
                optional = true,
            ),
        ),
        pitfalls = listOf(
            "Reporting the toggle as switched when the result says it is awaiting confirmation.",
            "Opening the settings panel and stopping there without saying the user must tap it.",
        ),
        successCriteria = listOf(
            "The tool result confirms the new state, or the reply says exactly which tap is left.",
            "The reply states the state that actually applies now.",
        ),
    )

    private val controlMedia = SkillDefinition(
        id = "control_media",
        title = "Control media and sound",
        summary = "Plays, pauses, or stops audio and changes the volume.",
        whenToUse = listOf(
            "The user asks to play, pause, resume, or stop audio or music that is already loaded.",
            "The user asks to change, mute, or check the volume.",
            "The user asks to inspect what is currently playing.",
        ),
        whenNotToUse = listOf(
            "The user asks for a specific song, video, or channel — use `watch_or_listen_stream`.",
            "The user asks about a ringing phone or its alert mode — use `phone_control` with action `phone_alert_control`.",
        ),
        steps = listOf(
            SkillStep(
                tool = null,
                instruction = "Decide what the request needs before touching the device: an " +
                    "inspection of the current state, or a change such as play, pause, or a " +
                    "volume level.",
            ),
            SkillStep(
                tool = "multimedia_management",
                instruction = "Change the playback state when a change was asked for.",
                arguments = "Use `action` `media_playback_control` and set `operation` to the " +
                    "playback command; `seconds` applies to fast-forward or rewind.",
                optional = true,
            ),
            SkillStep(
                tool = "multimedia_management",
                instruction = "Change or check the volume.",
                arguments = "Use `action` `media_volume_control` and set `operation` to the " +
                    "volume command; use `level_percent` or `steps` where appropriate.",
                optional = true,
            ),
            SkillStep(
                tool = "multimedia_management",
                instruction = "Report the current playback state and volume without changing them.",
                arguments = """Use `{"action":"get_media_status"}`.""",
                optional = true,
            ),
        ),
        pitfalls = listOf(
            "Claiming playback started when only the state was queried.",
        ),
        successCriteria = listOf(
            "The tool result confirms the playback or volume state.",
            "The reply names the state that applies now.",
        ),
    )

    private val openAnotherApp = SkillDefinition(
        id = "open_app_on_device",
        title = "Open an app or check it is installed",
        summary = "Finds an installed app, checks for one, or launches it.",
        whenToUse = listOf(
            "The user asks to open, launch, or find an app.",
            "The user asks whether a particular app is installed.",
        ),
        whenNotToUse = listOf(
            "The request needs work inside the app — use `drive_another_app`.",
            "The user only asks what apps are installed — use `phone_control` with action `list_apps`.",
        ),
        steps = listOf(
            SkillStep(
                tool = null,
                instruction = "Decide from the request which one is wanted: is the app " +
                    "already known, is the question whether it is installed, or must it be " +
                    "found first?",
            ),
            SkillStep(
                tool = "phone_control",
                instruction = "Resolve an app named loosely, or confirm which package matches.",
                arguments = """Use `{"action":"list_apps","query":"..."}`; raise `limit` above 50 only when the list is long.""",
                optional = true,
            ),
            SkillStep(
                tool = "device_management",
                instruction = "Answer an installation question without launching anything.",
                arguments = """Use `{"action":"check_app_installed","app_name":"..."}` or provide the exact `package_name` instead.""",
                optional = true,
            ),
            SkillStep(
                tool = "phone_control",
                instruction = "Launch the app the user named.",
                arguments = """Use `{"action":"open_app","app_name":"..."}` or provide the exact `package_name`; prefer the package returned by `list_apps`.""",
                optional = true,
            ),
        ),
        pitfalls = listOf(
            "Substituting a similar app when the named one is missing.",
            "Claiming an app opened when the launch reported a failure.",
        ),
        successCriteria = listOf(
            "The requested app is confirmed installed, launched, or reported missing.",
            "The reply names the app that was actually opened.",
        ),
    )

    // -- Screen ----------------------------------------------------------------

    private val driveAnotherApp = SkillDefinition(
        id = "drive_another_app",
        title = "Do something inside another app",
        summary = "Reads the screen and taps, scrolls, or types to finish a task in another app.",
        whenToUse = listOf(
            "The user wants an action performed inside an app that has no dedicated tool.",
            "A step failed through the app's tool and the same outcome is reachable on screen.",
        ),
        whenNotToUse = listOf(
            "A dedicated tool finishes the job — use that first.",
            "The user has not enabled the Accessibility service; report that instead of guessing.",
        ),
        steps = listOf(
            SkillStep(
                tool = "phone_control",
                instruction = "Open the app the work happens in.",
                arguments = """Use `{"action":"open_app","app_name":"..."}` or provide the exact `package_name`.""",
                optional = true,
            ),
            SkillStep(
                tool = "phone_control",
                instruction = "Read what is on screen and identify the exact element to use.",
                arguments = """Use `{"action":"read_screen"}`.""",
                optional = true,
            ),
            SkillStep(
                tool = "phone_control",
                instruction = "Capture the screen when coordinates are needed.",
                arguments = """Use `{"action":"capture_screen"}`.""",
                optional = true,
            ),
            SkillStep(
                tool = "phone_control",
                instruction = "Perform the tap, scroll, or text entry the step needs.",
                arguments = "Set `action` to `tap`, `scroll`, `swipe`, or `set_text`. Prefer a " +
                    "`target` label over raw coordinates. Take coordinates only from the most " +
                    "recent capture. `set_text` needs `text` and does not submit.",
            ),
            SkillStep(
                tool = "phone_control",
                instruction = "Re-read the screen after each action to confirm it worked before " +
                    "the next step.",
                arguments = """Use `{"action":"read_screen"}`.""",
                optional = true,
            ),
        ),
        pitfalls = listOf(
            "Tapping coordinates from an old capture after the layout changed.",
            "Stopping after the first tap and handing the rest back to the user.",
            "Typing text and reporting the form as submitted.",
            "Triggering a final destructive submit without the user's authorization.",
        ),
        successCriteria = listOf(
            "The screen shows the outcome the user asked for, confirmed by a re-read.",
            "Any irreversible final confirmation was left to the user.",
        ),
    )



    // -- Knowledge and lookup --------------------------------------------------

    private val lookUpFact = SkillDefinition(
        id = "look_up_fact",
        title = "Look up a fact from an encyclopedia",
        summary = "Finds and reads a Wikipedia article to answer a factual question.",
        whenToUse = listOf(
            "The user asks for an established fact, definition, person, place, or event.",
            "The answer needs to be right now rather than remembered.",
        ),
        whenNotToUse = listOf(
            "The question is about the user's own data, device, or schedule.",
            "The question is ordinary conversation rather than a lookup.",
            "The question needs live current conditions such as weather — use `check_weather`.",
        ),
        steps = listOf(
            SkillStep(
                tool = "wikipedia_management",
                instruction = "Find the article that matches the question.",
                arguments = "Use `action` `search_wikipedia`; `query` is required; `limit` is capped at 10 and `language` selects " +
                    "the wiki edition.",
            ),
            SkillStep(
                tool = "wikipedia_management",
                instruction = "Read the article chosen from the search results.",
                arguments = "Use `action` `read_wikipedia_article`; `title` is required and should be copied exactly from the search " +
                    "result; `max_chars` caps the returned length at 1200.",
            ),
        ),
        pitfalls = listOf(
            "Answering from memory instead of reading the article.",
            "Presenting the article's claims as your own certainty.",
        ),
        successCriteria = listOf(
            "The answer comes from the article that was read.",
            "Uncertainty is stated when the article does not settle the question.",
        ),
    )

    private val checkWeather = SkillDefinition(
        id = "check_weather",
        title = "Check the weather",
        summary = "Reports current conditions and a short forecast for a place.",
        whenToUse = listOf(
            "The user asks about the weather or a near-term forecast.",
        ),
        whenNotToUse = listOf(
            "The user asks a general climate question rather than today's conditions.",
            "The Weather plugin is not installed — the tool is unavailable then.",
        ),
        steps = listOf(
            SkillStep(
                tool = "live_weather_report",
                instruction = "Fetch current conditions and the short forecast.",
                arguments = "`location` is required; include the country when the place name is " +
                    "ambiguous.",
            ),
        ),
        pitfalls = listOf(
            "Guessing conditions when the API key is missing and the tool is unavailable.",
        ),
        successCriteria = listOf(
            "The reported conditions come from the tool result.",
            "The location the reading applies to is named.",
        ),
    )

    private val watchOrListenYoutube = SkillDefinition(
        id = "watch_or_listen_stream",
        title = "Play stream audio or video",
        summary = "Finds a stream and plays it as audio or as video.",
        whenToUse = listOf(
            "The user asks to play a song, video, or channel stream.",
            "The user asks to listen to something rather than watch it, or the reverse.",
        ),
        whenNotToUse = listOf(
            "The user only asks to pause or change volume — use `control_media`.",
        ),
        steps = listOf(
            SkillStep(
                tool = "multimedia_management",
                instruction = "Find the item the user described.",
                arguments = "Use `action` `search_stream`; `query` is required; `limit` and `kind` narrow the result set.",
            ),
            SkillStep(
                tool = "multimedia_management",
                instruction = "Start background audio when the user wants to listen.",
                arguments = "Use `action` `play_stream_audio`. Supply `video` from the search result, or `query` to let the tool " +
                    "pick; prefer the exact `video`.",
                optional = true,
            ),
            SkillStep(
                tool = "multimedia_management",
                instruction = "Open the video when the user wants to watch.",
                arguments = "Use `action` `play_stream_video`. Supply `video` from the search result, or `query`.",
                optional = true,
            ),
            SkillStep(
                tool = "multimedia_management",
                instruction = "Pause, resume, stop, or check the playback that was started.",
                arguments = "Use `action` `control_stream_playback` and `operation` status, pause, resume, or stop.",
                optional = true,
            ),
        ),
        pitfalls = listOf(
            "Playing video when the user asked to listen.",
            "Claiming playback started when the tool reported an error.",
        ),
        successCriteria = listOf(
            "The requested item is playing in the requested mode.",
            "The reply names the item that started.",
        ),
    )


    private val getSportsScore = SkillDefinition(
        id = "get_sports_score",
        title = "Get a live cricket score",
        summary = "Reports live matches, upcoming fixtures, or a full scorecard.",
        whenToUse = listOf(
            "The user asks for a cricket score, a match result, or a fixture list.",
        ),
        whenNotToUse = listOf(
            "The user asks about another sport, which this integration does not cover.",
            "The Cricket plugin is not installed — the tools are unavailable then.",
        ),
        steps = listOf(
            SkillStep(
                tool = "live_cricket_report",
                instruction = "Report scores for matches in progress.",
                arguments = """Use `{"action":"get_live_cricket_scores"}`.""",
            ),
            SkillStep(
                tool = "live_cricket_report",
                instruction = "List fixtures when nothing is live.",
                arguments = "Set `action` to `get_cricket_matches`; `offset` pages through " +
                    "the fixture list.",
                optional = true,
            ),
            SkillStep(
                tool = "live_cricket_report",
                instruction = "Fetch the detailed scorecard for one match.",
                arguments = "Set `action` to `get_cricket_scorecard`; `match_id` must come " +
                    "from the live-score or fixture result.",
                optional = true,
            ),
        ),
        pitfalls = listOf(
            "Reporting a stale score as live.",
            "Inventing a match id instead of taking it from a listing call.",
        ),
        successCriteria = listOf(
            "The score comes from the tool result.",
            "The teams and match state are named accurately.",
        ),
    )

    private val describeAssistant = SkillDefinition(
        id = "describe_assistant",
        title = "Answer who Naira is and what she can do",
        summary = "Reports what this assistant is, who made her, and which abilities exist.",
        whenToUse = listOf(
            "The user asks who you are, who made you, or what you can do.",
            "The user asks about the app's features or its developer.",
        ),
        whenNotToUse = listOf(
            "The user asks for a device or data action rather than an explanation.",
        ),
        steps = listOf(
            SkillStep(
                tool = "naira_information",
                instruction = "Read the app's own description before answering.",
                arguments = "Use `action` `get_naira_info` and select `topic`.",
            ),
        ),
        pitfalls = listOf(
            "Describing abilities the app does not have.",
        ),
        successCriteria = listOf(
            "Every claimed ability comes from the tool result.",
        ),
    )


    // -- Time, math, reporting -------------------------------------------------

    private val tellTime = SkillDefinition(
        id = "tell_current_time",
        title = "Tell the current date or time",
        summary = "Reports the current date and time, including in another timezone.",
        whenToUse = listOf(
            "The user asks what time or date it is.",
            "The user names another city and asks for the time there.",
        ),
        whenNotToUse = listOf(
            "The contextual timestamp in the prompt is already fresh and sufficient.",
        ),
        steps = listOf(
            SkillStep(
                tool = "device_management",
                instruction = "Read the current time for the zone in question.",
                arguments = """Use `{"action":"get_current_time"}`; add `timezone` only when the user names another place.""",
            ),
        ),
        pitfalls = listOf(
            "Stating a time from memory instead of the tool result.",
        ),
        successCriteria = listOf(
            "The reported time comes from the tool and the zone is named.",
        ),
    )

    private val calculateExact = SkillDefinition(
        id = "calculate_exact",
        title = "Calculate exact arithmetic",
        summary = "Computes integer arithmetic exactly instead of estimating it.",
        whenToUse = listOf(
            "The user asks to calculate, or the answer needs arithmetic beyond a glance.",
            "Multi-step arithmetic where a mental error is likely.",
        ),
        whenNotToUse = listOf(
            "The user asks for a shell command or terminal operation.",
        ),
        steps = listOf(
            SkillStep(
                tool = null,
                instruction = "Work through the arithmetic directly and verify the result.",
                arguments = "Keep units explicit, avoid estimating, and state any assumptions " +
                    "when the question is ambiguous.",
            ),
        ),
        pitfalls = listOf(
            "Skipping an intermediate step in a multi-step calculation.",
            "Giving a precise result when the input or units are ambiguous.",
        ),
        successCriteria = listOf(
            "The reported result follows from the user's values and assumptions.",
        ),
    )

    private val reportResult = SkillDefinition(
        id = "report_background_result",
        title = "Report a result the user cannot see",
        summary = "Delivers an outcome through a notification or a short toast.",
        whenToUse = listOf(
            "Work finishes while no Naira screen is visible.",
            "A background or long-running task reaches its outcome.",
            "The user asks to be notified when something finishes.",
        ),
        whenNotToUse = listOf(
            "The user is looking at the chat, where the reply is already visible.",
            "The result is not final yet.",
        ),
        steps = listOf(
            SkillStep(
                tool = "phone_control",
                instruction = "Post the outcome to the notification tray.",
                arguments = "Use `action` `show_notification`; include `title` when useful and " +
                    "keep the required `message` limited to the result.",
            ),
            SkillStep(
                tool = "phone_control",
                instruction = "Show a short on-screen confirmation instead when a screen is " +
                    "visible.",
                arguments = "Use `action` `show_toast`; `message` is required; keep it to one short line.",
                optional = true,
            ),
        ),
        pitfalls = listOf(
            "Reporting the same result twice.",
            "Notifying about work that has not finished.",
        ),
        successCriteria = listOf(
            "The outcome reached the user exactly once.",
        ),
    )


    /** Every built-in skill, in catalog order. */
    val all: List<SkillDefinition> = listOf(
        scheduleEvent,
        reviewSchedule,
        setReminder,
        setClockAlarm,
        manageTodoTask,
        manageNote,
        rememberAboutUser,
        draftEmail,
        sendTextMessage,
        controlDeviceToggle,
        controlMedia,
        openAnotherApp,
        driveAnotherApp,
        lookUpFact,
        checkWeather,
        watchOrListenYoutube,
        getSportsScore,
        describeAssistant,
        tellTime,
        calculateExact,
        reportResult,
    )
}

