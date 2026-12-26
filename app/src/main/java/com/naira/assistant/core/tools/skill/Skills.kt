package com.naira.assistant.core.tools.skill

internal object Skills {
    private val createImageWithChatGPT = SkillDefinition(
        id = "create_image_with_chatgpt",
        title = "Create an image with ChatGPT",
        summary = "Opens ChatGPT, prepares an image prompt, submits it, and helps the user save the result.",
        tags = listOf("image create", "chatgpt", "image generation", "phone control"),
        origin = SkillOrigin.BUILT_IN,
        whenToUse = listOf(
            "The user asks to create, edit, generate, or make an image.",
            "The user wants a trending, random, stylish, or visual image prompt.",
        ),
        whenNotToUse = listOf(
            "The request can use a dedicated image-generation tool directly.",
            "The user only wants text, code, advice, or a written prompt with no image submission.",
        ),
        steps = listOf(
            SkillStep(
                tool = "phone_control",
                instruction = "Open the ChatGPT app.",
                arguments = """Use `{"action":"open_app","app_name":"ChatGPT"}`.""",
            ),
            SkillStep(
                tool = "phone_control",
                instruction = "Read the screen first so the prompt field and send control are current.",
                arguments = """Use `{"action":"read_screen"}`.""",
            ),
            SkillStep(
                tool = null,
                instruction = "Decide the final image prompt. If the user supplied image intent or typed instructions, preserve that intent and turn it into a clear, complete image prompt. If they asked for UI help or offered no prompt details, create one useful trending-image prompt. If they gave no suggestion at all, invent a polished random trending-image prompt.",
            ),
            SkillStep(
                tool = "phone_control",
                instruction = "Enter the prepared prompt into the ChatGPT text field.",
                arguments = """Use `{"action":"set_text","text":"<prepared prompt>"}`. Use `target` if the screen report names the text field.""",
            ),
            SkillStep(
                tool = "phone_control",
                instruction = "Submit the prompt.",
                arguments = """Use `{"action":"tap","target":"Send"}`. If the send control has another visible label, use that label semantically.""",
            ),
            SkillStep(
                tool = "phone_control",
                instruction = "Watch the screen until the image is ready. Do not describe it as complete before the app shows the result.",
                arguments = """Use `{"action":"read_screen"}` at reasonable intervals while generation continues.""",
            ),
            SkillStep(
                tool = null,
                instruction = "Tell the user the image is ready and clearly ask them to save it or request a change.",
                optional = true,
            ),
        ),
        knowledge = listOf(
            "Keep the prepared prompt visual and concrete; include subject, style, composition, lighting, color, and framing when useful.",
            "Do not stop after opening ChatGPT or typing the prompt; submit it and report only the real result.",
            "If input based intent is already present, improve it without replacing the user's main subject or request.",
            "If no user prompt is available, choose a fresh trending subject instead of repeating a common template.",
        ),
        pitfalls = listOf(
            "Opening ChatGPT but not submitting the prompt.",
            "Dropping the user's subject or replacing it with an unrelated random concept.",
            "Claiming an image is ready before the app visibly confirms it.",
        ),
        successCriteria = listOf(
            "ChatGPT received a complete image prompt.",
            "The prompt was submitted.",
            "The user is told the result is ready and given a save or refine next step.",
        ),
    )

    private val useLocalTerminal = SkillDefinition(
        id = "use_local_terminal",
        title = "Use the local Linux terminal",
        summary = "Runs Linux commands, manages durable jobs, and reads or edits files in the on-device PRoot sandbox.",
        tags = listOf("terminal", "shell", "linux", "command", "files", "package", "diagnostics"),
        origin = SkillOrigin.BUILT_IN,
        whenToUse = listOf(
            "The user asks to run a Linux/shell command, inspect the environment, or install/inspect packages in the local terminal.",
            "The user wants to read, search, create, or edit files inside the sandbox for programming or diagnostics.",
            "A long-running command should keep running in the background and be inspected later.",
        ),
        whenNotToUse = listOf(
            "The user asks to change Android system settings, root the device, or automate phone UI (use phone_control).",
            "The request is a note, calendar, reminder, or weather task that has a dedicated tool.",
            "The Local Terminal is disabled in Settings → Terminal or its Linux environment is not installed.",
        ),
        steps = listOf(
            SkillStep(
                tool = "terminal_management",
                instruction = "Confirm the sandbox is available and see its current environment.",
                arguments = """Use `{"action":"shell_list"}`.""",
            ),
            SkillStep(
                tool = "terminal_management",
                instruction = "Run the requested command with a sensible wait budget. If it is long-running, start it with background=true and remember the returned job_id.",
                arguments = """Use `{"action":"shell_exec","command":"<shell command>","timeout_ms":30000}`. For background jobs add `"background":true`. Paths inside the sandbox are absolute, e.g. /home/naira.""",
            ),
            SkillStep(
                tool = "terminal_management",
                instruction = "If the job is still running after the wait budget, inspect or keep waiting on the same job_id instead of running the command again.",
                arguments = """Use `{"action":"shell_job_wait","job_id":"<job_id>","timeout_ms":30000}`, `{"action":"shell_job_get","job_id":"<job_id>"}`, or stop it with `{"action":"shell_job_stop","job_id":"<job_id>"}`.""",
            ),
            SkillStep(
                tool = "terminal_management",
                instruction = "For file work, prefer the dedicated file actions so paths stay inside the sandbox and output stays bounded.",
                arguments = """Use `file_read`, `file_write`, `file_edit`, `file_multi_edit`, `file_glob`, or `file_grep` with an absolute sandbox `path`.""",
            ),
            SkillStep(
                tool = null,
                instruction = "Report the real outcome: exit code and output for commands, created/edited paths for file work. Never claim success when the result shows an error or non-zero exit.",
            ),
        ),
        knowledge = listOf(
            "The sandbox is a PRoot Linux userland (Alpine, Debian, or Ubuntu), not Android root; commands run with the app's granted permissions.",
            "Past /home/naira only exists inside the sandbox. The shared home is persistent across distributions; packages belong to each distribution.",
            "shell_exec output is bounded to about 1MB; use head_lines/tail_lines or file_read line mode for large outputs.",
            "A foreground wait expiry does not kill the command — it keeps running as a durable job under the same job_id.",
            "Package installs use the selected distribution's manager (apk on Alpine, apt on Debian/Ubuntu).",
        ),
        pitfalls = listOf(
            "Re-running a command whose background job is still active instead of waiting on its job_id.",
            "Passing Android host paths instead of absolute sandbox paths such as /home/naira/...",
            "Claiming a package or file operation succeeded without checking the result.",
        ),
        successCriteria = listOf(
            "The requested command or file operation ran in the sandbox and its real result is reported.",
            "Long-running work is left as a tracked job and inspected or stopped as needed.",
        ),
    )

    val all: List<SkillDefinition> = listOf(
        createImageWithChatGPT,
        useLocalTerminal,
    )
}
