package com.naira.assistant.core.tools.skill

import com.naira.assistant.tool.builtin.TERMUX_COMMAND_TOOL_NAME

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

    private val useTermuxTerminal = SkillDefinition(
        id = "use_termux_terminal",
        title = "Use the Termux terminal",
        summary = "Runs safe Termux commands through the stable plain-text terminal interface, manages packages, and works with files in the Termux workspace.",
        tags = listOf("terminal", "termux", "shell", "command", "diagnostics", "plain text"),
        origin = SkillOrigin.BUILT_IN,
        whenToUse = listOf(
            "The user asks to run a Termux command, manage packages, inspect package status, or create a workspace file or directory.",
        ),
        whenNotToUse = listOf(
            "The user asks to run root/system-level commands, access Android system paths, use shell chaining, or perform security scanning or exploitation.",
            "The user asks for help writing or explaining a command rather than running a supported diagnostic.",
        ),
        steps = listOf(
            SkillStep(
                tool = null,
                instruction = "Use one plain command at a time through the stable terminal interface. Normal Termux package install, remove, update, upgrade, and query operations need no extra approval. " +
                    "Workspace script files in supported formats (python, shell, node, ruby, perl, lua, php) run directly with their interpreter. " +
                    "Phone data or device information access, network access, scripts outside the workspace, and unclassified commands require user approval. " +
                    "Root/system-level commands and security-scanning or exploitation tools are always blocked. " +
                    "Workspace file writes must use relative paths and create new files in supported text formats.",
            ),
            SkillStep(
                tool = TERMUX_COMMAND_TOOL_NAME,
                instruction = "Run a requested Termux command with the run_command action and one plain command string; use install_package, remove_package, or get_package for package operations. Low-risk package and workspace script actions run directly. Sensitive commands pause for user approval; never work around a blocked command. Create a .py file in the workspace, then run it from the workspace with python3 <file>. The tool returns the stable interface's plain terminal output, never JSON.",
                arguments = "Set action to run_command and pass one plain command string in command, such as pkg update. " +
                    "Set action to install_package, remove_package, or get_package and pass the package name in package. " +
                    "Set action to write_text_file and pass a relative path and content, or set action to create_directory and pass a relative path.",
            ),
            SkillStep(
                tool = null,
                instruction = "Report the actual plain-text result. Distinguish a non-zero exit or unavailable command from success, confirm created paths or package results, and do not claim more than the result shows. Never wrap or reformat terminal output as JSON.",
            ),
        ),
        knowledge = listOf(
            "Approval requirements are determined by command risk, not by a fixed command or package allowlist. An approval request is not permission to bypass the root/system command block.",
            "The stable terminal interface accepts one command string and returns plain terminal output. It strips ANSI escapes and carriage-return progress noise, keeps the tail of long output, and appends the exit code only when the command fails; a successful command with no output reports that it finished without output.",
            "Never wrap, reformat, or invent terminal output as JSON. Report the plain terminal result the interface returned.",
            "Workspace writes are confined to the app's Termux workspace, create new text files, and never overwrite existing files.",
            "Workspace scripts run with the workspace as the working directory; create a .py script and run `python3 script.py` without changing directories.",
            "Supported script formats include .py, .sh, .js, .mjs, .cjs, .rb, .pl, .lua, .php, .bash, .zsh, and .fish.",
            "Package names are validated as individual package identifiers. Do not combine package commands with shell operators.",
        ),
        pitfalls = listOf(
            "Trying to hide a blocked root/system command in a wrapper or shell expression.",
            "Claiming success when the command failed or a write/install did not complete.",
            "Reformatting terminal output as JSON instead of returning the plain-text result.",
        ),
        successCriteria = listOf(
            "Only the user's requested operation was submitted; sensitive operations were approved before execution.",
            "The reported result matches the plain-text command output or workspace/package result.",
        ),
    )

    val all: List<SkillDefinition> = listOf(createImageWithChatGPT, useTermuxTerminal)
}
