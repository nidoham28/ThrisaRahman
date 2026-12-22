package com.naira.assistant.core.tools.skill

import com.naira.assistant.tool.builtin.TERMUX_COMMAND_TOOL_NAME
import com.naira.assistant.tool.builtin.WEB_BROWSER_TOOL_NAME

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
                    "Workspace file writes must use relative paths in supported text formats; write_text_file creates new files and overwrite_text_file replaces an existing file.",
            ),
            SkillStep(
                tool = TERMUX_COMMAND_TOOL_NAME,
                instruction = "Run a requested Termux command with the run_command action and one plain command string; use install_package, remove_package, or get_package for package operations. Low-risk package and workspace script actions run directly. Sensitive commands pause for user approval; never work around a blocked command. Create a .py file in the workspace, then run it from the workspace with python3 <file>. The tool returns the stable interface's plain terminal output, never JSON.",
                arguments = "Set action to run_command and pass one plain command string in command, such as pkg update. " +
                    "Set action to install_package, remove_package, or get_package and pass the package name in package. " +
                    "Set action to write_text_file and pass a relative path and content, set action to overwrite_text_file to replace an existing file, or set action to create_directory and pass a relative path.",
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
            "Workspace writes are confined to the app's Termux workspace, create new text files, and never overwrite existing files. Use overwrite_text_file to replace an existing supported text file in place during an improvement pass.",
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

    private val buildAndRunWebApp = SkillDefinition(
        id = "build_and_run_web_app",
        title = "Build and run a website in the browser",
        summary = "Creates a website project in the Termux workspace with README.md, index.html, CSS, and JavaScript, serves its actual folder path on localhost, opens it in Chrome by default, and improves it.",
        tags = listOf(
            "website", "web app", "web page", "landing page", "html", "css",
            "javascript", "browser", "chrome", "localhost", "web server",
        ),
        origin = SkillOrigin.BUILT_IN,
        whenToUse = listOf(
            "The user asks to build, create, make, design, or run a website, web app, web page, landing page, or browser UI.",
            "The user asks to preview a Termux workspace web project inside a browser such as Chrome.",
        ),
        whenNotToUse = listOf(
            "The user only asks to search the web or open an existing external website; do not create workspace files for that.",
            "The task is a native Android screen change with no website or browser preview.",
        ),
        steps = listOf(
            SkillStep(
                tool = TERMUX_COMMAND_TOOL_NAME,
                instruction = "First create the project folder inside the Termux workspace. Use the user's exact relative folder path when they gave one (for example main/0/storage); otherwise choose a fresh short relative folder name for the project and reuse it for every later file and URL. Never place the website directly at the workspace root.",
                arguments = """Use {"action":"create_directory","path":"<project folder>"}.""",
            ),
            SkillStep(
                tool = null,
                instruction = "Plan the site from the user's request. Preserve every UI/UX detail, content, and logic the user supplied. When the user gave no design or feature input, invent a cohesive random theme, layout, palette, typography, and working interactive logic instead of asking questions or leaving placeholders.",
            ),
            SkillStep(
                tool = TERMUX_COMMAND_TOOL_NAME,
                instruction = "Create README.md inside the new project folder explaining what the project is, its pages, features, file structure, and how to open or use it.",
                arguments = """Use {"action":"write_text_file","path":"<project folder>/README.md","content":"<project overview>"}.""",
            ),
            SkillStep(
                tool = TERMUX_COMMAND_TOOL_NAME,
                instruction = "Create index.html as the main entry point plus separate CSS and JavaScript files (for example styles.css and app.js) inside the same folder. Use relative asset links such as ./styles.css and ./app.js so they resolve under the actual folder URL. Build responsive, accessible UI and real client-side logic. Keep each file under 16 KiB; split large CSS or JS into multiple linked files.",
                arguments = """Use {"action":"write_text_file","path":"<project folder>/index.html","content":"..."} and the same action for the CSS and JS files.""",
            ),
            SkillStep(
                tool = TERMUX_COMMAND_TOOL_NAME,
                instruction = "Find the current workspace path and verify the created project files exist inside the actual folder before serving it.",
                arguments = """Use {"action":"run_command","command":"pwd"} and then {"action":"run_command","command":"ls <project folder>"}.""",
            ),
            SkillStep(
                tool = WEB_BROWSER_TOOL_NAME,
                instruction = "Serve the actual workspace folder and open it in the browser. The URL must show the actual folder path with the assigned port, such as http://127.0.0.1:<port>/main/0/storage/ — never /main/index.html or another invented path. The server serves index.html automatically for that directory URL. Open Chrome by default; if Chrome is unavailable, fall back to any installed browser.",
                arguments = """Use {"action":"serve_and_open","path":"<project folder>"}. Add "browser":"<package name>" only when the user asked for a specific browser.""",
            ),
            SkillStep(
                tool = "phone_control",
                instruction = "If screen access is available, inspect the opened page in the browser to verify the real rendered UI and logic before reporting.",
                arguments = """Use {"action":"read_screen"} or {"action":"capture_screen"} after the browser opens.""",
                optional = true,
            ),
            SkillStep(
                tool = TERMUX_COMMAND_TOOL_NAME,
                instruction = "Make at least one concrete UI/UX or logic improvement pass after inspecting the page or reviewing the code: fix layout, contrast, responsiveness, accessibility, content, or interaction issues. Update existing files with overwrite_text_file rather than creating duplicate files.",
                arguments = """Use {"action":"overwrite_text_file","path":"<project folder>/<file>","content":"<improved content>"}.""",
                optional = true,
            ),
            SkillStep(
                tool = WEB_BROWSER_TOOL_NAME,
                instruction = "Reopen the same actual folder URL in the browser after improving the files so the user sees the updated site.",
                arguments = """Use {"action":"open","url":"<the exact returned folder url>"}.""",
                optional = true,
            ),
            SkillStep(
                tool = null,
                instruction = "Tell the user the project folder, the files created, the exact URL opened in the browser, the main UI/UX and logic features, and which browser opened it. Mention the fallback browser if Chrome was unavailable.",
            ),
        ),
        knowledge = listOf(
            "Workspace files live inside the app's Termux workspace (termux_workspace). Every project file, README.md, index.html, CSS, and JS must stay inside the project folder that was created first.",
            "The browser URL must use the actual workspace-relative folder path with the assigned port, for example http://127.0.0.1:8080/main/0/storage/. Do not open /main/index.html, /index.html, or any other invented path.",
            "index.html is the main entry file and is served automatically for a directory URL. Use relative CSS and JS links so they work under the actual folder path.",
            "Use HTML, CSS, and JavaScript files in the project folder and avoid external dependencies when plain files can work offline in the local browser.",
            "When the user gives UI/UX or logic input, follow it closely. When the user gives not enough input (for example only 'make a website'), choose a cohesive random theme, layout, and interactive feature set; never ask a list of questions.",
            "Default browser is Chrome. The tool falls back to any installed browser that handles HTTP when Chrome is unavailable.",
            "Keep each workspace text file under the 16 KiB write limit and split CSS or JavaScript into multiple files when needed. Use overwrite_text_file for later improvement passes.",
            "Serve and preview on loopback (127.0.0.1); the local server is read-only and confined to the workspace.",
        ),
        pitfalls = listOf(
            "Opening /main/index.html, /index.html, or an invented URL instead of the actual workspace folder path.",
            "Writing index.html or assets at the workspace root instead of inside a project folder.",
            "Using root-absolute links like /styles.css or /app.js that break under the actual folder URL.",
            "Stopping after creating files or starting the server without opening the page in the browser.",
            "Asking the user for design details when they gave none instead of choosing a random cohesive UI/UX and logic.",
        ),
        successCriteria = listOf(
            "A project folder exists inside the Termux workspace with README.md, index.html, CSS, and JavaScript files.",
            "The page is served from the actual folder path on localhost and opened in Chrome or another available browser using that exact URL.",
            "The website renders a working UI/UX with functional client-side logic and has received at least one improvement pass when verification is possible.",
        ),
    )

    private val improveAndPreviewWebApp = SkillDefinition(
        id = "improve_and_preview_web_app",
        title = "Improve and preview an existing website",
        summary = "Opens an existing Termux workspace website at its actual folder path in Chrome by default, inspects it, applies requested or random UX/logic improvements, and refreshes the browser.",
        tags = listOf(
            "website", "web app", "improve website", "fix website", "browser",
            "chrome", "localhost", "preview", "web server",
        ),
        origin = SkillOrigin.BUILT_IN,
        whenToUse = listOf(
            "The user asks to change, improve, redesign, fix, or reopen an existing website or web app created in the Termux workspace.",
            "The user wants to preview an existing workspace project in Chrome or another browser and iterate on it.",
        ),
        whenNotToUse = listOf(
            "The user asks to create a brand-new website with no existing workspace project; use build_and_run_web_app.",
            "The user only wants to visit an external website, not edit workspace files.",
        ),
        steps = listOf(
            SkillStep(
                tool = null,
                instruction = "Identify the existing project folder from the conversation or workspace. Do not create a brand-new folder unless no existing web project exists; reuse the exact relative folder path that holds index.html and README.md.",
            ),
            SkillStep(
                tool = TERMUX_COMMAND_TOOL_NAME,
                instruction = "Verify the project folder and its files, including README.md and index.html, before editing.",
                arguments = """Use {"action":"run_command","command":"ls <project folder>"}.""",
            ),
            SkillStep(
                tool = null,
                instruction = "Decide the concrete improvements from the user's changes. Keep the existing content and logic that the user did not ask to remove. When the user only says to improve the site with no specifics, choose at least one meaningful random UI/UX and logic improvement instead of asking for details.",
            ),
            SkillStep(
                tool = TERMUX_COMMAND_TOOL_NAME,
                instruction = "Apply the improvements to the existing HTML, CSS, and JavaScript files using relative asset links. Update existing files in place and keep each file under 16 KiB.",
                arguments = """Use {"action":"overwrite_text_file","path":"<project folder>/<file>","content":"<updated content>"}.""",
            ),
            SkillStep(
                tool = WEB_BROWSER_TOOL_NAME,
                instruction = "Serve the project folder and open its actual folder URL in Chrome by default, falling back to any available browser. The URL must be the actual workspace-relative folder path such as http://127.0.0.1:<port>/main/0/storage/ — never /main/index.html or another invented path.",
                arguments = """Use {"action":"serve_and_open","path":"<project folder>"}.""",
            ),
            SkillStep(
                tool = "phone_control",
                instruction = "If screen access is available, inspect the updated page in the browser and verify the improvements are visible and working.",
                arguments = """Use {"action":"read_screen"} or {"action":"capture_screen"} after the browser opens.""",
                optional = true,
            ),
            SkillStep(
                tool = null,
                instruction = "Report the exact folder URL opened, what was improved, and which browser handled the preview.",
            ),
        ),
        knowledge = listOf(
            "Serve existing folders at their actual workspace-relative path with the assigned port, for example http://127.0.0.1:8080/main/0/storage/. Never use /main/index.html or a placeholder path.",
            "Use overwrite_text_file to update existing files; write_text_file only creates new files.",
            "Keep index.html as the main entry and relative CSS/JS links so assets load under the actual folder URL.",
            "When the user gave no specific improvement, choose a concrete random UI/UX or logic upgrade rather than asking a question.",
            "Default browser is Chrome with fallback to any installed HTTP browser.",
        ),
        pitfalls = listOf(
            "Creating a duplicate project folder instead of updating the existing one.",
            "Opening /main/index.html or another path that is not the actual project folder URL.",
            "Breaking relative CSS or JS links after editing.",
            "Asking for details when the user only said to improve the site.",
        ),
        successCriteria = listOf(
            "The existing project files are updated in place with the requested or chosen improvements.",
            "The site opens in a browser at the actual workspace folder URL.",
        ),
    )

    val all: List<SkillDefinition> = listOf(
        createImageWithChatGPT,
        useTermuxTerminal,
        buildAndRunWebApp,
        improveAndPreviewWebApp,
    )
}
