package com.naira.assistant.core.tools.skill

/**
 * One skill shipped with the app, written to `skill_db` as a Markdown file the first time the
 * library is initialized.
 *
 * Built-ins describe capabilities the app itself implements. They are seeded once and never
 * overwritten afterwards, so edits or deletions made by the user are respected.
 */
data class BuiltInSkill(
    val name: String,
    val description: String,
    val content: String,
    /** Registered tools the playbook needs; empty means it is guidance only. */
    val requiredTools: List<String> = emptyList(),
)

/** The built-in Markdown skill files shipped with Naira. */
internal object BuiltInSkills {

    val all: List<BuiltInSkill> = listOf(
        BuiltInSkill(
            name = "create_image_with_chatgpt.md",
            description = "Opens ChatGPT, prepares an image prompt, submits it, and helps the user save the result.",
            requiredTools = listOf("open_app", "read_screen", "set_text", "tap_screen"),
            content = """
# Create an image with ChatGPT

Opens ChatGPT, prepares an image prompt, submits it, and helps the user save the result.

## When to use
- The user asks to create, edit, generate, or make an image.
- The user wants a trending, random, stylish, or visual image prompt.

## When not to use
- The request can use a dedicated image-generation tool directly.
- The user only wants text, code, advice, or a written prompt with no image submission.

## Steps
1. Use `open_app` with `{"app_name":"ChatGPT"}` to open the ChatGPT app.
2. Call `read_screen` first so the prompt field and send control are current.
3. Decide the final image prompt. If the user supplied image intent or typed instructions, preserve that intent and turn it into a clear, complete image prompt. If they asked for UI help or offered no prompt details, create one useful trending-image prompt. If they gave no suggestion at all, invent a polished random trending-image prompt.
4. Use `set_text` with `{"text":"<prepared prompt>"}` to enter the prepared prompt into the ChatGPT text field. Include `target` if the screen report names the text field.
5. Use `tap_screen` with `{"target":"Send"}` to submit the prompt. If the send control has another visible label, use that label semantically.
6. Call `read_screen` at reasonable intervals while generation continues. Do not describe it as complete before the app shows the result.
7. Optional: tell the user the image is ready and clearly ask them to save it or request a change.

## Guidance
- Keep the prepared prompt visual and concrete; include subject, style, composition, lighting, color, and framing when useful.
- Do not stop after opening ChatGPT or typing the prompt; submit it and report only the real result.
- If input based intent is already present, improve it without replacing the user's main subject or request.
- If no user prompt is available, choose a fresh trending subject instead of repeating a common template.

## Pitfalls
- Opening ChatGPT but not submitting the prompt.
- Dropping the user's subject or replacing it with an unrelated random concept.
- Claiming an image is ready before the app visibly confirms it.

## Success criteria
- ChatGPT received a complete image prompt.
- The prompt was submitted.
- The user is told the result is ready and given a save or refine next step.
""".trimIndent() + "\n",
        ),
        BuiltInSkill(
            name = "use_local_terminal.md",
            description = "Runs Linux commands, manages durable jobs, and reads or edits files in the on-device PRoot sandbox.",
            requiredTools = listOf("shell_list", "shell_exec", "shell_job_wait", "file_read"),
            content = """
# Use the local Linux terminal

Runs Linux commands, manages durable jobs, and reads or edits files in the on-device PRoot sandbox.

## When to use
- The user asks to run a Linux/shell command, inspect the environment, or install/inspect packages in the local terminal.
- The user wants to read, search, create, or edit files inside the sandbox for programming or diagnostics.
- A long-running command should keep running in the background and be inspected later.

## When not to use
- The user asks to change Android system settings, root the device, or automate phone UI (use phone tools such as open_app and tap_screen).
- The request is a note, calendar, reminder, or weather task that has a dedicated tool.
- The Linux environment is not installed yet; shell_list reports installed=false until the user installs it in Settings → Terminal.

## Steps
1. Call `shell_list` to confirm the sandbox is available and see its current environment. If `installed` is false, give the user the steps in its `setup` field and stop; no other terminal tool can work before the environment is installed.
2. Use `shell_exec` with `{"command":"<shell command>"}` to run the requested command. It waits up to 30s by default, or set `"timeout_ms"` (max 295000). Paths inside the sandbox are absolute, e.g. /home/naira. To keep something running, add `"background":true`; its runtime cap defaults to 2 hours unless you pass a smaller `"timeout_ms"`. Give the command itself and never end it with `&`, because PRoot kills a command as soon as its shell exits. The user approves it on screen before it runs. If it is long-running, remember the returned job_id.
3. If the job is still running after the wait budget, inspect or keep waiting on the same job_id instead of running the command again: `shell_job_wait` with `{"job_id":"<job_id>"}` (waits up to 30s by default), `shell_job_get` with `{"job_id":"<job_id>"}` (use `head_lines` or `tail_lines` to read one end of a long output), or stop it with `shell_job_stop` and `{"job_id":"<job_id>"}`.
4. For file work, prefer the dedicated file tools so paths stay inside the sandbox and output stays bounded: `file_read`, `file_write`, `file_edit`, `file_multi_edit`, `file_glob`, or `file_grep` with an absolute sandbox `path`. Reading and searching need no approval; writing and editing do. They keep working while a background job runs.
5. Report the real outcome: exit code and output for commands, created/edited paths for file work. Never claim success when the result shows an error or non-zero exit.

## Guidance
- The sandbox is a PRoot Linux userland (Alpine, Debian, or Ubuntu), not Android root; commands run with the app's granted permissions.
- /home/naira is a real folder shared by every distribution: its files survive package changes and an environment reset, while installed packages belong to one distribution.
- shell_exec output is bounded to about 1MB in the structured result; what you read is capped at 48k characters with a truncation notice. Use head_lines/tail_lines or file_read line mode for large outputs.
- A foreground wait expiry does not kill the command — it keeps running as a durable job under the same job_id.
- Package installs use the selected distribution's manager (apk on Alpine, apt on Debian/Ubuntu).
- The terminal stays inside its sandbox unless the user turns Sandbox off in Settings → Terminal and grants storage access; only then is the device's shared storage mounted at /mnt/shared, which shell_list reports in its `access` field. /sdcard is never a valid path here.

## Pitfalls
- Re-running a command whose background job is still active instead of waiting on its job_id.
- Passing Android host paths instead of absolute sandbox paths such as /home/naira/...
- Reporting shared storage as empty when a result says it is not reachable; the user has to allow it in Settings first.
- Retrying commands after a result says the Linux environment is not installed; the user has to install it from Settings first.
- Claiming a package or file operation succeeded without checking the result.

## Success criteria
- The requested command or file operation ran in the sandbox and its real result is reported.
- Long-running work is left as a tracked job and inspected or stopped as needed.
""".trimIndent() + "\n",
        ),
    )
}
