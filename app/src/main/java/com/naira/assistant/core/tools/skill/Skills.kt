package com.naira.assistant.core.tools.skill

import com.naira.assistant.tool.builtin.TERMUX_COMMAND_TOOL_NAME
import com.nidoham.terminal.TermuxCommandPolicy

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
        summary = "Uses approved Termux diagnostics, workspace text writes, directory creation, and allowlisted package installs.",
        tags = listOf("terminal", "termux", "shell", "command", "diagnostics"),
        origin = SkillOrigin.BUILT_IN,
        whenToUse = listOf(
            "The user explicitly asks to inspect the local Termux environment, create a workspace text file or directory, or install an approved utility package.",
        ),
        whenNotToUse = listOf(
            "The user asks for arbitrary shell commands, deleting or overwriting files, unlisted packages, direct network access, or unsafe side effects.",
            "The user asks for help writing or explaining a command rather than running a supported diagnostic.",
        ),
        steps = listOf(
            SkillStep(
                tool = null,
                instruction = "Choose exactly one supported action. Diagnostics: " +
                    "${TermuxCommandPolicy.supportedCommands.joinToString()}. Install only: " +
                    "${TermuxCommandPolicy.installablePackages.joinToString()}. " +
                    "Workspace writes may create only new .txt, .md, .json, .csv, or .log files using relative paths without '..'. " +
                    "If the request is outside these limits, explain the limitation and do not substitute another action.",
            ),
            SkillStep(
                tool = TERMUX_COMMAND_TOOL_NAME,
                instruction = "Call the tool with the appropriate bounded action and only the arguments it needs. These safe actions do not need an extra approval prompt; unsupported or sensitive actions are rejected.",
                arguments = """Diagnostic: `{"action":"run_diagnostic","command":"<exact supported command>"}`. Write a new text file: `{"action":"write_text_file","path":"notes.txt","content":"<text>"}`. Create a directory: `{"action":"create_directory","path":"reports"}`. Install: `{"action":"install_package","package":"nano"}`.""",
            ),
            SkillStep(
                tool = null,
                instruction = "Report the actual result. Distinguish a non-zero exit or unavailable command from success, confirm created paths or package results, and do not claim more than the result shows.",
            ),
        ),
        knowledge = listOf(
            "This playbook does not grant authorization for unsupported operations. The exact diagnostics, workspace operations, and allowlisted package installs are bounded and do not need an additional approval prompt.",
            "Writes are confined to the app's Termux workspace, create new text-only data files, and never overwrite existing files.",
            "Only the exact supported diagnostics and utility package names can be used. No arbitrary shell, direct network command, package removal, or script execution is exposed.",
        ),
        pitfalls = listOf(
            "Trying to transform an unsupported command or package into an allowed one.",
            "Claiming success when the command failed or a write/install did not complete.",
        ),
        successCriteria = listOf(
            "Only an explicitly requested, supported diagnostic, workspace write, directory creation, or package install was submitted.",
            "The user approved the action before execution.",
            "The reported result matches the command output or workspace/package result.",
        ),
    )

    val all: List<SkillDefinition> = listOf(createImageWithChatGPT, useTermuxTerminal)
}
