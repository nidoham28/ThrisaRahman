# package com.naira.assistant.tool

# Naira Assistant Tool System

A lightweight, provider-agnostic Kotlin tool framework for defining JSON-Schema capabilities, grouping related sub-actions into a single tool, and safely dispatching model tool calls.

## Architecture Overview

| Component | Package | Purpose |
| :--- | :--- | :--- |
| `Tool` | `com.naira.assistant.tool.domain` | Core interface for any capability exposed to the model |
| `tool(...)` | `com.naira.assistant.tool.domain` | Factory function for stateless, single-action tools |
| `actionTool(...)` | `com.naira.assistant.tool.domain` | DSL builder for multi-action tools routed via `"action"` |
| `ToolSchema` | `com.naira.assistant.tool.domain` | Ordered JSON-Schema builders for tool parameters |
| `ToolSpec` | `com.naira.assistant.tool.domain` | Wire-agnostic tool declaration sent to model providers |
| `ToolCall` | `com.naira.assistant.tool.domain` | Model-requested invocation with raw and parsed JSON arguments |
| `ToolRegistry` | `com.naira.assistant.tool` | Built-in app `ToolSpec` catalog and an independent deduplicating registry with defensive `invoke(...)` handling |

---

## 1. JSON Schema Builders (`ToolSchema`)

`ToolSchema` preserves property insertion order (`LinkedHashMap`) so generated schemas remain deterministic across logs and provider requests.

| Builder | JSON Schema Output | Notes |
| :--- | :--- | :--- |
| `ToolSchema.objectSchema(vararg properties, required, description)` | `{"type":"object","properties":{...},"required":[...]}` | Supports both `vararg` pairs and `Map<String, JsonValue>` |
| `ToolSchema.noArguments()` | `{"type":"object","properties":{}}` | Default schema for `Tool.parametersSchema` |
| `ToolSchema.string(description, values)` | `{"type":"string","enum":[...]}` | Omit `values` for free-form strings |
| `ToolSchema.integer(description)` | `{"type":"integer"}` | Whole numbers only |
| `ToolSchema.number(description)` | `{"type":"number"}` | Any finite decimal |
| `ToolSchema.boolean(description)` | `{"type":"boolean"}` | True/false flags |
| `ToolSchema.array(items, description)` | `{"type":"array","items":{...}}` | Pass any `ToolSchema` builder as `items` |

### Nested Schema Example

```kotlin
val reminderSchema = ToolSchema.objectSchema(
    "title" to ToolSchema.string("Short reminder title."),
    "priority" to ToolSchema.string("Urgency level.", values = listOf("low", "medium", "high")),
    "tags" to ToolSchema.array(
        items = ToolSchema.string("Tag name."),
        description = "Optional labels for grouping.",
    ),
    required = listOf("title"),
)
```

---

## 2. Defining Tools

### Single-Action Tool (`tool`)

Use `tool(...)` for simple, stateless capabilities that do not require subclassing:

```kotlin
val weatherTool = tool(
    name = "weather",
    description = "Reports the forecast for a city.",
    parameters = ToolSchema.objectSchema(
        "city" to ToolSchema.string("City name, e.g. \"Dhaka\"."),
        "days" to ToolSchema.integer("Forecast length in days."),
        required = listOf("city"),
    ),
) { arguments ->
    val city = arguments.field("city").asStringOrNull()
        ?: return@tool "Error: 'city' is required."
    val days = arguments.field("days").asIntOrNull() ?: 1
    fetchForecast(city, days)
}
```

### Multi-Action Tool (`actionTool`)

Use `actionTool(...)` when a domain has several related operations (such as phone UI automation, file management, or media playback). Instead of registering a separate tool for every operation, `actionTool`:

1. Merges all action parameters into one flat `object` schema (compatible with Gemini, OpenAI, Claude, and local models without `oneOf`).
2. Exposes `"action"` as a required string `enum`.
3. Appends a concise summary of each action and its required fields to the tool description.
4. Validates `"action"` and per-action `required` fields at runtime before dispatching to the matching handler.

```kotlin
val phoneControl = actionTool(
    name = "phone_control",
    description = "Inspects and interacts with the Android screen.",
) {
    action(
        name = "read_screen",
        description = "Returns the current UI hierarchy text and clickable elements.",
    ) { _ ->
        readCurrentScreen()
    }

    action(
        name = "tap",
        description = "Taps at screen coordinates.",
        "x" to ToolSchema.integer("X coordinate in pixels (used by tap, long_press)."),
        "y" to ToolSchema.integer("Y coordinate in pixels (used by tap, long_press)."),
        required = listOf("x", "y"),
    ) { args ->
        val x = args.field("x").asIntOrNull() ?: return@action "Error: 'x' must be an integer."
        val y = args.field("y").asIntOrNull() ?: return@action "Error: 'y' must be an integer."
        performTap(x, y)
    }

    action(
        name = "long_press",
        description = "Long-presses at screen coordinates.",
        "x" to ToolSchema.integer("X coordinate in pixels (used by tap, long_press)."),
        "y" to ToolSchema.integer("Y coordinate in pixels (used by tap, long_press)."),
        "duration_ms" to ToolSchema.integer("Hold duration in milliseconds (default 600)."),
        required = listOf("x", "y"),
    ) { args ->
        val x = args.field("x").asIntOrNull() ?: return@action "Error: 'x' must be an integer."
        val y = args.field("y").asIntOrNull() ?: return@action "Error: 'y' must be an integer."
        val duration = args.field("duration_ms").asIntOrNull() ?: 600
        performLongPress(x, y, duration)
    }
}
```

### Stateful Tool (Implementing `Tool` Directly)

Implement the `Tool` interface directly when a tool needs constructor-injected dependencies, caches, or lifecycle state:

```kotlin
class ContactsTool(private val repo: ContactsRepository) : Tool {
    override val name = "contacts"
    override val description = "Looks up saved contacts by name."
    override val parametersSchema = ToolSchema.objectSchema(
        "query" to ToolSchema.string("Name or partial match."),
        required = listOf("query"),
    )

    override suspend fun invoke(arguments: JsonValue): String {
        val query = arguments.field("query").asStringOrNull()
            ?: return "Error: 'query' is required."
        return repo.search(query).joinToString("\n")
    }
}
```

---

## 3. Registering & Invoking Tools (`ToolRegistry`)

Register tools once and pass `specs()` to your model provider:

```kotlin
val registry = ToolRegistry.of(
    weatherTool,
    phoneControl,
    ContactsTool(contactsRepo),
)

// Send tool declarations to the model
val toolSpecs: List<ToolSpec> = registry.specs()

// Execute a model tool call
val call = ToolCall(
    id = "call_1",
    name = "phone_control",
    arguments = """{"action":"tap","x":540,"y":1200}""",
)
val result: String = registry.invoke(call)
```

The app's built-in `ToolSpec` catalog is owned by the same `ToolRegistry` type and is available through its companion (`ToolRegistry.definitions`, `ToolRegistry.find(...)`). Single-action declarations remain in `core.tools.definition`; grouped management schemas live in `tool/builtin`; executors and dispatch policy remain in `core.tools`.

The app's `notes_management` tool is declared by `tool/builtin/NotesManagement.kt` and exposes `create_notes`, `read_notes`, `update_notes`, `delete_notes`, `list_notes`, and `search_notes` actions through the `NotesStore` callback. `tool/database/SqliteNotesStore.kt` adapts it to `NoteRepository`.

Todo and calendar features are also consolidated under `todo_management` and `calendar_management`. Todo actions use `TodoStore` with `SqliteTodoStore`; calendar actions use `CalendarStore` with `AndroidCalendarStore`.

Reminder and alarm actions are consolidated under `reminder_management` and `alarm_management`. `RepositoryReminderStore` delegates reminder operations to the existing Supabase-backed repository/executor, while `AndroidAlarmStore` preserves the alarm repository and Android Clock handoff behavior.

Time, device information, device toggles, and app installation checks are consolidated under `device_management` in `tool/builtin/DeviceManagement.kt`, with actions `get_current_time`, `get_device_info`, `control_flashlight`, `control_bluetooth`, `control_wifi`, and `check_app_installed`. Its `action` selects the operation; flashlight, Bluetooth, and Wi-Fi sub-actions use `operation`.

Screen access, installed-app listing and launch, phone alerts, and notifications are consolidated under `phone_control` in `tool/builtin/PhoneControl.kt`. Its actions include `read_screen`, `tap`, `long_press`, `set_text`, `scroll`, `swipe`, `back`, `home`, `recents`, `notifications`, `quick_settings`, `list_apps`, `open_app`, `capture_screen`, `phone_alert_control`, and `show_notification`. `ToolCallDispatcher` maps the action variants to the existing Android-aware executors; screen actions require Accessibility access and notification delivery requires notification permission.

Media playback, media volume, and current media status are consolidated under `multimedia_management` in `tool/builtin/MultimediaManagement.kt`. Use `action` to choose `media_playback_control`, `media_volume_control`, or `get_media_status`; playback and volume operations are passed through `operation`.

Current weather and short forecasts use `live_weather_report` in `tool/builtin/LiveWeatherReport.kt`; the tool remains gated by the Weather plugin and requires a location. Cricket scores, fixtures, and scorecards are consolidated under `live_cricket_report` in `tool/builtin/LiveCricketReport.kt` and remain gated by the Cricket plugin. The current CricAPI integration does not provide a separate news feed. Random numbers, boolean/coin-flip results, and random local photos are consolidated under `random_management` in `tool/builtin/RandomManagement.kt`; local photo access is required only for its `random_picture` action.

The YouTube content search tool is named `search_stream`; it remains YouTube-only and is defined alongside the other NewPipe tools in `core/tools/definition/NewPipeToolDefinition.kt`.

Email contact lookup, email drafts, text-message drafts, and text sharing are consolidated under `communicate_management` in `tool/builtin/CommunicateManagement.kt`. Its actions are `find_email_contact`, `compose_email`, `compose_message`, and `share_text`; in particular, use `compose_message` for the SMS draft action. The manager routes to `CommunicationToolExecutor`, and these actions open drafts or a Sharesheet rather than sending messages.

The on-device Linux terminal is `terminal_management` in `presentation/terminal/tool/TerminalToolBlueprint.kt`: shell commands and durable jobs (`shell_list`, `shell_exec`, `shell_job_list`, `shell_job_get`, `shell_job_wait`, `shell_job_stop`) and sandbox file tools (`file_read`, `file_write`, `file_edit`, `file_multi_edit`, `file_glob`, `file_grep`), all routed by `presentation/terminal/tool/TerminalToolExecutor.kt` against the PRoot sandbox in `sandbox/`. Everything terminal-related lives under `com.naira.assistant.sandbox` and `com.naira.assistant.presentation.terminal`. Four rules are specific to it:

- **Offered only when usable.** `CommandExecution.definitionsFor` hides the tool until the user turns on Settings → Terminal → Local Terminal, and always hides it on a device without the bundled `arm64-v8a` PRoot binaries (`TerminalOffer.availability`).
- **Approval is the tool's contract, not the caller's.** `TerminalAction.needsUserApproval` is the single list of actions that need on-screen approval. The chat agent runner asks before running them; a caller with no approval step must construct `ToolCallDispatcher(approvalsEnabled = false)`, which refuses those actions instead of running them unapproved.
- **Errors are results.** A tool-side timeout or a sandbox that is not installed comes back as a JSON error envelope the model can act on; `CancellationException` from the caller is still rethrown.
- **Isolation is one user setting, enforced in one place.** Settings → Terminal → Sandbox (on by default) confines the terminal: nothing outside the Linux environment and `/home/naira` is reachable. Turning it off asks for the storage permission, and only when both are true does `SharedStorageMount.hostDir()` mount the device's shared storage at `/mnt/shared`. The PRoot bind mount and the file tools share that gate, so neither can bypass it; `shell_list` reports the outcome in its `access` field. Turning Sandbox back on stops every running job (`SandboxManager.stopAllJobs`), because a job started with full access would keep its mount until it ends.

### Defensive Execution Guarantees

- **Deduplication:** Duplicate tool names are ignored on construction; registration order always wins.
- **Blank Arguments:** Empty or whitespace-only `ToolCall.arguments` are treated as `{}` so no-argument tools succeed reliably.
- **Graceful Errors:** Unknown tool names, malformed JSON, missing required fields, and non-cancellation exceptions return clear `"Error: ..."` strings so the model can self-correct on the next turn.
- **Cancellation Safety:** `CancellationException` is rethrown unconditionally to preserve structured concurrency and timeouts.
