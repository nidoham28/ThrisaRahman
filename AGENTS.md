<!-- Push message: compare with latest `git log -1` subject on every task; if identical, previous work was pushed -> write a new message; otherwise merge the new changes into this one. -->
**GitHub push message:**
feat: add VS Code Android shortcuts — one-command build, install and launch tasks on a real adb device (`scripts/build-apk.ps1`, `install-apk.ps1`, `open-app.ps1`, `run-app.ps1` over shared runtime-resolved Java/SDK/device helpers), default build task plus keybindings, ABI-matched debug APK install and `am start` launch

# AGENTS.md — Naira Assistant

## 1. Project Identity

- **Project Name:** Naira Assistant
- **Application ID:** `com.naira.assistant`
- **Platform:** Android
- **Languages:** Kotlin / Java
- **UI Framework:** Jetpack Compose
- **Build System:** Gradle
- **Architecture:** Multi-module Android application

This document defines the engineering standards, architecture, permissions, and execution rules for AI coding agents.

**Core Principle:** The AI agent has full project-level development authority. It may inspect, create, modify, delete, refactor, reorganize, and improve any project file when a change is technically justified and consistent with project requirements.

Actual source code and verified project configuration are the final authority.

---

## 2. Fixed Module Architecture

The project currently consists of three Gradle modules:

| Module | Responsibility |
|---|---|
| `:app` | Android application, UI, Koog agent runtime and AI provider integration |
| `:speech` | Speech recognition, TTS, audio processing and shared runtime utilities |
| `:onnx` | ONNX Runtime and on-device inference |

### Architecture Rules

- Do not introduce a `:search` module.
- Do not restore the removed `:search` module without an explicit requirement.
- Do not restore the removed Termux-based `:terminal` module. The terminal now lives inside `:app` as the on-device PRoot sandbox under `sandbox/`, exposed to the model by the independent `shell_*` and `file_*` tools; extend that implementation instead of reintroducing the old module or its `termux_command`/`web_browser` tools.
- Keep `targetSdk` at 28 while the PRoot terminal exists: Android 10+ denies `execve()` on files in the app's home directory for apps targeting API 29+, and the sandbox runs its Linux rootfs from `filesDir/<distro>-rootfs`.
- Keep AI agent and provider code in `:app`; Koog supplies the agent runtime while existing provider adapters remain available.
- Keep the former shared utility APIs under `:speech` so speech and app code can continue using them without a `:common` module.
- Preserve the responsibilities of existing modules.
- New modules may be introduced when architecturally justified.
- Existing modules may be reorganized when necessary.
- Avoid duplicate implementations.
- Avoid circular dependencies.
- Prefer clear public APIs and modular boundaries.

The three-module architecture is the current baseline, not a restriction against necessary architectural improvements.

---

## 3. Full Project Execution Permissions

The AI agent has full development permissions across the entire repository.

| Project Area | Permission |
|---|---|
| `app/` | Full access |
| `speech/` | Full access |
| `onnx/` | Full access |
| Root Gradle configuration | Full access |
| `settings.gradle.kts` | Full access |
| `gradle/libs.versions.toml` | Full access |
| Gradle wrapper | Full access |
| `docs/` | Full access |
| Tests and test fixtures | Full access |
| New modules and packages | Full access |

### Execution Authority

The AI agent may:

- Read and analyze every project file.
- Create new files and directories.
- Modify existing implementations.
- Delete obsolete or unused code.
- Rename and move files.
- Refactor classes, functions and interfaces.
- Change module dependencies.
- Modify Gradle configurations.
- Update dependency and plugin versions.
- Add or remove modules.
- Change application architecture.
- Improve performance and memory usage.
- Fix compilation and runtime errors.
- Update tests and documentation.
- Replace outdated implementations.
- Introduce better technical solutions.

### Conditions

Every change must be:

1. Relevant to the requested task or a necessary technical improvement.
2. Compatible with the project's architecture and requirements.
3. Verified against existing implementations and official documentation.
4. Safe for existing application functionality.
5. Tested whenever practical.

Do not make unrelated destructive changes merely because execution permission exists.

**Golden Rule: The AI agent can modify the entire project. No module or configuration is automatically read-only.**

---

## 4. Module Responsibilities

### 4.1 `:app` — Application Layer

Responsibilities:

- Application entry point and lifecycle.
- MainActivity and Compose navigation.
- UI screens and components.
- ViewModels and application state.
- Koog agent runtime and existing AI provider integrations.
- Application and domain integration.
- **AI tool definitions, registration and execution.**
- The on-device PRoot terminal: rootfs install and package management, durable shell jobs, sandbox file tools and the independent `shell_*`/`file_*` tools that expose them to the model (see `sandbox/`).
- Settings and user preferences.
- Local and cloud storage integration.
- Android permissions and system services.
- Voice and media orchestration.
- Background services.

Keep UI, business logic, data access and service responsibilities appropriately separated.

Register app capabilities through Koog's `ToolRegistry` using class-based tools when they need
custom schemas, app state, structured results, or multimodal output. Use annotation-based `ToolSet`
functions for simple JVM tools whose generated schema matches the existing contract. Keep the
current provider/agent compatibility layer responsible for preserving streaming, approvals, and
tool-result UI behavior until those contracts are migrated together.

Keep model message/stream types under `app/src/main/java/com/naira/assistant/ai/chat/` and
`ai/core/`, Koog adapters under `ai/koog/`, model catalog/DSL rules under `ai/model/`, and shared
AI helpers (JSON, image encoding, error parsing, request logging) under `ai/util/`.
Provider-specific differences belong in the Koog/provider adapter layer; reuse shared codecs only
when providers share its wire format.

Main screens live under `presentation/main/pages/`. The bottom navigation exposes Home, Chat,
the centre mic action, Recent and Explore.

The terminal is the opt-in on-device PRoot sandbox in `sandbox/` (see 14.3c): the user turns
it on in Settings → Terminal, installs a Linux environment on `presentation/terminal/ui/TerminalScreen.kt`,
and the model reaches it through the independent `shell_*` and `file_*` tools. Its rules:

- The tools are only offered when the switch is on and the device is `arm64-v8a`
  (`TerminalOffer.availability`); a skill whose tools are not offered is never listed
  for the model.
- `shell_exec`, `file_write`, `file_edit`, `file_multi_edit` and `shell_job_stop` need the user's
  on-screen approval (`TerminalAction.needsUserApproval`). Paths that cannot ask, such as the Live
  voice session, refuse those tools through `ToolManager(approvalsEnabled = false)`.
- Settings → Terminal → Sandbox (`SandboxSettingsStorage.isSandboxIsolated`, on by default) confines
  the terminal to the Linux environment and `/home/naira`. Off, the device's shared storage is mounted
  at `/mnt/shared` only once Android granted storage access (`SandboxSharedStorageAccess.isGranted`).
  `SharedStorageMount.hostDir()` is the one gate for both the PRoot bind mount and the
  file tools. Turning Sandbox back on stops every running job, which would otherwise keep its mount.
- The rootfs mutation lock covers starting a process, not its whole run, so file edits and package
  commands keep working while a background job runs.

The skill library uses Agora's Markdown `skill_db` format under `filesDir/skill_db/<user>/`:
each skill is one `.md` file plus an optional description in `skill_meta.json`. Its rules:

- The compact `<skill_catalog>` prompt block and the five `skill_*` tools
  (`skill_list`, `skill_read`, `skill_create`, `skill_edit`, `skill_delete`) are offered only
  while the Skills drawer screen has Skill access on (`SkillOffer.isEnabled`). Bodies are never inlined;
  the model reads a relevant file with `skill_read` before following it.
- Built-ins (`BuiltInSkills`) seed as Markdown files once and are never restored after the user
  edits or deletes them. A built-in whose required tools are not offered is hidden from the
  catalog. Legacy structured JSON skills (`filesDir/skills/*.json`) migrate to Markdown once.
- Skills are guidance, never capabilities or permissions: each skill still calls the registered
  app tools directly, so approval gates and argument validation are unchanged.

The memory library is the per-user category-based Markdown store under `filesDir/memory_db/<user>/`
(`MemoryManager`). Its rules:

- The `<memory>` prompt block and the six `memory_*` tools (`memory_remember`, `memory_list`,
  `memory_read`, `memory_write`, `memory_edit`, `memory_delete`) are offered only while the
  Memories screen has "Remember conversations" on (`MemoryOffer.isEnabled`). The library starts
  empty and is unlimited across categories: `profile.md`, `guidelines.md`, `preferences.md`,
  `schedule.md`, project files and any new category the model needs are created on demand.
- Each file is bounded (`MemoryLimits`): 4,000 characters, 60 entries, 400 characters per entry. A
  category that reaches its limit keeps accepting facts by spilling into related numbered files
  (`preferences_2.md`, `preferences_3.md`, ...), which `memory_remember` creates on demand; the
  duplicate check, update, remove and merge look across the whole related-file chain. Direct file
  tools (`memory_write`, `memory_edit`) enforce the same limits but can always shrink an oversized
  legacy file.
- `MemoryFileInfo` carries the measured usage (`characters`, `entries`, `full`) so `memory_list`
  and the Memories screen show how close a file is to its limit.

### 4.2 `:speech` — Speech Engine and Shared Runtime Utilities

Responsibilities:

- Automatic Speech Recognition (ASR).
- Text-to-Speech (TTS).
- Speech provider adapters.
- Audio chunk models.
- Audio synthesis.
- Playback controller.
- Shared HTTP/SSE helpers, cache utilities and runtime support retained from the former `:common` module.

Rules:

- Isolate speech providers.
- Manage audio resources correctly.
- Handle cancellation and lifecycle.
- Avoid blocking the main thread.
- Keep application-level voice orchestration in `:app`.
- Keep shared utility APIs reusable and avoid circular dependencies.

### 4.3 `:onnx` — On-device Inference

Responsibilities:

- ONNX Runtime integration.
- Model inference.
- On-device model execution.
- Bundled model assets.
- Wake-word and other supported inference functionality.

Rules:

- Verify model compatibility.
- Validate model input/output requirements.
- Manage inference resources.
- Optimize memory and execution performance.
- Avoid unnecessary model loading.

---

## 5. Dependency Management

The AI agent may add, remove, upgrade, downgrade or replace dependencies when necessary.

Before changing dependencies:

1. Inspect `gradle/libs.versions.toml`.
2. Check existing dependencies.
3. Verify official documentation.
4. Confirm compatibility with Kotlin, Gradle and Android Gradle Plugin.
5. Check transitive dependencies.
6. Evaluate APK size and runtime impact.
7. Run appropriate build verification.

Rules:

- Prefer official and maintained libraries.
- Avoid unnecessary dependencies.
- Avoid duplicate functionality.
- Use the version catalog consistently.
- Never invent artifact coordinates or versions.
- Do not upgrade everything without a technical reason.

---

## 6. Architecture and Code Quality

Follow these engineering principles:

- Separation of concerns.
- Single responsibility.
- Reusable components.
- Clear module boundaries.
- Maintainable code.
- Minimal duplication.
- Appropriate abstraction.
- Lifecycle-aware implementation.
- Secure data handling.

### Kotlin Standards

- Prefer Kotlin for new implementations.
- Use meaningful names.
- Use Coroutines for asynchronous work.
- Use Flow or StateFlow when appropriate.
- Handle exceptions explicitly.
- Avoid blocking the main thread.
- Avoid unnecessary global state.
- Prefer immutable data where practical.

### Jetpack Compose Standards

- Keep Composable functions focused on UI.
- Separate UI and business logic.
- Use state hoisting appropriately.
- Avoid unnecessary recomposition.
- Follow existing design conventions.
- Respect Android lifecycle.
- Reuse components where appropriate.

### Refactoring

The AI agent may refactor any module when necessary.

Before large refactoring:

1. Understand the current architecture.
2. Identify affected classes and dependencies.
3. Find all callers and consumers.
4. Plan the migration.
5. Preserve public contracts or update all affected callers.
6. Test the complete affected functionality.

---

## 7. Official Documentation First

Before implementing or modifying functionality:

1. Read the relevant `AGENTS.md` instructions.
2. Inspect the actual project structure.
3. Read relevant source files and tests.
4. Inspect dependency and SDK versions.
5. Consult relevant official documentation.
6. Verify API availability and compatibility.
7. Understand lifecycle, threading, security and nullability.
8. Plan the implementation.
9. Implement and verify.

### Preferred Documentation

- Android: https://developer.android.com/
- Jetpack Compose: https://developer.android.com/compose
- Kotlin: https://kotlinlang.org/docs/
- Kotlin Coroutines: https://kotlinlang.org/docs/coroutines-overview.html
- Gradle: https://docs.gradle.org/
- Supabase: https://supabase.com/docs
- Ktor: https://ktor.io/docs/
- ONNX Runtime: https://onnxruntime.ai/docs/

Prefer official documentation over outdated tutorials or unverified examples.

Never invent APIs, endpoints, parameters or library behavior.

If documentation cannot be verified, clearly report the limitation.

---

## 8. Repository Navigation

Important root files:

- `settings.gradle.kts` — Module configuration.
- `build.gradle.kts` — Root build configuration.
- `gradle/libs.versions.toml` — Dependency version catalog.
- `gradle/wrapper/` — Gradle wrapper configuration.
- `plans.md` — Version roadmap, completed milestones, active workstreams and open follow-ups.
- `docs/planning/VERSION.md` — Canonical version-name sequence.
- `supabase/migrations/*.sql` — Supabase SQL migrations (`public.users` with premium/offer/ban/balance/signup trigger and `settings_backups`; local SQLite holds settings, reminders, chat history and memories).
- `AGENTS.md` — These instructions plus the complete file/class catalog in Section 14.

Module-specific configuration belongs to the corresponding module.

Before implementation:

- Inspect relevant source files.
- Search for existing implementations.
- Find related interfaces and callers.
- Inspect relevant tests.
- Understand dependency relationships.

Generated directories are not source code:

- `build/`
- `.gradle/`
- `.cxx/`

Do not manually edit generated build output.

---

## 9. Security Standards

- Never hardcode API keys or access tokens.
- Never expose secrets in logs.
- Never commit local secret files.
- Use secure configuration mechanisms.
- Validate external input.
- Handle authentication and authorization correctly.
- Avoid logging sensitive user information.
- Preserve security checks during refactoring.
- Never bypass security controls simply to make an error disappear.

The AI agent may modify security-related code, but must preserve or improve the security guarantees.

---

## 10. Testing and Verification

After implementation:

1. Inspect all modified files.
2. Check imports and references.
3. Run relevant unit tests.
4. Run integration tests when available.
5. Run appropriate Gradle build tasks.
6. Check compilation errors.
7. Verify affected application behavior.
8. Review unintended changes.

The AI agent may create or update tests as needed.

Never claim that a build or test succeeded unless it was actually executed successfully.

If verification is unavailable, report it explicitly.

---

## 11. Change Management

For significant changes:

- Understand the existing behavior.
- Identify potential breaking changes.
- Check affected modules.
- Preserve backward compatibility when required.
- Update dependent implementations.
- Update documentation.
- Remove obsolete code only after checking its references.

Do not silently introduce breaking changes.

Do not overwrite user data, credentials or local configuration.

Avoid destructive operations that are unrelated to the requested task.

---

## 12. Mandatory Engineering Workflow

Follow this workflow:

**READ INSTRUCTIONS → INSPECT PROJECT → CHECK DOCUMENTATION → ANALYZE → PLAN → IMPLEMENT → TEST → REVIEW → REPORT**

For simple tasks, keep the workflow lightweight.

For complex tasks, divide implementation into smaller verifiable steps.

Do not stop at identifying a problem when the task requires implementation and the solution is within the agent's authority.

Do not ask for permission for ordinary, valid code changes covered by this document.

Ask for clarification only when requirements are genuinely ambiguous or an action requires an important decision that cannot safely be inferred.

---

## 13. Final Project Architecture

```text
Naira Assistant/
│
├── app/
│   └── Android application, UI, Koog agent runtime and AI provider integrations
│
├── speech/
│   └── ASR, TTS, audio processing and shared runtime utilities
│
├── onnx/
│   └── On-device inference and model assets
│
├── gradle/
│   └── Build and dependency configuration
│
├── build.gradle.kts
├── settings.gradle.kts
└── AGENTS.md
```

This represents the current intended architecture. Actual repository contents and Gradle configuration must be inspected before making assumptions.

---

## 14. Complete File, Class & Module Catalog

This catalog documents every project source file, the main classes/declarations it provides, why the file exists, and the benefit it gives the project. Keep it updated when files are added, renamed, removed, or change responsibility.

Path convention: entries under "`:app`" are relative to `app/src/main/java/com/naira/assistant/`; entries under `:speech` and `:onnx` are relative to their module's `src/main/java/` root unless shown with a module prefix.

### 14.1 Root, build, configuration, docs, CI

| File | Key declarations | Why used | Benefits |
|---|---|---|---|
| `settings.gradle.kts` | `rootProject.name`, module includes, repositories | Defines the three-module build and repository sources (Google, Maven Central, JetBrains Grazie for Koog Google client, JitPack) | One authoritative module graph and dependency resolution policy |
| `build.gradle.kts` | Top-level plugin aliases with `apply false` | Declares shared Android/Kotlin/Compose/Serialization plugin versions | Consistent plugin versions across modules |
| `gradle.properties` | Kotlin code style, configuration cache, caching, JVM memory limits, AGP sync warning suppression | Tunes Gradle and Kotlin daemon memory/performance; suppresses `DEBUGGABLE_AND_MINIFIED_ENABLED` and `UNSUPPORTED_PROJECT_OPTION_USE` for the intentionally shrunk debug build | Faster repeat builds and clean AGP output |
| `gradle/libs.versions.toml` | Version catalog (`libs.*`) | Centralizes every dependency/plugin version and coordinate | No duplicate versions; easy upgrades and audits |
| `gradle/wrapper/*`, `gradlew`, `gradlew.bat` | Gradle wrapper | Pins and launches the Gradle distribution on Unix/Windows | Reproducible builds without local Gradle installs |
| `.github/workflows/build-apk.yml` | `Build APK` workflow | Checks out the repo, sets up Java 17, runs `:app:assembleDebug`, uploads the debug APK artifact | Continuous compile verification and downloadable APK per push/PR |
| `.gitignore` | Ignore rules | Excludes IDE files, build output, local SDK paths and secrets | Keeps the repository clean and avoids committing local configuration |
| `.vscode/tasks.json` | `Naira: Build APK`, `Naira: Install APK`, `Naira: Open App`, `Naira: Build, Install & Open App` | VS Code tasks that call the `scripts/` PowerShell helpers; Build APK is the default build task (`Ctrl+Shift+B`) | Build, install and launch the debug app on a connected real device without leaving VS Code |
| `scripts/android-tools.ps1` | `Resolve-JavaHome`, `Invoke-GradleBuild`, `Get-SdkDirFromLocalProperties` | Resolves a JDK (JAVA_HOME → Android Studio JBR → Gradle JDKs → installed JDKs) and runs `gradlew.bat :app:assembleDebug` with it, printing the produced APKs | Build works from a shell with no `java` on PATH and no machine paths baked into the repo |
| `scripts/device-tools.ps1` | `Resolve-Adb`, `Get-AdbDevice`, `Get-DeviceAbi`, `Resolve-DebugApk`, `Install-DebugApk`, `Open-NairaApp` | Resolves `adb` (ANDROID_HOME, `local.properties`, seeded SDK path, PATH), picks the one connected device (honouring `ANDROID_SERIAL`), matches the debug APK to the device ABI, installs with `adb install -r` and launches `com.naira.assistant/.App` | One device-aware install/launch path with clear errors for no device, unauthorized or multiple devices |
| `scripts/build-apk.ps1`, `scripts/install-apk.ps1`, `scripts/open-app.ps1`, `scripts/run-app.ps1` | Task entry points | Thin wrappers that call the shared helpers and exit non-zero on failure | Each VS Code task does exactly one thing; the combined task runs build → install → launch |
| `plans.md` | Project plan | Stores the version roadmap, completed milestones, active workstreams and open follow-ups | Single planning entry point that stays aligned with version names and current state |
| `AGENTS.md` | Instructions and this catalog | Documents engineering workflow, architecture rules and every source file/class | Gives contributors/agents accurate context before editing |
| `docs/planning/VERSION.md` | 100 sequential version names | Canonical version-name sequence for releases | Prevents name collisions and keeps release naming consistent |
| `supabase/migrations/` | `20261229000000_backup_schema.sql`, `20261229000100_drop_legacy_tables.sql`, `20261229000200_users.sql` | Timestamped Supabase CLI migrations: `public.users` (account/premium/offer/ban/balance) with signup trigger, `settings_backups` (settings + memory snapshots), legacy tables dropped | Standard Supabase CLI layout for versioned database changes |
| `supabase/functions/` | Supabase CLI Edge Functions directory (`.gitkeep` placeholder) | Holds Supabase Edge Function sources | Standard Supabase CLI layout for server-side functions |
| `app/build.gradle.kts` | Android app config, BuildConfig fields, ABI splits, release optimization, dependencies, test asset wiring | Configures `:app`: compileSdk 37, minSdk 26, `targetSdk = 28` (required so the PRoot terminal can `execve` its rootfs from `filesDir`; do not raise it), `useLegacyPackaging` for the extracted PRoot native libraries, `versionCode = 10011`, `versionName = "0.0.11-shagor"`, Supabase BuildConfig fields, dependencies; full-app R8 optimization in release (`optimization.enable = true`, no `packageScope`), minified/shrunk debug build (`isMinifyEnabled`/`isShrinkResources`) with the `DEBUGGABLE_AND_MINIFIED_ENABLED` warning suppressed, `localeFilters = en, bn`, `ExpiredTargetSdkVersion` lint disabled for the intentional targetSdk 28, ABI splits disabled while a bundle task is requested | Builds a much smaller shippable app with correct SDKs, ABI splits/bundle and injectable secrets |
| `app/src/main/AndroidManifest.xml` | Permissions, `App`, `NairaApplication`, `WakeWordForegroundService`, `NairaAccessibilityService`, `SandboxDocumentsProvider`, `naira://auth-callback` | Declares runtime permissions, components, accessibility binding, the sandbox documents provider, deep-link handling; `WRITE_EXTERNAL_STORAGE` has no `maxSdkVersion` cap because the terminal's full access needs it on every Android version while `targetSdk` is 28 | Enables device tools, voice, media, notifications, auth callbacks, terminal file access and accessibility safely |
| `app/src/main/jniLibs/arm64-v8a/libproot_exec.so`, `libproot_loader.so`, `libtalloc.so` | PRoot binaries named as native libraries | Installed into the app's native library directory, which stays executable, so the sandbox can start PRoot | Runs a Linux userland on-device without root; only `arm64-v8a` is shipped |
| `app/src/main/keepRules/rules.keep` | R8/ProGuard keep rules | Preserves reflection/serialization-critical classes in release builds; keeps Rhino JS bindings and suppresses missing optional `java.beans`/`java.lang.management` references | Prevents release-only crashes after shrinking |

### 14.2 `:app` — Entry and AI layer

| File | Key declarations | Why used | Benefits |
|---|---|---|---|
| `App.kt` | `App` | Compose host, edge-to-edge window and navigation root; handles launch intent | Single activity hosting all screens and deep links |
| `NairaApplication.kt` | `NairaApplication` (`Application`, `ViewModelStoreOwner`) | Process-level initialization: connectivity observer, legacy settings import and cleanup, notification channels, accessibility lifecycle; has TODO for crash reporting hook | Shared app state and reliable startup sequencing |
| `ai/AgentContracts.kt` | `AgentEvent`, `AgentFinishReason`, `RetryPolicy`, `RetryAttempt` | Shared contracts for agent run events, completion reasons and retries | Typed lifecycle between runner and ViewModel; predictable retry behavior |
| `ai/AgentOrchestrator.kt` | `SpecialistRole`, `DelegationMode`, `SpecialistTask`, `DelegationRequest`, `SpecialistOutcome`, `DelegationProgress`, `AgentOrchestrator` | Implements `delegate_to_specialists` (planner/analyst/reviewer, parallel or sequential) with count/length/timeout limits | Bounded, inspectable sub-agent reasoning without unbounded cost |
| `ai/AssistantApiService.kt` | `AssistantToolResult`, `AssistantApiService`, `unavailableToolGuidanceFor`, `withUnavailableToolGuidance` | App-facing chat/voice façade: `streamChat`, `runSpecialists`, `generateSpeech`, custom TTS, prompt augmentation helpers, model/tool adapters, HTTPS base URL validation; adds one prompt note when a turn asks for a tool that is switched off | One orchestration surface over Koog + speech with validation and approvals |
| `ai/AssistantGeneration.kt` | `AssistantGenerationParams`, `AssistantGenerationResult` | Provider-neutral request/result models for generation | Decouples callers from provider wire formats |
| `ai/AssistantSampling.kt` | `AssistantSampling` (fixed temperature/top-p profile) | Internal tuned sampling profile applied to every request | Consistent reply behavior without confusing user-facing knobs |
| `ai/ConversationHistory.kt` | `compactConversationHistory`, `takeWithinHistoryBudget` | Trims conversation history to a character budget while preserving recent context | Avoids context-window overflows and reduces token cost |
| `ai/IntentResolution.kt` | `ResolvedRequest`, `IntentResolver`, `IntentRule` | Rule-based reading of the latest user message (including Bangla/indirect phrasing) to infer tool signals | Short messages still reach the right tool without an extra model round trip |
| `ai/Notices.kt` | `List<UIMessage>.expandNotices()` | Splits runtime notices into standalone synthetic user messages | Keeps provider payloads valid and notices visible in history |
| `ai/chat/Image.kt` | `ImageGenerationItem`, `ImageGenSize` | Image generation request item and allowed size enum | Typed image-generation options for tools/providers |
| `ai/chat/Message.kt` | `UIMessage`, `ModelSnapshot` | Canonical conversation message with parts, annotations, metadata, timestamps, model snapshot, visibility/synthetic flags | Serializable provider-neutral chat model used across UI, persistence and Koog mapping |
| `ai/chat/MessageMetadata.kt` | `PartMetadata`, `ClaudeReasoningMetadata`, `OpenAIReasoningMetadata`, `ServerToolProtocol`, `ServerToolMetadata`, `OpenRouterReasoningMetadata`, `GoogleThoughtMetadata`, `GoogleInteractionsMetadata` | Typed schema for provider-specific part metadata | Provider reasoning/tool metadata survives round trips without core-model coupling |
| `ai/chat/StreamChunk.kt` | `StreamChunk` (text/reasoning/tool-call/image/usage events) | Endpoint-independent streaming events produced by Koog transport | UI and handler code process any provider uniformly |
| `ai/chat/StreamChunkHandler.kt` | `StreamChunkHandler` | Merges interleaved stream chunks into a single `UIMessage` by part id | Correct in-place reasoning/text/tool/image streaming |
| `ai/chat/UIMessageAnnotation.kt` | `UIMessageAnnotation.UrlCitation` | Serializable annotation for URL citations | Keeps citation metadata attached to messages |
| `ai/chat/UIMessagePart.kt` | `ToolApprovalState` (`Auto`, `Pending`, `Approved`, `Denied`, `Answered`), `ServerToolStatus`, `ReasoningType`, `UIMessagePart` (`Text`, `Image`, `Video`, `Audio`, `Document`, `Reasoning`, `Search`, `ToolCall`, `ToolResult`, `ServerTool`, `Tool`, `Notice`) | Complete multimodal message-part and tool-approval model | Supports rich content and safe user approval of tool actions |
| `ai/core/MessageRole.kt` | `MessageRole` | Provider-neutral `user`/`assistant`/`system`/`tool` role enum | Reliable role mapping into Koog/provider payloads |
| `ai/core/Reasoning.kt` | `ReasoningLevel` | Normalized reasoning/thinking levels with budget/effort mapping | One thinking-mode model across providers |
| `ai/core/Tool.kt` | `Tool`, `InputSchema` | Internal tool definition and JSON input schema model | Shared representation consumed by the Koog tool bridge |
| `ai/core/Usage.kt` | `TokenUsage` (`merge`, `sum`) | Token accounting across streamed steps | Accurate usage totals for multi-step tool runs |
| `ai/koog/KoogAgentRunner.kt` | `KoogAgentRequest`, `KoogClientPromptExecutor`, `KoogAgentExecution`, `runKoogAgent` | Runs the Koog agent loop: streaming, approval gating, parallel tool batches, tool execution, continuation and finish/retry handling | Core Koog integration that preserves streaming, approvals and tool-result UI behavior |
| `ai/koog/KoogPromptMapper.kt` | `encodeKoogPrompt`, `UIMessage.toKoogMessages`, params/result/token-usage mappers | Converts app messages, attachments, reasoning signatures and generation params to/from Koog types | Single, tested conversion boundary between app model and Koog |
| `ai/koog/KoogProviderFactory.kt` | `KoogChatSettings`, `createAssistantProviderSetting`, `createKoogClient`, `Model.toKoogModel`, `validateHttpsBaseUrl`, `GoogleThoughtSignatureStore` (+ capture client/factory) | Creates provider clients/models, validates HTTPS base URLs and captures Gemini thought signatures | Central provider configuration with URL-safety checks and provider-specific signature preservation |
| `ai/koog/KoogSpecialistRunner.kt` | `runKoogSpecialist`, `Prompt.withOptionalOutputBudget`, `Prompt.withOutputBudget` | Runs delegated specialist prompts with bounded output budget and fixed sampling | Safe, cheap sub-agent invocations with timeout handling |
| `ai/koog/KoogStreamMapper.kt` | `KoogStreamToolCall`, `KoogStreamToolCallAssembler` | Assembles streamed tool-call fragments (name/input deltas) into complete calls | Robust tool-call streaming for all providers |
| `ai/koog/KoogToolBridge.kt` | `KoogToolResult`, `KoogAssistantTool` | Bridges app `ToolSpec`/execution into Koog tool objects, preferring optional plain-text results over JSON | Tool registry stays provider-agnostic while Koog runs calls |
| `ai/koog/OpenAiStreamCompatibility.kt` | `OpenAiStreamChunkNormalizer`, `OpenAiStreamCompatibilityFactory` | Fills missing `id`/`created`/`model`/`object` and `choices` on OpenAI-compatible SSE chunks before Koog decodes them | OpenAI-compatible providers that omit required chunk fields stream without serialization failures |
| `ai/koog/OpenRouterAuthorization.kt` | `sanitizeOpenRouterApiKey`, `normalizeOpenRouterAuthorization` | Cleans OpenRouter keys and normalizes the Authorization header | Prevents malformed-key auth failures |
| `ai/model/Model.kt` | `Model`, `ModelType`, `Modality`, `ModelAbility`, `BuiltInTools`, model filter helpers | Provider-agnostic model metadata and capability filters | Correct model selection, modality gating and capability-aware UI |
| `ai/model/ModelDsl.kt` | `ModelSelector`, `ModelDefinition`, `ModelGroup`, builders, `TokenSpec` | Declarative DSL for model groups and token-matching rules | Concise catalog definitions with predictable matching |
| `ai/model/ModelRegistry.kt` | `ModelData`, `ModelRegistry` | Installs model definitions and overlays models.dev data over rule-based defaults | Rule definitions plus live catalog overrides without code churn |
| `ai/model/ModelsDevCatalog.kt` | `ModelInfo`, `ModelsDevCatalog`, provider/model/modality/limit/votes DTOs | Parses models.dev catalog and indexes models under multiple provider id spellings | Rich model data with alias-aware lookup |
| `ai/util/ErrorParser.kt` | `HttpException` and error parsing helpers | Extracts status/message from provider HTTP error bodies | Consistent, user-readable error mapping |
| `ai/util/FileEncoder.kt` | `EncodedImage`, `ExifTransformType` | Decodes, EXIF-rotates, downscales and JPEG-encodes images for model input | Correct orientation and smaller uploads |
| `ai/util/ImageEncodeCache.kt` | `ImageEncodeCache` | Disk cache of compressed history images | Avoids repeated decode/encode on every request round |
| `ai/util/Json.kt` | `CustomBody` and JSON helpers | Shared provider request JSON construction/parsing helpers | Less duplicated JSON code across adapters |
| `ai/util/RequestLog.kt` | Debug-only request logger | Logs request body only in debug builds and lazily | Debuggability with no release overhead or large-payload serialization |
| `ai/util/Serializer.kt` | `InstantSerializer` | kotlinx-serialization serializer for `Instant` | Consistent timestamp wire format |

### 14.3 `:app` — Core layer

| File | Key declarations | Why used | Benefits |
|---|---|---|---|
| `core/config/Enviroment.kt` | `IMGBB_API_KEY`, `API_KEYS(context)` | Helper access to service keys (ImgBB upload key and the signed-in user's Gemini key) | Central key lookup; the hardcoded ImgBB key is tracked for secure migration in `plans.md` |
| `core/database/LegacyDatabaseFiles.kt` | `LegacyDatabaseFiles` | Renames SQLite database files persisted under the former "Thrisa" name so existing user data keeps loading after the Naira rebrand | Must run before a database helper opens its current name; prevents data loss after rebrand |
| `core/database/alarm/AlarmItem.kt` | `AlarmItem` | Persisted alarm model (fire time, recurrence, enabled state, label) | Typed alarm data shared by SQLite store and alarm tool |
| `core/database/alarm/AlarmRepository.kt` | `AlarmRepository` | Storage-agnostic alarm CRUD/query interface | Keeps alarm tools decoupled from SQLite |
| `core/database/alarm/SqliteAlarmDatabase.kt` | `SqliteAlarmDatabase` | WAL-enabled SQLite helper with mutex, cached items and query methods | Reliable local alarm persistence |
| `core/database/chat/ChatMessage.kt` | `ChatAuthor`, `ChatMessage`, `ChatSession` | Persisted chat message and session models; author stored by name | Stable Recent chat history and future-proof enum persistence |
| `core/database/chat/ChatRepository.kt` | `ChatRepository` | Interface to append/read/delete/clear sessions and observe session list | Decouples Recent UI and ViewModel from SQLite |
| `core/database/chat/SqliteChatDatabase.kt` | `SqliteChatDatabase`, `String.toSingleLineLabel` | WAL-enabled SQLite chat store with mutex, per-session history limit and label helper | Local source of truth for Recent chats; labels for list items |
| `core/database/note/NoteItem.kt` | `NoteItem` | Persisted note model (title, body, tags, timestamps) | Typed notes shared by tools and SQLite store |
| `core/database/note/NoteRepository.kt` | `NoteRepository` | Note CRUD/search interface | Decouples notes tools from SQLite |
| `core/database/note/SqliteNoteDatabase.kt` | `SqliteNoteDatabase` | WAL-enabled SQLite notes store with mutex and observable cache | Reliable local note persistence |
| `core/database/reminder/ReminderItem.kt` | `RecurrenceType`, `ReminderStatus`, `ReminderPriority`, `ReminderItem` | Reminder model plus recurrence/status/priority enums | Shared scheduling payload for tools, UI and notifications |
| `core/database/reminder/ReminderRepository.kt` | `ReminderRepository` | Reminder insert/update/delete/markDone/snooze/query interface with StateFlow | Storage-agnostic reminders backed by local SQLite |
| `core/database/reminder/SqliteReminderDatabase.kt` | `SqliteReminderDatabase` | WAL-enabled local SQLite reminder store with mutex and observable cache | Reliable local reminder persistence |
| `core/database/settings/SqliteSettingsDatabase.kt` | `SqliteSettingsDatabase` (`LEGACY_PREFERENCE_SCOPES`, `migrateAllKnownPreferences`, `exportSnapshot`, `importSnapshot`) | Local SQLite store for every setting, scoped key/value rows with one-time legacy SharedPreferences import and full snapshot export/import | One durable local source of truth for settings and explicit backup/restore |
| `core/database/settings/LocalSettingsStore.kt` | `LocalSettingsStore` (`getString`, `getBoolean`, `putString`, `edit`, ...) | SharedPreferences-shaped facade over `SqliteSettingsDatabase` for one preference scope | Lets existing storage classes use local SQLite with minimal call-site change |
| `core/database/todo/SqliteTodoDatabase.kt` | `SqliteTodoDatabase` | WAL-enabled SQLite to-do store with priority/list/due indexes and observable cache | Fast local to-do persistence |
| `core/database/todo/TodoItem.kt` | `TodoPriority`, `TodoItem` | To-do task model (title, done, priority, due date, list name, tags) | Typed tasks for UI, tools and DB |
| `core/database/todo/TodoRepository.kt` | `TodoRepository` | To-do CRUD/markDone/markUndone/query/flow interface | Decouples to-do tools from SQLite |
| `ui/navigation/NairaNavScaffold.kt` | `NairaNavScaffold` | Navigation3 `NavDisplay` host with back-stack handling and root navigation | One place owning app-level navigation transitions |
| `ui/navigation/Routes.kt` | `Screen` (`Splash`, `Login`, `Register`, `ForgotPassword`, `Main`, `Settings`, `SettingsIntegration`, `Schedule`, `Plugins`, `Extensions`, `Memories`, `Terminal`) | Serializable type-safe navigation keys | Compile-safe routes with argument support |
| `core/notify/AppVisibilityTracker.kt` | `AppVisibilityTracker` | Lifecycle callbacks tracking whether an app activity is visible | Enables correct toast-vs-notification choice |
| `core/notify/AssistantNotifier.kt` | `AssistantNotifier`, `Delivery` | Single message-delivery surface: toast while foreground, notification otherwise, channel creation and fallback | Consistent user feedback from tools, background work and UI |
| `core/notify/MediaNotificationController.kt` | `MediaNotificationController` | Attaches/synchronizes a Media3 media notification for the active player | Lock-screen and system media controls stay in sync with playback |
| `core/prompt/Instructions.kt` | `Instructions` | Builds the stable developer-owned engine system prompt as one XML document in the ten-part structure: identity, mission, environment (user + full character profile), hard rules, capabilities, workflow, output format, edge cases, examples and verification; covers character positive/negative sides, good/bad word registers, content modes (normal, adult, 18+, other), crying/anger and every human feeling, and refers to character fields instead of embedding runtime values | One source of truth for how the engine works and prompt ordering; editing a character or user profile never changes this file |
| `core/prompt/character/AssistantRegistry.kt` | `AssistantRegistry` | Developer-defined character presets (`byId` with Naira fallback); adding a future character is one preset plus one voice entry | Central preset catalog and prompt wiring |
| `core/prompt/character/jervis/JervisPrompt.kt` | `JervisPrompt` | Complete character preset for Jervis: identity, personality, background, behaviour, positive/negative sides, good/bad words, voice, continuity, content mode, moods, feelings, supported languages and knowledge | Built-in character preset |
| `core/prompt/character/naira/NairaPrompt.kt` | `NairaPrompt` | Complete character preset for Naira: identity, personality, background, behaviour, positive/negative sides, good/bad words, voice, continuity, content mode, moods, feelings, supported languages and knowledge | Default built-in character preset |
| `core/prompt/character/venom/VenomPrompt.kt` | `VenomPrompt` | Complete character preset for Venom: alien/monster identity, personality, background, behaviour, positive/negative sides, good/bad words, voice, continuity, content mode, moods, feelings, supported languages and knowledge | Built-in character preset |
| `core/prompt/character/util/Character.kt` | `Character` (`build`) | Structured character data (id, name, fullName, gender, age, origin, summary, identity, personality, background, behaviour, positiveSide, negativeSide, voice, goodWords, badWords, contentMode, continuity, knowledge, language, supportedLanguages, relationship, currentMood, supportedMoods, feelings) and the renderer that generates the character's changeable roleplay instructions and profile inside `Instructions`' `<character>` block | One place owns every character field; editing a preset changes the generated roleplay instructions only |
| `core/prompt/character/util/CharacterGender.kt` | `CharacterGender` | Character gender enum | Typed identity for prompt and voice mapping |
| `core/prompt/character/util/CharacterMoodCatalog.kt` | `CharacterMoodCatalog` (`Family`, `families`, `all`, `familySummary`) | Complete human mood and feeling vocabulary grouped by emotional family: warm/tender, happy/bright, crying/sad, angry/harsh, afraid/anxious, vulnerable/self-conscious, calm/thoughtful and low-energy/physical | One canonical mood list shared by the prompt and the reply decoder |
| `core/prompt/character/util/ContentMode.kt` | `ContentMode` (`NORMAL`, `ADULT`, `EIGHTEEN_PLUS`, `OTHER`, `labelList`, `forRelationship`) | Explicitness modes (normal, adult, 18+, other) and the relationship-to-mode mapping | One gate for how explicit a character turn may be |
| `core/prompt/user/User.kt` | `User` (`build`) | Current user profile data (name, gender, optional email/phone, local time and timezone) and its plain-text renderer placed in `Instructions`' `<user>` block | Personalizes replies using live user data without duplicating it in the engine prompt |
| `core/theme/Color.kt` | `NairaColors` and color tokens | Brand and semantic colors (Aqua, Night, surfaces, text, danger) | Consistent visual identity across screens |
| `core/theme/Dim.kt` | `Dim` | Central spacing/size scale (screen padding, nav bar, mic, card sizes) | Consistent layout metrics |
| `core/theme/SpaceColors.kt` | `SpaceColors`, `DefaultSpaceColors` | Palette for the animated space backdrop derived from Night/Aqua/Lilac/TextHigh | Keeps the space scene inside the existing dark theme tokens |
| `core/theme/Theme.kt` | `NairaTheme`, `LightColors`, `DarkColors`, `NairaShapes` | Material3 theme wrapper with app color schemes and shapes | App-wide consistent Material3 theming |
| `core/theme/Type.kt` | `NairaFontFamily`, `NairaTypography` | Typography tokens using the bundled Inter variable font and weight axes | Consistent type scale and font weights on API 26+ |
| `core/util/DateUtils.kt` | `CurrentDateInfo`, current-date helpers | Bengali-aware current date/time formatting helpers | Accurate date context for prompts and time tools |
| `core/util/GreetingProvider.kt` | `Greeting`, `GreetingSchedule`, `GreetingProvider` | Time-of-day greeting logic in Bangladesh Standard Time | Personalized home hero copy |
| `core/util/NewPipeDownloaderImpl.kt` | `NewPipeDownloaderImpl` | NewPipeExtractor `Downloader` implementation backed by the app HTTP client | Lets NewPipe extract YouTube streams without extra networking |
| `core/util/NewPipeExtractorInstance.kt` | `NewPipeExtractorInstance` | Singleton initialization of the NewPipe extractor | Thread-safe reuse of extractor setup |
| `core/util/YouTubeLinkFormat.kt` | `extractYouTubeVideoId`, `canonicalWatchUrl`, `looksLikeYouTubeUrl`, duration formatters | Pure YouTube URL/video-id/duration helpers | Robust media-tool inputs without Android/network dependencies |

### 14.3b `:app` — Core services, audio, sync and tool executors

| File | Key declarations | Why used | Benefits |
|---|---|---|---|
| `core/service/NetworkConnectivity.kt` | `hasValidatedInternet`, `hasAnyValidatedNetwork` | Checks Android validated-network capability | Avoids doomed requests on captive portals and offline devices |
| `core/service/SettingsBackupRepository.kt` | `SettingsBackupResult`, `SettingsBackupRepository` | Explicitly backs up the local settings snapshot and the user's Markdown memory files to Supabase `settings_backups` and restores both on-device | Local-first settings and memories with user-triggered cloud backup and restore |
| `core/service/SupabaseAuthService.kt` | `UpdateResult`, `RegisterResult`, `SupabaseSessionStatus`, `SupabaseUser`, `SupabaseAuthService`, `AuthErrorMessages` | Authentication façade: sign in/up, session status, password update/reset, friendly errors | Single auth surface shared by UI and storage layers |
| `core/service/SupabaseClientProvider.kt` | `SupabaseClientProvider` | Lazily creates the Supabase client and observes session changes | One client lifecycle and auth-state source |
| `core/service/SupabaseConfig.kt` | `SupabaseConfig` | Validates configured Supabase URL/key from BuildConfig | Clear failure when project configuration is missing |
| `core/service/SupabaseRestClient.kt` | `SupabaseRestClient` | Low-level PostgREST get/upsert/patch/delete using the user's access token | Small typed REST layer for sync stores |
| `core/service/SupabaseSession.kt` | `SupabaseSession`, `SupabaseSessionStore` | Persists and restores Supabase session tokens | Login survives process restarts |
| `core/service/cricket/CricApiService.kt` | `CricApiService` | Fetches live matches, match lists and scorecards from CricAPI | Data source for the cricket tool |
| `core/service/image/GeminiImageGenerationService.kt` | `GeneratedImage`, `GeminiImageGenerationService` | Generates/edits images with Gemini and saves them to Pictures/Naira | Image generation capability with local gallery output |
| `core/service/image/ImgbbStorage.kt` | `ImgbbImage`, `ImgbbSize`, upload/error DTOs, `ImgbbException`, `ImgbbStorage` | Uploads images to ImgBB and returns resized URLs | Shareable image links for tools and messages |
| `core/service/image/InlineImage.kt` | `InlineImage`, `InlineImage.Loaded` | Loads attached images with EXIF rotation, downscale and JPEG compression | Efficient, correctly oriented model vision input |
| `core/service/screen/NairaAccessibilityService.kt` | `NairaAccessibilityService` | Accessibility service powering screen reading, gestures, screenshots and global actions | Enables the independent phone screen tools |
| `core/service/screen/ScreenAccessEnablement.kt` | `isServiceEnabledInList`, `flattenedServiceMatches` | Pure parsing of the Accessibility enabled-services setting | Reliable, unit-testable accessibility status detection |
| `core/service/weather/WeatherService.kt` | `WeatherReport`, `WeatherDay`, `WeatherService` | Fetches current weather and forecast for Dhaka or another place | Powers the weather tool and home Weather card |
| `core/service/wikipedia/WikipediaApiService.kt` | `WikipediaApiService` | Searches Wikipedia and reads article summaries | Data source for the Wikipedia tool |
| `core/sound/AppMediaPlayer.kt` | `AppMediaPlayer` | Singleton Media3 ExoPlayer session for YouTube tools, media session and notification sync | One active audio stream; playing a new track replaces the old one |
| `core/sound/GeminiLiveConversation.kt` | `GeminiLiveConversation` | Hands-free Gemini Live speech-to-speech session including tool calls and transcripts | Low-latency live voice pipeline |
| `core/sound/GeminiSchemaSanitizer.kt` | `GeminiSchemaSanitizer` | Reduces tool schemas to the JSON Schema subset Gemini accepts | Prevents Live setup schema rejection |
| `core/sound/MediaSessionController.kt` | `MediaSessionController` | Owns the Android `MediaSession` for lock-screen/system media controls | App behaves like a proper media app |
| `core/sound/ModuleSpeechToText.kt` | `ModuleSpeechToText` | Connects `:speech` ASR controllers to the app voice loop | Bridges module ASR providers into app voice sessions |
| `core/sound/SpeechToText.kt` | `SpeechToText`, `SpeechToTextFactory`, `SystemSpeechToText` | Cold-flow speech recognition wrapper and engine selection | Provider-agnostic ASR interface for voice and chat input |
| `core/sound/SpokenSpeechTracker.kt` | `SpokenSpeechTracker` | Determines which complete sentence of a streaming reply to speak next | Smooth, low-latency TTS while text streams in |
| `core/sound/TextToSpeech.kt` | `SpeechEngine`, `TextToSpeech` | Speaks with the selected offline Mithi (Neko Speak) or Gemini TTS engine and reuses engine state | Lower utterance latency and consistent voice selection |
| `core/sound/VideoPlaybackController.kt` | `VideoPlaybackController` | Hand-off seam between the video tool and the in-app video popup | Lets background tool code request UI playback safely |
| `core/sound/VoiceChatController.kt` | `AssistantReply`, `VoiceChatController` | Contract between the voice loop and chat state | Keeps voice orchestration decoupled from chat UI |
| `core/sound/VoiceConversation.kt` | `VoiceState`, `VoiceConversation` | Listen → model → speak loop with streaming sentence chunks | Core local voice assistant pipeline |
| `core/sound/VoiceSessionController.kt` | `VoicePipeline`, `VoiceSessionController` | Shared interface and pipeline enum for voice sessions | Interchangeable voice implementations |
| `core/sound/VoiceSessionFactory.kt` | `VoiceSessionFactory` | Selects local vs Gemini Live pipeline and converts `ToolSpec` into Live declarations | Single pipeline selection point with schema sanitization |
| `core/sound/WakeWordDetector.kt` | `WakeWordDetector` | Captures microphone audio and runs on-device wake-word detection | Hands-free activation without cloud cost |
| `core/sound/live/GeminiLiveAudioInput.kt` | `GeminiLiveAudioInput` | Streams microphone PCM (mono 16-bit, 16 kHz) to a Live session | Immediate audio upload without buffering a whole utterance |
| `core/sound/live/GeminiLiveAudioOutput.kt` | `GeminiLiveAudioOutput` | Streams model audio chunks into a single `AudioTrack` | Playback starts as soon as the first chunk arrives |
| `core/sound/live/GeminiLiveProtocol.kt` | `GeminiLiveSpec`, `GeminiLiveVoiceModel`, `GeminiLiveFunctionDeclaration`, `GeminiLiveFunctionCall`, `GeminiLiveFunctionResponse`, `GeminiLiveEvent`, `GeminiLiveSessionConfig`, `GeminiLiveProtocol` | Wire constants and DTOs for the Gemini Live API | Typed, centralized Live protocol definitions |
| `core/sound/live/GeminiLiveSession.kt` | `GeminiLiveSession` | One WebSocket session: setup, server events flow, audio/activity/tool-result pushes | Isolated Live transport with narrow responsibilities |
| `core/tools/executor/AlarmToolExecutor.kt` | `AlarmToolExecutor` | Executes alarm tool actions against the alarm repository/Clock handoff | Backend for the alarm management tool |
| `core/tools/executor/AppToolExecutor.kt` | `InstalledAppInfo`, `AppToolExecutor`, `AppMatchResult` | Lists installed apps, opens apps and checks installation with fuzzy matching | Reliable app automation and app discovery |
| `core/tools/executor/CalendarToolExecutor.kt` | `CalendarToolExecutor` | Reads and writes Android Calendar events | Calendar management tool backend |
| `core/tools/executor/CommunicationToolExecutor.kt` | `CommunicationToolExecutor`, `EmailRecipientResolution` | Finds email contacts, drafts email/SMS and shares text through Android intents | User-controlled communication that never silently sends |
| `core/tools/executor/CricketToolExecutor.kt` | `CricketToolExecutor` | Executes live cricket score/fixture/scorecard queries | Cricket report tool backend |
| `core/tools/executor/DeviceToggleToolExecutor.kt` | `DeviceToggleToolExecutor` | Flashlight, Bluetooth and Wi-Fi controls (off-main-thread torch callback) | Safe device toggle actions |
| `core/tools/executor/DeviceToolExecutor.kt` | `DeviceToolExecutor` | Returns device information and battery status | Device context tool backend |
| `core/tools/executor/MediaToolExecutor.kt` | `MediaToolExecutor` | Phone alert, media playback control, volume and media status | Media control backend |
| `core/tools/executor/NairaDeveloperInfoToolExecutor.kt` | `executeNairaDeveloperInfo` | Returns public identity and developer information about Naira | Assistant self-knowledge tool |
| `core/tools/executor/NotificationToolExecutor.kt` | `NotificationToolExecutor` | Shows toast/notification through `AssistantNotifier` | One user-feedback path for tools and app features |
| `core/tools/executor/RandomToolExecutor.kt` | `RandomPictureResult`, `RandomToolExecutor` | Random numbers, booleans/coins and local photos | Random management tool backend |
| `core/tools/executor/ReminderToolExecutor.kt` | `ReminderToolExecutor` | Executes reminder tool actions | Reminder management backend |
| `core/tools/executor/ScreenToolExecutor.kt` | `ScreenToolExecutor` | Screen read, tap, long-press, swipe, scroll and screenshot via accessibility | Phone screen control backend |
| `core/tools/executor/StreamToolExecutor.kt` | `StreamToolExecutor` | NewPipe YouTube search/stream info/audio/video playback on IO threads | Media streaming tool backend |
| `core/tools/executor/TimeToolExecutor.kt` | `TimeToolExecutor` | Returns current date, time, timezone, offsets and timestamps | Reliable time calculations for the model |
| `core/tools/executor/TodoToolExecutor.kt` | `TodoToolExecutor` | Executes to-do tool actions | To-do management backend |
| `core/tools/executor/ToolArgumentParsing.kt` | `parseToolTags` | Parses and validates tag array arguments | Shared safe argument parsing for tag-aware tools |
| `core/tools/executor/WeatherToolExecutor.kt` | `executeWeatherReport` | Handles weather tool calls and returns structured error JSON | Weather tool backend with consistent errors |
| `core/tools/executor/WikipediaToolExecutor.kt` | `WikipediaToolExecutor` | Handles Wikipedia search/article tool calls | Wikipedia tool backend |
| `core/tools/skill/BuiltInSkills.kt` | `BuiltInSkill`, `BuiltInSkills` (`create_image_with_chatgpt.md`, `use_local_terminal.md`) | Built-in Markdown skills seeded into `skill_db` on first use, each with its required tools | Gives the model reusable Markdown playbooks with no code-side schema |
| `core/tools/DescriptionMetadataStore.kt` | `DescriptionMetadataStore` | Atomic description map (`skill_meta.json` / `memory_meta.json`) with backup recovery | Catalog descriptions survive crashes and never leave half-written state |
| `core/tools/skill/LegacySkillRecord.kt` | `LegacySkillRecord` | One old structured JSON skill record and its Markdown rendering | Existing authored skills migrate into Markdown files without data loss |
| `core/tools/skill/SkillCatalogPrompt.kt` | `String.withSkillCatalog` | Appends the compact `<skill_catalog>` block (names and descriptions only) to the system prompt | The model sees what skills exist and reads a body on demand |
| `core/tools/skill/SkillManager.kt` | `SkillFileInfo`, `SkillManager` | Per-user Markdown skill library under `filesDir/skill_db/<user>/`: list, catalog, read, create, edit, patch, rename, describe, delete, built-in seeding and legacy migration | One safe, atomic owner of the Markdown skill files |
| `core/tools/memory/MemoryManager.kt` | `MemoryManager` | Per-user category-based Markdown memory library under `filesDir/memory_db/<user>/` that starts empty: list (with per-file usage), full prompt block with any number of files, read, remember (extract categories and apply insert/update/remove/merge across a category's related-file chain, spilling into `preferences_2.md` when a file is full), write, append, edit, patch, rename, describe, delete | One safe, atomic owner of the Markdown memory category files |
| `core/tools/memory/MemoryLimits.kt` | `MemoryLimits` (`MAX_FILE_CHARACTERS`, `MAX_ENTRIES_PER_FILE`, `MAX_ENTRY_CHARACTERS`, `baseName`, `relatedIndex`, `relatedName`, `fits`, `accepts`, `entryCount`, `violation`) | Per-file limits and the related-file chain naming shared by the manager, the tools, the prompt and the Memories screen | A category that reaches its limit spills into related numbered files instead of refusing the fact |
| `core/tools/memory/MemoryFileInfo.kt` | `MemoryFileInfo` | Stored memory category file name, compact description and measured usage (`characters`, `entries`, `full`, `usage`) | Typed listing model for the memory catalog and Memories screen |
| `core/tools/memory/MemoryPrompt.kt` | `String.withMemoryContext` | Appends the `<memory>` block with saved memory category bodies, the per-file limits and the related-file spill rule to the system prompt | The model knows what it remembers without a search step and how to keep remembering past a full file |
| `core/tools/memory/MemoryOffer.kt` | `MemoryOffer` (`isEnabled`, `unavailableGuidance`, `guidanceByTool`) | Single gate for whether the memory tools and `<memory>` block are offered | The Memories screen toggle is enforced in one place |
| `core/tools/memory/MemoryTools.kt` | `MemoryTools` (`memory_remember`, `memory_list`, `memory_read`, `memory_write`, `memory_edit`, `memory_delete`) | Wire names of the six category memory tools | One source for the memory tool contract |
| `core/tools/memory/MemoryOperation.kt` | `MemoryOperation` (`Action` insert/update/remove/merge) | One extracted category change with content and match text | Typed memory extraction contract |
| `core/tools/memory/MemoryOperationResult.kt` | `MemoryOperationResult` | What one applied memory operation did (outcome, changed) | Typed result for the model and callers |
| `core/tools/skill/SkillMarkdownImport.kt` | `readSkillMarkdown`, `MAX_SKILL_IMPORT_BYTES` | Bounded strict-UTF-8 import of a picked `.md` file | Safe Markdown import with a 1 MiB limit |
| `core/tools/skill/SkillOffer.kt` | `SkillOffer` (`isEnabled`, `unavailableGuidance`, `guidanceByTool`) | Single gate for whether `skill_*` tools and the catalog are offered | The Skills screen switch is enforced in one place |
| `core/tools/skill/SkillTools.kt` | `SkillTools` (`skill_list`, `skill_read`, `skill_create`, `skill_edit`, `skill_delete`) | Wire names of the five saved-skill tools | One source for the skill tool contract |

### 14.3c `:app` — Terminal (`sandbox/` and `presentation/terminal/`)

Everything terminal-related lives in two package trees inside `:app`, one type per file and short files grouped by role: `com.naira.assistant.sandbox` (`sandbox/`: the PRoot sandbox core, with `files/` for path resolution and file tools, `jobs/` for durable jobs, `manager/` for the `SandboxManager` implementation, `packages/` for apk and apt, `process/` for process lifecycle and `rootfs/` for install) and `com.naira.assistant.presentation.terminal` (`presentation/terminal/settings/` for Settings → Terminal, `tool/` for the independent terminal tools, `tool/result/` for tool envelope helpers and `ui/` for the terminal screen).

The on-device Linux terminal: a PRoot userland (Alpine, Debian or Ubuntu) installed under `filesDir`, with durable shell jobs, direct file tools and package management. Ported from Agora's Local Sandbox; each `shell_*` and `file_*` tool is registered independently through `TerminalManagement`.

| File | Key declarations | Why used | Benefits |
|---|---|---|---|
| `sandbox/RootfsInstallPhase.kt` | `RootfsInstallPhase` | Phases of a rootfs install shown on the terminal screen | One typed phase model for progress reporting |
| `sandbox/SandboxDistribution.kt` | `SandboxDistribution` | Alpine/Debian/Ubuntu descriptors (id, version, description, package manager, quick packages, download size) | Typed selectable environments sharing one home |
| `sandbox/SandboxManager.kt` | `SandboxManager` (`SandboxResult`, `GrepMatch`, `PackageInfo`) | Interface for the sandbox: distribution, install, cancel, jobs, file tools, packages, `isInstalled()`, `sharedStoragePath()` and `stopAllJobs()` | One contract for the PRoot implementation and test fakes |
| `sandbox/SandboxManagerFactory.kt` | `SandboxManagerFactory` | Factory contract returning the process-shared manager | Flavor-neutral access to the sandbox |
| `sandbox/SandboxMirror.kt` | `SandboxMirror` | Package-source mirrors (official, Aliyun, Huawei, NJU, TUNA) | Faster downloads; archives stay SHA-256 verified |
| `sandbox/SandboxNativeBinaries.kt` | `SandboxNativeBinaries` | Cached check that the bundled arm64 PRoot binaries are installed | Unsupported devices report the terminal as unavailable |
| `sandbox/SandboxRuntime.kt` | `SandboxRuntime` | Process-shared entry point that lazily creates the one manager | Every consumer shares one rootfs mutation lock |
| `sandbox/SandboxSharedStorageAccess.kt` | `SandboxSharedStorageAccess` (`isGranted`, `missingPermissions`), `SHARED_STORAGE_REMEDY`, `SHARED_STORAGE_UNREACHABLE` | The permission half of full access: the legacy-view rule by Android version, the refusal text and message check | Shared storage is mounted only after the user turned Sandbox off and Android granted access |
| `sandbox/files/PortableGlobMatcher.kt` | `PortableGlobMatcher` | Glob matcher for `*`, `**`, `?` and character classes | File matching that works on every supported API level |
| `sandbox/files/ResolvedSandboxPath.kt` | `ResolvedSandboxPath` | A guest path mapped to its host file plus mount roots | Typed result of sandbox path resolution |
| `sandbox/files/SandboxFileEditor.kt` | `SandboxFileEditor.fileEdit` | Applies file_edit batches to a sandbox file and writes the result atomically | Edits keep working while a background job runs |
| `sandbox/files/SandboxFileReader.kt` | `SandboxFileReader.fileRead`, streaming SHA-256 | Bounded reads with a whole-file hash for `expected_sha256` | Reads never load more than the limit |
| `sandbox/files/SandboxFileSearch.kt` | `SandboxFileSearch.fileGlob`, `fileGrep` | Glob and regex search over sandbox files that never leaves the sandbox | Search without spawning a shell |
| `sandbox/files/SandboxFileWriter.kt` | `SandboxFileWriter.fileWrite`, `writeAtomically` | Atomic writes guarded by an optional expected SHA-256 | A failed write never leaves a partial file |
| `sandbox/files/SandboxPathResolver.kt` | `SandboxPathResolver` | Maps guest paths to host files across the rootfs/home/shared mounts without following links outside them; refuses `/mnt/shared` while closed | Path-traversal-safe file tools |
| `sandbox/files/SandboxStorageUsage.kt` | `SandboxStorageUsage.privateBytes` | Counts private rootfs and home usage | Disk usage shown on the terminal screen |
| `sandbox/files/SandboxTreeDeletion.kt` | `SandboxTreeDeletion.delete` | Deletes a sandbox tree without following links out of its root | Safe reset and cleanup |
| `sandbox/files/SandboxVirtualPaths.kt` | `SandboxVirtualPaths` (`normalize`, `globMatch`) | Guest path normalization and relative glob resolution | Consistent search roots |
| `sandbox/files/documents/SandboxDocumentsProvider.kt` | `SandboxDocumentsProvider` | Exposes the sandbox as a documents provider | Sandbox files reachable from other apps |
| `sandbox/files/documents/SandboxRootOpener.kt` | `SandboxRootOpener` (`openSandboxRoot`) | Opens the sandbox in the system file picker | One entry point for the file picker |
| `sandbox/jobs/SandboxJobEntry.kt` | `SandboxJobEntry` | In-memory job state: record, output buffer, execution job, persistence failure | Live execution state stays out of the saved record |
| `sandbox/jobs/SandboxJobFiles.kt` | `SandboxJobFiles` | Persists job metadata and output through two atomic slots | A crash never publishes half-written output |
| `sandbox/jobs/SandboxJobOutput.kt` | `SandboxJobOutput` | UTF-8 byte ring that retains the tail of a job transcript | Bounded memory for long-running output |
| `sandbox/jobs/SandboxJobPayload.kt` | `SandboxJobPayload` | Renders a job as the JSON envelope the tool returns | One envelope shape for get, list, stop and acknowledge |
| `sandbox/jobs/SandboxJobRecord.kt` | `SandboxJobLimits`, `SandboxJobJson`, `SandboxJobRecord` | Limits, shared state names and the persisted job metadata | One serializable record schema |
| `sandbox/jobs/SandboxJobStore.kt` | `SandboxJobStore` | Durable shell jobs: restart recovery, damaged-metadata quarantine, start/get/list/stop, stop-all, reset, timed_out state and admission limits | Long commands outlive a wait, stay inspectable and one corrupt job file never disables the terminal |
| `sandbox/manager/ProotSandboxManager.kt` | `ProotSandboxManager` | The PRoot `SandboxManager`: wires the layout, selection store, operation state, install step, jobs, files and package operations under one mutation lock | Single authority over the rootfs and its lock |
| `sandbox/manager/ProotSandboxManagerFactory.kt` | `ProotSandboxManagerFactory` | Keeps one manager for the whole process | Shared scope and lock for all callers |
| `sandbox/manager/RootfsInstallation.kt` | `RootfsInstallation.install` | Installs into staging, verifies the shell and linker, then publishes in one move | A failed install leaves no half rootfs behind |
| `sandbox/manager/RootfsRepairs.kt` | `RootfsRepairs.apply` | Legacy repairs before a command: mount targets, plain-HTTP repos, certificates, base metadata, root home | Rootfs installed by older Naira versions keeps working |
| `sandbox/manager/SandboxBinaries.kt` | `SandboxBinaries` | Checks for `/bin/sh` and the dynamic linker, and repairs Alpine's shell from busybox | Broken legacy rootfs still runs commands |
| `sandbox/manager/SandboxDistributionStore.kt` | `SandboxDistributionStore` | Reads and atomically replaces the saved distribution | A crash cannot leave the selection half written |
| `sandbox/manager/SandboxLayout.kt` | `SandboxLayout` | Host paths: rootfs per distribution, staging, shared home, jobs dir, selection file | One place for every sandbox path |
| `sandbox/manager/SandboxMessages.kt` | `SandboxMessages` | User-facing snackbar texts of the terminal manager | Strings stay in one place |
| `sandbox/manager/SandboxOperationState.kt` | `SandboxOperationState` | Observable busy/progress/output state, the one-operation-at-a-time runner, completion-based cleanup for user cancellation and reset cancellation | The screen observes one state; operations never overlap and can be cancelled even before a coroutine starts |
| `sandbox/manager/SandboxPackageOperations.kt` | `SandboxPackageOperations` | Runs a package call under the mutation lock on a prepared rootfs and records the backend error | Package flows share the locking and error contract |
| `sandbox/manager/SandboxPackages.kt` | `SandboxPackages` | Picks apk or apt by distribution and exposes list/install/remove/upgrade | One package facade for both backends |
| `sandbox/manager/SharedStorageMount.kt` | `SharedStorageMount` (`hostDir`, `pathOrNull`) | The one gate for shared storage: Sandbox off and the permission granted | Both the PRoot mount and the file tools consult the same rule |
| `sandbox/download/CancellationInputStream.kt` | `CancellationInputStream` | Checks coroutine cancellation around every read | A cancelled download or extraction stops promptly |
| `sandbox/download/DownloadProgress.kt` | `DownloadProgress` (`fraction`, `downloadedBytes`, `totalBytes`, `percent`) | One typed transfer/extraction progress value with a whole-number percentage | The screen shows the same percentage for rootfs, extraction and package downloads |
| `sandbox/download/DownloadRequest.kt` | `DownloadRequest` | One file fetch: equivalent sources, destination, expected size/checksum, retry and validation rules | Shared description of a verified mirror download |
| `sandbox/download/DownloadResult.kt` | `DownloadResult` | Verified byte count and optional SHA-256 of a download | Typed completion result |
| `sandbox/download/ProgressInputStream.kt` | `ProgressInputStream` | Counts bytes read through a stream and reports whole-percent progress | Extraction shows a real percentage |
| `sandbox/download/SandboxDownloader.kt` | `SandboxDownloader.download` | Fetches from mirror sources in order with retry, HTTP Range resume, size/SHA-256/validator checks and prompt cancellation | One reliable download path for rootfs, Alpine indexes and packages |
| `sandbox/packages/AlpineApkIndex.kt` | `AlpineApkIndex.parse` | Parses the APKINDEX listing of available Alpine packages (including `C:` checksum and `S:` size) | Host-side reads without the guest |
| `sandbox/packages/AlpineDownloads.kt` | `AlpineDownloads.fetch`, `httpsUrl` | Downloads one Alpine index or package archive over HTTPS with the official CDN fallback and APK verification | Shared host download for package operations |
| `sandbox/packages/AlpineIndexFetcher.kt` | `AlpineIndexFetcher.fetch` | Downloads and merges the APKINDEX of every repository the mirror publishes | Newest version wins across main and community |
| `sandbox/packages/AlpineInstalledDb.kt` | `AlpineInstalledDb.read` | Reads `lib/apk/db/installed`, the authoritative installed list | Package list without running apk |
| `sandbox/packages/AlpinePackageChanges.kt` | `AlpinePackageChanges.collect` | Resolves which Alpine packages an install or upgrade adds, replaces or removes | Host-side fallback dependency resolution |
| `sandbox/packages/AlpinePackageInstaller.kt` | `AlpinePackageInstaller.apply` | Stages resolved archives inside the guest and installs them offline, reusing only verified cached archives | One transaction for the resolved change set |
| `sandbox/packages/AlpinePackageMetadataStore.kt` | `AlpinePackageMetadataStore` | Tracks base and explicit Alpine packages and normalizes `world` | Correct upgrades; base packages stay protected |
| `sandbox/packages/AlpineVersions.kt` | `AlpineVersions.compare` | Orders Alpine version strings the way apk does | Correct upgrade decisions |
| `sandbox/packages/ApkArchiveVerifier.kt` | `ApkArchiveVerifier.mismatch` | Verifies an Alpine `.apk` archive against its APKINDEX `Q1` checksum by hashing gzip members | Corrupt or truncated package archives are rejected before staging |
| `sandbox/packages/AptPackageBase.kt` | `AptPackageBase.prepare` | Records the apt base package set and writes the daemon-blocking `policy-rc.d` | Base packages stay protected and installs stay noninteractive |
| `sandbox/packages/AptPackageNames.kt` | `AptPackageNames` (`valid`, `operand`, `matches`) | Package-name rules shared by the apt flows | One validation and matching rule |
| `sandbox/packages/AptProgress.kt` | `AptProgress` (`percent`, `isProgressLine`) | Parses apt-get's `Progress: [ xx%]` status lines | apt downloads show the same percentage bar as host downloads |
| `sandbox/packages/DpkgStatus.kt` | `DpkgStatus.readInstalled` | Parses `/var/lib/dpkg/status` into installed packages | Installed list and change detection without calling dpkg |
| `sandbox/packages/FullPkgEntry.kt` | `FullPkgEntry` | One parsed APKINDEX package entry with checksum and size | Typed package data for the host-side resolver |
| `sandbox/packages/PackageCommandRunner.kt` | `PackageCommandRunner.run` | Runs one package-manager command in the guest and streams whole output lines | Live install output; cancellation never starts a process |
| `sandbox/packages/ProotAlpinePackages.kt` | `ProotAlpinePackages` | Alpine install, remove and upgrade via the guest's `apk` with a host-side index fallback | Alpine package management |
| `sandbox/packages/ProotAptPackages.kt` | `ProotAptPackages` | Debian/Ubuntu `apt-get` install, remove and upgrade with base-package protection | apt package management |
| `sandbox/packages/SandboxOutputLines.kt` | `SandboxOutputLines` | Splits package-manager output into whole, bounded lines | Readable live install output |
| `sandbox/packages/ShellQuote.kt` | `ShellQuote.wrap` | Quotes one argument for the guest shell | Shared safe quoting for apk and apt commands |
| `sandbox/process/ProotProcessRunner.kt` | `ProotProcessRunner` | Builds the `proot` command line (bind mounts, `/home/naira`, environment) and interrupts an orphaned PRoot | Correct guest paths and safe cleanup after a restart |
| `sandbox/process/SandboxProcessIdentity.kt` | `SandboxProcessIdentity` | Identity of a running guest process, persisted with the job | An orphan can be verified before it is interrupted |
| `sandbox/process/SandboxProcessRunner.kt` | `SandboxProcessRunner` | Starts a process under an optional start lock, drains bounded merged output, enforces the runtime cap | One owner of process lifecycle |
| `sandbox/rootfs/AndroidSystemCertificates.kt` | `AndroidSystemCertificates` | Seeds the device's CA bundle into the rootfs | Guest `apt`/`apk` TLS verification works |
| `sandbox/rootfs/ProotRootfsInstaller.kt` | `ProotRootfsInstaller.install` | Downloads, verifies, extracts and configures a pinned rootfs into a staging directory, keeping a verified archive for reuse | Reproducible, verified environment installs |
| `sandbox/rootfs/RootfsArchiveDownloader.kt` | `RootfsArchiveDownloader` | Downloads the archive through the shared downloader (size + SHA-256, fallback, resume) and probes the HTTPS package index | A bad mirror is visible and skipped before the first install |
| `sandbox/rootfs/RootfsArchiveExtractor.kt` | `RootfsArchiveExtractor.extract` | Extracts a rootfs tarball through guest-aware path resolution | Safe extraction that keeps guest links |
| `sandbox/rootfs/RootfsCatalog.kt` | `RootfsCatalog` (`archiveUrl`, `archiveUrls`, `archiveSha256`, `archiveBytes`) | Pinned archive URLs, sizes and SHA-256 per distribution | One place for the verified downloads |
| `sandbox/rootfs/RootfsConfigurator.kt` | `RootfsConfigurator` (`configure`, `configureSources`, `usePlainHttp`) | Brings a rootfs to the expected layout and package sources | New and legacy rootfs get the same configuration |
| `sandbox/rootfs/RootfsFiles.kt` | `RootfsFiles` | Creates directories and configuration files inside a rootfs without following guest links out | Safe configuration writes |
| `sandbox/rootfs/RootfsSources.kt` | `RootfsSources` | Repository URLs and `toPlainHttp` for the guest package sources | Mirror and plain-HTTP rules stay together |
| `presentation/terminal/settings/SandboxSettingsStorage.kt` | `SandboxSettingsStorage` | Device-local terminal settings: Local Terminal switch (off by default), Sandbox switch (on by default) and the package mirror | The user decides whether the terminal is offered and whether it may leave its sandbox |
| `presentation/terminal/settings/TerminalSettingsController.kt` | `TerminalSettingsController` | Applies the switches, stops jobs when confining, and runs the storage-permission round trip | The permission flow lives with the terminal, not in the settings screen |
| `presentation/terminal/settings/TerminalSettingsPage.kt` | `TerminalSettingsPage` | Settings category: Local Terminal switch, Sandbox switch and the Manage Terminal entry | The user opts the terminal in, decides its reach and reaches its setup |
| `presentation/terminal/settings/TerminalSettingsState.kt` | `TerminalSettingsState` | Observable state of the two Settings → Terminal switches | State survives recomposition and mirrors storage |
| `presentation/terminal/tool/TerminalAction.kt` | `TerminalAction`, `wireName`, `needsUserApproval` | The independent terminal tool names and the single approval predicate | Chat approval and callers without approval can never disagree |
| `presentation/terminal/tool/TerminalApproval.kt` | `terminalApprovalRequired` | The tool name in a call that needs on-screen approval, or null | One approval check for the dispatcher and the live session |
| `presentation/terminal/tool/TerminalCallBudget.kt` | `TerminalCallBudget`, `withCallBudget` | Call budget, wait limits and helpers; a timeout becomes a model-readable error result | A slow tool never cancels the whole agent turn |
| `presentation/terminal/tool/TerminalFileActions.kt` | `TerminalFileActions` | The file_read/write/edit/multi_edit/glob/grep actions | File actions stay bounded and inside the sandbox |
| `presentation/terminal/tool/TerminalJobWaiter.kt` | `TerminalJobWaiter` | Polling waits over durable jobs for foreground shell runs and `shell_job_wait`; timeout envelopes carry the latest output snapshot | A wait expiry hands back the same job plus what it already printed, instead of killing it |
| `presentation/terminal/tool/TerminalManagementArgs.kt` | `TerminalManagementArgs`, `TerminalFileEditArgs` | Arguments shared by the independent terminal tools | Typed arguments decoded straight from the call |
| `presentation/terminal/tool/TerminalOffer.kt` | `TerminalAvailability`, `TerminalOffer` (`availability`, `unavailableGuidance`, `guidanceByTool`) | Whether the tool is offered this turn and what to say when it is not | The switch and device check are enforced in one place |
| `presentation/terminal/tool/TerminalOutcome.kt` | `TerminalOutcome`, `TerminalModelText` | Both result forms: the JSON envelope for the UI and the plain text the model reads; successful model text is bounded at `ShellLimits.MODEL_TEXT_LENGTH_LIMIT` with an explicit truncation notice | One result contract for every action; a huge command can never overflow the model context |
| `presentation/terminal/tool/TerminalSession.kt` | `TerminalSession.withManager` | Runs an action against the installed sandbox and converts failures into error envelopes | One error contract for every action |
| `presentation/terminal/tool/TerminalSetupGuidance.kt` | `TerminalSetupGuidance` | Says why the sandbox cannot run a command and what the user does about it | The model gets actionable setup steps |
| `presentation/terminal/tool/TerminalShellList.kt` | `TerminalShellList.envelope` | The `shell_list` result: installed state, description, `access`, `shared_storage` and setup | The model sees what is installed and reachable |
| `presentation/terminal/tool/TerminalStorageNote.kt` | `TerminalStorageNote` | Adds a warning when a shell command names device storage | The model never reports an unmounted /mnt/shared as empty |
| `presentation/terminal/tool/TerminalManagement.kt` | `TerminalManagement` | Provider of the independent terminal tools: each `shell_*`/`file_*` tool has its own schema, availability, approval gate and handler (`shell_job_get` also accepts `head_lines`/`tail_lines`) | One class owns the terminal tools end to end |
| `presentation/terminal/tool/TerminalToolContracts.kt` | `TERMINAL_MANAGEMENT_TOOL_TIMEOUT_MILLIS`, `TERMINAL_DEFAULT_WAIT_MILLIS`, `TERMINAL_SETUP_PATH` | Budgets and the setup path shown to the model | One source for the terminal limits |
| `presentation/terminal/tool/TerminalToolExecutor.kt` | `TerminalToolExecutor` | Routes one independent terminal tool into the sandbox: argument decoding, call budget, dispatch; background `shell_exec` defaults to the full runtime cap | One robust boundary between the tool call and the PRoot sandbox |
| `presentation/terminal/tool/result/ShellFileEdit.kt` | `ShellFileEdit` | One replacement inside a file_edit batch | Typed edit model |
| `presentation/terminal/tool/result/ShellFileEditResult.kt` | `ShellFileEditResult` | Result of a file edit with replacements, hash and snippets | Typed edit result |
| `presentation/terminal/tool/result/ShellFileReadResult.kt` | `ShellFileReadResult` | Result of a bounded read with offsets, hash and truncation | Typed read result |
| `presentation/terminal/tool/result/ShellGrepMatch.kt` | `ShellGrepMatch` | One regex match with optional context lines | Typed grep result |
| `presentation/terminal/tool/result/ShellGrepOptions.kt` | `ShellGrepOptions` | Grep options: case and context | Typed grep request |
| `presentation/terminal/tool/result/ShellGrepResult.kt` | `ShellGrepResult` | Grep matches with truncation and skipped-file counts | Typed grep response |
| `presentation/terminal/tool/result/ShellLimits.kt` | `ShellLimits` | Size and count limits shared by the terminal shell and file tools, including the model-visible text cap and output-line selection cap | Every limit in one place |
| `presentation/terminal/tool/result/args/ShellArgs.kt` | `ShellArgs` (`parse`, `string`, `stringOrNull`, `bool`) | Reads decoded tool arguments; absent, null and non-primitive values are never mistaken for empty string | Safe argument access for every action |
| `presentation/terminal/tool/result/args/ShellEditArgs.kt` | `ShellEditArgs` (`single`, `batch`) | Decodes file_edit and file_multi_edit arguments | Consistent edit argument validation |
| `presentation/terminal/tool/result/edit/FileEditRangeTracker.kt` | `FileEditRangeTracker` | Tracks inserted ranges across edits and renders snippets | The model confirms an edit without rereading |
| `presentation/terminal/tool/result/edit/ShellFileEditSnippet.kt` | `ShellFileEditSnippet` | One numbered excerpt around an edited region | Typed snippet model |
| `presentation/terminal/tool/result/edit/ShellFileEdits.kt` | `ShellFileEdits` (`apply`, `matchRanges`, `replaceMatches`, `sha256`, `expectedSha256Error`) | Applies file_edit batches: matching, replacement and the SHA-256 guard | Correct edits with optimistic concurrency |
| `presentation/terminal/tool/result/edit/ShellLineEndings.kt` | `ShellLineEndings` | Keeps the dominant line ending of a file when an edit inserts text | Edits do not mix line endings |
| `presentation/terminal/tool/result/json/ShellGrepJson.kt` | `ShellGrepJson.envelope` | file_grep JSON that drops whole matches instead of being clipped | The stored result always parses |
| `presentation/terminal/tool/result/json/ShellToolFailure.kt` | `ShellToolFailure.readable` | Turns a raw backend failure into one readable sentence | The model sees what to change |
| `presentation/terminal/tool/result/json/ShellToolJson.kt` | `ShellToolJson` (`error`, `editSuccess`, `missingNewString`) | JSON envelopes for failed and successful tool calls | One envelope shape for the UI and state logic |
| `presentation/terminal/tool/result/output/ShellOutputReader.kt` | `ShellOutputReader` | Drains a command's output into a bounded, valid UTF-8 prefix | Command output stays bounded |
| `presentation/terminal/tool/result/output/ShellTextLines.kt` | `ShellTextLines` (`count`, `shellGrepLine`, `grep`) | Line counting, capping and regex search over file text | Correct line numbers for grep and snippets |
| `presentation/terminal/tool/result/output/ShellUtf8.kt` | `ShellUtf8` | Cuts text and raw bytes on UTF-8 character boundaries | Paging never splits a character |
| `presentation/terminal/tool/result/read/FileReadArgs.kt` | `FileReadArgs` | Parsed file_read paging arguments | Typed read request |
| `presentation/terminal/tool/result/read/FileReadLimits.kt` | `FileReadLimits` | Paging limits of line-mode file_read | Line-mode bounds in one place |
| `presentation/terminal/tool/result/read/FileReadLine.kt` | `FileReadLine` | One returned line with its number and end offset | Typed line model |
| `presentation/terminal/tool/result/read/FileReadLineCollector.kt` | `FileReadLineCollector.collect` | Collects numbered lines by paging through the backend reader | Line mode reads bounded slices |
| `presentation/terminal/tool/result/read/FileReadLines.kt` | `FileReadLines` | Collected lines with totals and continuation state | Typed line-mode result |
| `presentation/terminal/tool/result/read/ShellFileReadArgs.kt` | `ShellFileReadArgs.parse` | Parses file_read paging arguments | Blank, null and 0 all mean not set |
| `presentation/terminal/tool/result/read/ShellFileReadJson.kt` | `ShellFileReadJson` (`content`, `lines`, `encodeLines`, `error`) | Bounded file_read envelopes: byte mode, line mode and the not-found error | Paged reads of large files |
| `presentation/terminal/tool/result/text/JsonText.kt` | `JsonText` | Small JSON and string readers for the text renderers | Shared readers for the plain-text views |
| `presentation/terminal/tool/result/text/SearchPathShortener.kt` | `SearchPathShortener` | Shortens result paths under a search root | Relative paths with one echoed root |
| `presentation/terminal/tool/result/text/ShellEditResultText.kt` | `ShellEditResultText.render` | Renders a file_edit result with numbered snippets | The model confirms an edit without rereading |
| `presentation/terminal/tool/result/text/ShellGenericText.kt` | `ShellGenericText.render` | Renders an envelope as key: value header lines and a raw body | Compact model-facing output |
| `presentation/terminal/tool/result/text/ShellModelText.kt` | `ShellModelText` (`of`, `render`, `tailLines`, `headLines`, `selectorClamped`) | Chooses the plain-text form of a tool result, clamps oversized head/tail selectors, and avoids duplicating overlapping selections | The model reads text while the UI keeps JSON |
| `presentation/terminal/tool/result/text/ShellSearchText.kt` | `ShellSearchText` (`glob`, `grep`) | Renders file_glob and file_grep with paths relative to the search root | Shorter, readable search results |
| `presentation/terminal/ui/TerminalCard.kt` | `TerminalCard` | Rounded, bordered container shared by the terminal screen sections | Consistent section styling |
| `presentation/terminal/ui/TerminalDialogs.kt` | `TerminalRemovePackageDialog`, `TerminalResetDialog` | Confirmation dialogs for removing a package and resetting the environment | Destructive actions are confirmed |
| `presentation/terminal/ui/TerminalEnvironmentCard.kt` | `TerminalEnvironmentCard` | Installed environment or the distribution chooser, environment switcher (shows which distributions are installed), mirror chooser, percentage progress bar and Cancel action | The top card of the terminal screen; switching installed environments is visible beside installing new ones |
| `presentation/terminal/ui/TerminalFormat.kt` | `formatByteCount`, `formatTransferProgress` | Human-readable byte counts and transferred/total labels | Download sizes and progress read naturally |
| `presentation/terminal/ui/TerminalInstallPackageCard.kt` | `TerminalInstallPackageCard` | Package search field, installed-aware quick-install chips and IME Done install | Installing packages from the screen without duplicating installed chips |
| `presentation/terminal/ui/TerminalInstalledPackagesCard.kt` | `TerminalInstalledPackagesCard` | Installed package list with a filter field, expandable size/description details and a remove button per package | Managing installed packages with context |
| `presentation/terminal/ui/TerminalJobs.kt` | `TerminalJobSummary`, `TerminalJobList` | Parses the `shell_job_list` envelope into summaries and detects live states | Background jobs are shown and stopped from the terminal screen |
| `presentation/terminal/ui/TerminalJobsCard.kt` | `TerminalJobsCard` | Lists durable background shell jobs with state, exit code, output size and a Stop action for live jobs | Long-running assistant commands are visible and controllable by the user |
| `presentation/terminal/ui/TerminalOutputCard.kt` | `TerminalOutputCard` | The live output log of installs and package commands with percentage, copy (toast), clear, follow latch (stops following when scrolled up) and Jump to end; lays out only the newest 40k characters with a summary of hidden text | Readable long logs without viewport jumps or memory spikes |
| `presentation/terminal/ui/TerminalPhaseLabel.kt` | `phaseLabel` | Human label for an install phase | Readable progress text |
| `presentation/terminal/ui/TerminalProgress.kt` | `TerminalProgress` | Labelled progress bar with a whole-number percentage and byte detail | One progress presentation for every terminal operation |
| `presentation/terminal/ui/TerminalResetCard.kt` | `TerminalResetCard` | The reset-environment card | Resetting the Linux environment |
| `presentation/terminal/ui/TerminalScreen.kt` | `TerminalScreen` | Terminal management screen: wires the cards, environment switcher, jobs polling/stop, install package persistence and dialogs to the manager state; IME padding for package input | One screen to set up, switch and maintain the Linux environment |

### 14.4 `:app` — Domain and presentation-independent models

| File | Key declarations | Why used | Benefits |
|---|---|---|---|
| `domain/FunctionCall.kt` | `FunctionCall` | Provider/tool-agnostic tool invocation (id, name, raw JSON arguments) | Shared call contract between Koog, dispatcher, executors and live voice |
| `domain/HeroCopy.kt` | `HeroCopy` | Home hero copy model (eyebrow, title, subtitle) | Typed localized hero content |
| `domain/Inspiration.kt` | `Inspiration` | Home inspiration/suggestion card model (title, subtitle, icon, tint) | Reusable suggestion cards |
| `domain/LoginStateStorage.kt` | `LoginStateStorage` | Stores last server-confirmed sign-in state for offline fallback | Keeps signed-in users usable when the server is unreachable |
| `domain/NavDestination.kt` | `NavDestination`, `MicIndex` | Framework-free bottom-navigation order: Home, Chat, Speak action, Recent, Explore | Single source of truth for tabs; icons resolved in presentation |
| `domain/settings/AccountSettingsStorage.kt` | `Gender`, `LanguageManager`, `AssistantLanguage`, `sttLanguageTag`, `AccountSettingsStorage` | Local SQLite-backed account/profile preferences (username, gender, language) and language parsing helpers | Local account config persisted in SQLite |
| `domain/settings/AdditionalSettingsStorage.kt` | `BackgroundWakeWordSettingsStorage`, `InterfaceSettingsStorage`, `LongTermMemorySettingsStorage`, `NetworkSettingsStorage` | Background wake-word toggle, avatar visibility, long-term memory on/off and network preferences | Device-local UX and service preferences |
| `domain/settings/ApiKeyStorage.kt` | `AssistantProvider`, `resolveSelectedProvider`, `resolveGeminiModelId`, `ApiKeyStorage` | Provider metadata (defaults/base URLs/API type), selected provider/model resolution, provider and custom-TTS key storage | Central provider configuration and credential persistence |
| `domain/settings/AsrProviderSettingsStorage.kt` | `AsrProvider`, `AsrProviderSettings`, `AsrProviderSettingsStorage` | ASR provider settings with Keystore-encrypted local credentials | Secure, device-local ASR configuration |
| `domain/settings/AssistantProviderInfo.kt` | `AssistantProviderApiType`, `AssistantProviderBaseUrlPolicy`, `AssistantProviderInfo` | Typed provider metadata (display name, key placeholder, default model, wire API, base-URL policy) | Keeps provider UI and request code driven by one description |
| `domain/settings/AssistantSettingsStorage.kt` | `CharacterVoice`, `AssistantThinkingMode`, `AssistantCharacter`, `AssistantSettingsStorage` | Developer-defined character preset selection (no free-form name), voice, relationship and thinking-mode preferences; migrates legacy saved names | Personality and behavior settings persistence |
| `domain/settings/EmailContactStorage.kt` | `EmailContact`, `EmailContactStorage` | Saved email contacts with validation, search and per-user storage | Personal address book for the email compose tool |
| `domain/settings/LegacySettingsCleanup.kt` | `LegacySettingsCleanup`, `isSupportedApiPreferenceKey` | Removes obsolete preference keys at startup | Clean migration from removed settings |
| `domain/settings/RelationType.kt` | `RelationType` | Relationship style enum from platonic to intimacy, with prompt metadata | Controls assistant tone and boundaries |
| `domain/settings/SensitiveContentSettings.kt` | `SensitiveContentSettingsStorage` | Per-user reduce-sensitive-content toggle | Safety preference persisted locally |
| `domain/settings/SkillSettingsStorage.kt` | `SkillSettingsStorage` | Device-local Skill access switch (on by default) | The user decides whether the Markdown skill library is offered to the model |
| `domain/settings/SpeechSettingsStorage.kt` | `AssistantVoice`, `SpeechSettingsStorage` | Speech engine, character voice, Gemini TTS voice, custom TTS and live voice model preferences | Single speech configuration store |
| `domain/settings/UserSettingsStorage.kt` | `UserSettingsStorage` | Local SQLite-backed user preferences (theme, font size, history toggle, voice output) | Durable local settings shared across screens |
| `images/character/CharacterNaira.kt` | `CharacterNaira`, `NairaMood`, `VoiceState.toNairaMood`, `NairaFrames`, `NairaTiming` | Loads Naira avatar layer drawables and maps voice states to moods/timings | Animated personality-aware assistant avatar |
| `orb/Assistant.kt` | `OrbState`, `OrbPalette`, `OrbColors`, `AiOrb` composable | State-aware assistant orb rendering with aqua/indigo/rose palettes | Visual voice-state feedback on the home/chat UI |

### 14.5 `:app` — Tool system (`tool/`)

| File | Key declarations | Why used | Benefits |
|---|---|---|---|
| `tool/ManagedTool.kt` | `ManagedTool`, `managedTool` | One independent tool owned by a provider: its own `ToolDefinition`, policy flags (settings permission, plugin, parallelizable, IO, timeout), availability, approval hook and handler | Each capability is a separate tool with its own schema; adding one is one entry plus one registry line |
| `tool/ToolManagement.kt` | `ToolManagement` | Abstract provider listing `ManagedTool`s; derives `definitions`, `handles`, `tool` and `execute` | Groups related independent tools in one `*Management` class (for example `NotesManagement` exposes `read_note`, `create_note`, ...) |
| `tool/ManagementToolProvider.kt` | `ManagementToolProvider` | Bridges the independent tool definitions to the domain `ToolProvider` contract and forwards every call to `ToolManager` | Every model transport keeps approval gating, validation, IO dispatch and error handling |
| `tool/ToolManager.kt` | `ToolManager` | Runs one independent tool call: lookup, availability, schema validation, approval gating, IO dispatch and failure/timeout normalization; `definitionsFor`/`unavailableToolGuidance` are the single source for what is offered | One policy/execution boundary for model tool calls without a tool-name switch |
| `tool/ToolRegistry.kt` | `ToolRegistry` | Registers the `ToolManagement` providers only; flattens their `tools` into `definitions`, `settingsPermissionRequiredNames`, `customPluginTools`, `isParallelizable`, `customPluginForTool`, `definitionsForInstalledCustomPlugins`, `tool`, `providerFor`, `find` and `search` | Registration lists classes, never tool names or actions |
| `tool/ToolEnvironment.kt` | `ToolEnvironment` | Lazily builds application-scoped dependencies (stores, auth, API keys, cricket client) for tool execution | Tools share one dependency set without wiring inside each tool |
| `tool/ToolArgumentValidator.kt` | `ToolArgumentValidator.validate` | JSON Schema subset validation for tool arguments before handler execution | Rejects malformed arguments early with model-readable errors |
| `tool/ToolJson.kt` | `ToolJson` (`jsonStringArg`, `stringValue`, `intValue`, `longValue`, `boolValue`, `stringListValue`, `intListValue`, `withAction`) | Reads typed arguments and shapes inner executor arguments | Shared argument parsing for tools and executors |
| `tool/ToolResults.kt` | `ToolResults` (`fromJson`, `management`, `error`, `failure`, `timeout`) | One result-shaping contract for JSON envelopes, errors and timeouts | Every tool returns the same model/UI result form |
| `tool/builtin/AlarmManagement.kt` | `AlarmManagement` | Independent alarm/timer tools: `create_alarm`, `read_alarm`, `list_alarms`, `update_alarm`, `delete_alarm`, `set_timer`, `show_alarms` | One self-contained management tool class |
| `tool/builtin/CalendarManagement.kt` | `CalendarManagement` | Independent calendar tools: `create_calendar_event`, `list_calendar_events`, `get_calendar_event`, `update_calendar_event`, `delete_calendar_event` | One self-contained management tool class |
| `tool/builtin/CommunicateManagement.kt` | `CommunicateManagement` | Independent communication tools: `compose_email`, `compose_text_message`, `share_text`, `find_email_contact` | One self-contained management tool class |
| `tool/builtin/DeviceManagement.kt` | `DeviceManagement` | Independent device tools: `get_current_time`, `get_device_info`, `control_flashlight`, `control_bluetooth`, `control_wifi`, `check_app_installed` | One self-contained management tool class |
| `presentation/memories/MemoryManagement.kt` | `MemoryManagement` | Independent category memory tools: `memory_remember` (category extraction with insert/update/remove/merge), `memory_list`, `memory_read`, `memory_write`, `memory_edit`, `memory_delete` over `MemoryManager` | One self-contained management tool class |
| `tool/builtin/MultimediaManagement.kt` | `MultimediaManagement` | Independent stream/media tools: `search_stream`, `get_stream_info`, `play_stream_audio`, `play_stream_video`, `control_stream_playback`, `media_playback_control`, `media_volume_control`, `get_media_status` | One self-contained management tool class |
| `tool/builtin/NairaInformation.kt` | `NairaInformation` | Independent `get_naira_info` tool | One self-contained management tool class |
| `tool/builtin/NotesManagement.kt` | `NotesManagement` | Independent notes tools: `read_note`, `create_note`, `update_note`, `delete_note`, `list_notes`, `search_notes` | One self-contained management tool class |
| `tool/builtin/PhoneControl.kt` | `PhoneControl` | Independent phone tools: `read_screen`, `capture_screen`, `tap_screen`, `long_press_screen`, `set_text`, `scroll_screen`, `swipe_screen`, `navigate_back`, `navigate_home`, `open_recents`, `open_notifications`, `open_quick_settings`, `list_installed_apps`, `open_app`, `control_phone_alert`, `show_notification`, `show_toast` | One self-contained management tool class |
| `presentation/skills/SkillManagement.kt` | `SkillManagement` | Provider of the five saved-skill tools (`skill_list`, `skill_read`, `skill_create`, `skill_edit`, `skill_delete`) over the Markdown library | One class owns the skill tools end to end |
| `tool/builtin/RandomManagement.kt` | `RandomManagement` | Independent random tools: `random_number`, `random_boolean`, `random_picture` | One self-contained management tool class |
| `tool/builtin/ReminderManagement.kt` | `ReminderManagement` | Independent reminder tools: `create_reminder`, `read_reminder`, `update_reminder`, `delete_reminder`, `list_reminders`, `search_reminders`, `snooze_reminder`, `mark_reminder_done` | One self-contained management tool class |
| `tool/builtin/TodoManagement.kt` | `TodoManagement` | Independent to-do tools: `read_todo`, `create_todo`, `update_todo`, `delete_todo`, `list_todos`, `search_todos`, `mark_todo_done`, `mark_todo_undone` | One self-contained management tool class |
| `tool/installed/LiveCricketReport.kt` | `LiveCricketReport` | Independent cricket plugin tools: `get_live_cricket_scores`, `get_cricket_matches`, `get_cricket_scorecard` | One self-contained management tool class |
| `tool/installed/LiveWeatherReport.kt` | `LiveWeatherReport` | Independent `live_weather_report` weather plugin tool | One self-contained management tool class |
| `tool/installed/WikipediaManagement.kt` | `WikipediaManagement` | Independent Wikipedia tools: `search_wikipedia`, `read_wikipedia_article` | One self-contained management tool class |
| `tool/database/AndroidAlarmStore.kt` | `AndroidAlarmStore : AlarmStore` | Adapts alarm callback to SQLite alarm repository/Android Clock handoff | Keeps built-in alarm tool free of Android persistence details |
| `tool/database/AndroidCalendarStore.kt` | `AndroidCalendarStore : CalendarStore` | Adapts calendar callback to `CalendarToolExecutor` | Android Calendar persistence for the calendar tool |
| `tool/database/RepositoryReminderStore.kt` | `RepositoryReminderStore : ReminderStore` | Adapts reminder callback to reminder repository/executor | Local SQLite reminder persistence for the reminder tool |
| `tool/database/SqliteNotesStore.kt` | `SqliteNotesStore : NotesStore` | Adapts notes callback to `NoteRepository` | Local notes persistence for the notes tool |
| `tool/database/SqliteTodoStore.kt` | `SqliteTodoStore : TodoStore` | Adapts to-do callback to `TodoRepository` | Local to-do persistence for the todo tool |
| `tool/domain/Tool.kt` | `Tool`, `tool()`, `ToolAction`, `ActionToolBuilder`, `actionTool()`, `ToolSchema`, `ToolSpec`, `ToolCall` | Core tool interfaces, flat multi-action DSL and ordered JSON Schema builders | Provider-agnostic tool declarations without `oneOf` incompatibilities |
| `tool/domain/ToolSpecCompat.kt` | `toolSpec`, `JsonValue`/kotlinx-JSON conversion helpers | Builds canonical `ToolSpec` from kotlinx JSON schemas and bridges JSON models | Lets definitions share one schema style |
| `tool/domain/UniversalToolDescription.kt` | `universalToolDescription` | Formats purpose, trigger, notFor and prerequisite blocks into tool descriptions | Consistent, unambiguous guidance for the model |
| `tool/domain/callback/AlarmStore.kt` | `AlarmStore` | Callback contract for alarm tool actions | Decouples tool spec from alarm implementation |
| `tool/domain/callback/CalendarStore.kt` | `CalendarStore` | Callback contract for calendar CRUD | Decouples tool spec from Android Calendar |
| `tool/domain/callback/NotesStore.kt` | `NotesStore` | Callback contract for notes CRUD | Decouples tool spec from notes DB |
| `tool/domain/callback/ReminderStore.kt` | `ReminderStore` | Callback contract for reminder actions | Decouples tool spec from reminder backend |
| `tool/domain/callback/TodoStore.kt` | `TodoStore` | Callback contract for to-do CRUD | Decouples tool spec from to-do DB |
| `tool/util/ToolSearchEngine.kt` | `ToolSearchEngine` | BM25 search over tool names, descriptions and argument names | Lets prompts select relevant tools without sending every schema |

### 14.6 `:app` — Presentation layer (`presentation/`)

| File | Key declarations | Why used | Benefits |
|---|---|---|---|
| `presentation/auth/components/AuthComponents.kt` | Shared auth composables and `FeedbackVisuals` | Reusable text fields, buttons, validation and snackbar feedback for auth screens | Consistent auth UI and behavior with less duplication |
| `presentation/auth/pages/LoginScreen.kt` | `LoginScreen` | Email/password sign-in UI with loading and feedback states | Entry point into authenticated app |
| `presentation/auth/pages/RegisterScreen.kt` | `RegisterScreen` | Account creation UI including email-confirmation flow | Complete sign-up path |
| `presentation/auth/pages/ResetPasswordScreen.kt` | `ResetPasswordScreen`, `ResetStep` | Password reset request and update flow | Account recovery without leaving the app |
| `presentation/extensions/ExtensionsScreen.kt` | `ExtensionsScreen`, `SkillCard`, `SkillAccessCard`, `SkillEditorDialog` | Manages the Markdown skill library: access toggle, search, create, import `.md`, edit, delete | Lets users own their Markdown skill files |
| `presentation/main/AssistantMood.kt` | `AssistantResponse`, `assistantMoods`, mood lookup/decoding helpers | Parses mood from model output and maps it to captions/avatar state | Structured emotional presentation of replies |
| `presentation/main/AssistantViewModel.kt` | `UiMessage`, `UiToolCall`, `AssistantViewModel`, model/error/tool mapping helpers | Owns chat UI state, agent runs, streaming, tool approvals, provider loading, chat persistence/cloud mirroring, session history/delete operations, voice/Live bridging; its Live dispatcher runs with approvals disabled so gated terminal actions are refused in voice | Central state holder connecting UI, Koog runtime, tools and storage |
| `presentation/main/MainScreen.kt` | `MainScreen`, `Tab` | Main scaffold: drawer, header, bottom navigation, Home/Chat/Recent/Explore pages, notifications/music/customize overlays; wraps content in `SpaceContainer` as the root animated space backdrop | Single main experience orchestrating navigation and shared state |
| `presentation/main/VoiceSession.kt` | `VoiceSession` | Holds current `VoiceState` and mic click handler for UI | Decouples voice UI from voice pipeline implementation |
| `presentation/main/WakeWordForegroundService.kt` | `WakeWordForegroundService` | Foreground service keeping wake-word detection alive with notification | Persistent hands-free listening with clear foreground status |
| `presentation/main/component/AppDrawer.kt` | `AppBrand`, `DrawerAction`, `AppDrawer` | Modal navigation drawer with Customize, Plugins, Skills, Memories, Usage limit, Settings and Log out | Consistent navigation to secondary destinations |
| `presentation/main/component/AssistantHero.kt` | `HeroCard`, `AssistantAvatar`, `StatusLabel`, `StatusChip` | Home hero card, assistant avatar and voice-state status labels | Engaging status display driven by voice state |
| `presentation/main/component/AssistantNavigation.kt` | `AssistantNavigation` | Bottom navigation with destination icons and animated mic action | Persistent primary navigation with clear mic affordance |
| `presentation/main/component/Header.kt` | `Header`, `AvatarButton` | Top header with menu/avatar/notifications actions | Consistent top-level controls across main pages |
| `presentation/main/component/HomeCards.kt` | `InfoCard` and gradient/clickable card surfaces | Shared home card container styling and click behavior | Visual consistency and accessible touch targets |
| `presentation/main/component/ImageViewerDialog.kt` | `ImageViewerDialog` | Fullscreen viewer for screenshots, generated images, tool images and remote URLs | Users can inspect any chat image in-app |
| `presentation/main/component/MediaScrubber.kt` | `MediaScrubber` | Seek/progress slider with generous gesture area | Accurate media scrubbing with usable touch target |
| `presentation/main/component/SpaceContainer.kt` | `SpaceContainer`, `SpaceBackground` | Root container that paints the animated space backdrop: sky gradient, drifting teal/violet nebulas, sparse twinkling stars and a rare comet crossing the full diagonal on a 30s cycle | Reusable root background component with `SpaceColors`, minimal overdraw and an `animate` switch for previews |
| `presentation/main/component/MusicPlayerDialog.kt` | `MusicPlayerDialog` | Fullscreen now-playing surface opened from the Home Music card | Rich playback controls while background playback continues |
| `presentation/main/component/NavIcons.kt` | `icon` mapping helpers | Maps framework-free `NavDestination` values to Compose icons | Keeps domain enum platform-independent |
| `presentation/main/component/SpaceScene.kt` | `SpaceStar`, `SpacePoint`, `CometSample`, `generateSpaceStars`, `starAlpha`, `cometSample`, `cometFade`, `cometHead` | Pure deterministic star-field generation, twinkle alpha and comet-cycle sampling math | Unit-testable scene logic decoupled from Canvas drawing |
| `presentation/main/component/VideoPlayerDialog.kt` | `VideoPlayerDialog` | In-app video playback popup requested by the media tool | Keeps video playback inside the app flow |
| `presentation/main/pages/ChatPage.kt` | `ChatPage`, markdown parser/render helpers | Chat transcript UI: streaming bubbles, markdown/code blocks, tool-call cards, image attachments and composer | Core conversational interface with transparent tool activity |
| `presentation/main/pages/CustomizePage.kt` | `CustomizePage`, avatar cards | Customization screen for assistant avatar/appearance | User personalization of the assistant |
| `presentation/main/pages/ExplorePage.kt` | `ExplorePage` | Empty Explore tab placeholder reserved for a future discovery experience | Keeps the bottom-navigation slot ready without showing unfinished UI |
| `presentation/main/pages/HomePage.kt` | `HomePage`, `WeatherSummary` | Home dashboard: hero, greeting/date, weather summary and inspiration cards | At-a-glance assistant state and quick suggestions |
| `presentation/main/pages/NotificationsPage.kt` | `NotificationsPage` | Full-screen upcoming reminders/notifications opened from the header bell, links to Schedule | Direct access to scheduled alerts |
| `presentation/main/pages/RecentPage.kt` | `RecentPage` | Persisted chat-session list with open, delete-confirmation and empty states | Lets users resume or prune past conversations |
| `presentation/memories/MemoriesScreen.kt` | `MemoriesScreen` | Full-screen viewer for saved memory `.md` files with access switch, search, edit and delete; no category creation UI | Users can inspect and remove the memory files the assistant saved |
| `presentation/plugins/DescriptionScreen.kt` | `DescriptionScreen` | Detailed description page for a plugin | Explains plugin capabilities before setup |
| `presentation/plugins/PluginsScreen.kt` | `PluginsScreen`, `MarketPlugin`, `ConfigurablePlugins` | Plugin marketplace/configuration UI; stores plugin API keys locally | Enables optional Weather/Cricket plugins safely |
| `presentation/schedule/ScheduleScreen.kt` | `ScheduleScreen`, `ReminderCard` | Reminder schedule list with status pills and localized trigger formatting | Manage upcoming and completed reminders |
| `presentation/settings/component/AssistantCards.kt` | `AssistantCardsPage`, option cards | Assistant character preset chooser and voice/language/relationship options (no name editor) | Reusable assistant configuration UI |
| `presentation/settings/component/ProviderKeyCards.kt` | `ProviderKeyCards` (`ProviderCardsPage`, `KeyStatus`) | Provider API key cards with READY/ERROR/MISSING status and save action | Clear provider credential management |
| `presentation/settings/component/ProviderKeyValidator.kt` | `ProviderKeyCheck`, `ProviderKeyValidator` | Validates provider keys against provider endpoints | Prevents saving unusable keys and gives actionable errors |
| `presentation/settings/component/SettingsComponents.kt` | `TopBar`, `RootList`, `NodeCard`, `CategoryRow`, `ItemRow`, `TrailingSwitch`, `ThemeDropdownTrailing`, etc. | Shared settings list/row/switch/top-bar building blocks | Consistent settings rendering from node trees |
| `presentation/settings/component/SettingsDialogs.kt` | `ApiKeyDialog`, `EditFieldDialog`, `EmailContactDialog` | Shared dialogs for API keys, text edits and email contacts | Reusable modal editing with validation |
| `presentation/settings/component/SettingsStyle.kt` | Color tokens, `RelationType.accent()`, `RelationType.icon()` | Settings palette and relationship icon/accent mapping | Consistent settings visuals |
| `presentation/settings/model/SettingsModels.kt` | `RowStyle`, `EditField`, `SettingsNode`, `rootCategoryOrder` | Node-tree schema, editable field definitions and category order | Typed, data-driven settings screen construction |
| `presentation/settings/page/CategoryNameUi.kt` | `CategoryNameUi` | Base contract for top-level settings category pages | Uniform category page API and composition |
| `presentation/settings/page/SettingsPageContext.kt` | `SettingsPageContext` | State, callbacks, dialogs and backup actions passed to category builders | Decouples page definitions from screen internals |
| `presentation/settings/page/category/AboutSettingsPage.kt` | `AboutSettingsPage` | About/version/legal category | App metadata in settings |
| `presentation/settings/page/category/AiProvidersSettingsPage.kt` | `AiProvidersSettingsPage` | Provider cards and per-provider model ID editing | Central AI provider configuration |
| `presentation/settings/page/category/BackupSettingsPage.kt` | `BackupSettingsPage` | Settings category with explicit "Back up settings" and "Restore settings" actions for settings + memories | Opt-in cloud backup/restore without automatic settings sync |
| `presentation/settings/page/category/AssistantSettingsPage.kt` | `AssistantSettingsPage` | Character, voice, language and live model settings | Assistant behavior/persona configuration |
| `presentation/settings/page/category/EmailSettingsPage.kt` | `EmailSettingsPage` | Saved email contacts management | Contact book used by compose tools |
| `presentation/settings/page/category/PermissionsSettingsPage.kt` | `PermissionsSettingsPage` | Runtime permission overview, request actions and device-local toggles (wake word, sensitive command, remember conversations) | Transparent permission management |
| `presentation/settings/page/category/ProfileSettingsPage.kt` | `ProfileSettingsPage` | Username, email, phone and gender profile fields | Settings profile data editing |
| `presentation/settings/page/category/WhatsAppSettingsPage.kt` | `WhatsAppSettingsPage` | Phone number association for messaging | Messaging setup entry in settings |
| `presentation/settings/permission/SettingsPermissions.kt` | `PermissionStatus` (`hasSharedStorageAccess`), `PermissionActions`, `MediaAccessLevel`, `PermissionRequestOutcome` | Permission snapshot/request helpers and accessibility enablement checks | Reliable permission state and request outcomes |
| `presentation/settings/screen/SettingsScreen.kt` | `SettingsScreen`, save helpers, backup/restore confirmation | Full settings flow: tree navigation, dialogs, key validation, permission launchers, explicit backup/restore | One settings surface with verified state |
| `presentation/settings/screen/SettingsState.kt` | `SettingsState` | Mutable settings state with save/refresh functions for profile, providers, models, speech, permissions, theme and backup status | Central settings presentation state |
| `presentation/settings/screen/SettingsTree.kt` | `buildTree`, `resolveCategory`, `settingsCategoryPages` | Registers category pages and builds/resolves the settings tree | Declarative settings navigation and deep paths |
| `presentation/splash/SplashScreen.kt` | `SplashScreen`, `OfflineCard` | Startup routing while checking auth/session, including offline fallback UI | Smooth launch and resilient offline entry |

### 14.7 `:app` — UI system and shared utilities

| File | Key declarations | Why used | Benefits |
|---|---|---|---|
| `ui/color/AppColors.kt` | `AppColors` | Declares the "Midnight Indigo" color system: tonal palettes and Material3 light/dark roles | Single source of truth for every UI color |
| `ui/theme/AppTheme.kt` | `ExtendedColors`, `AppTheme` | Wraps Material3 theming with app fonts/colors and adds success/warning/info extended roles | Consistent theming including semantic colors Material3 does not ship |
| `ui/theme/ThemeConfig.kt` | `ThemeConfig` | User-facing theme settings passed to `AppTheme` | Central place to add theme options |
| `ui/theme/ThemeMode.kt` | `ThemeMode` | Enum deciding between light, dark and system schemes | Predictable theme mode keys |
| `ui/typography/AppFont.kt` | `AppFont` | Defines the app font families and weights | Consistent font loading |
| `ui/typography/AppTextStyles.kt` | `AppTextStyles` | Central text styles (size, weight, line height, tracking) | Consistent type scale |
| `ui/typography/AppTypography.kt` | `rememberAppTypography` and Material3 typography mapping | Applies the app font to Material3 typography | Uniform typography from one place |
| `util/Base64.kt` | `Base64` | Minimal RFC 4648 Base64 encoder for image bytes | Avoids pulling an extra codec dependency |
| `util/Bm25Index.kt` | `Bm25Index` | BM25 keyword index shared by tool and skill search | Consistent keyword ranking across searchable catalogs |
| `util/JsonParser.kt` | `JsonParseException`, `JsonParser`, `JsonReader` | Dependency-free JSON parser producing `JsonValue` | Keeps the tool/shared model free of serializer coupling |
| `util/JsonValue.kt` | `JsonValue`, `JsonNull`, `JsonBool`, `JsonNumber`, `JsonString`, `JsonArray`, `JsonObject`, `JsonPrimitiveView` | Tiny dependency-free JSON tree model used by providers, tools and registry | Easy JSON handling and unit-testability |

### 14.8 `:speech` — Speech engine and shared runtime utilities

All paths are relative to `speech/src/main/java/` (packages `me.rerere.*`).

| File | Key declarations | Why used | Benefits |
|---|---|---|---|
| `me/rerere/asr/ASRController.kt` | `ASRController` | Contract for ASR engines: state flow, start/stop/pauseCapture/dispose and transcript callback | Uniform lifecycle for every ASR provider |
| `me/rerere/asr/ASRProviderSetting.kt` | `ASRProviderSetting` (`OpenAIRealtime`, `DashScope`, `Volcengine`, `DeepSeek`, `MiMo`, `Step`, `System` etc.) | Serializable per-provider ASR configuration models and server-VAD capability flag | Typed, persistable provider settings |
| `me/rerere/asr/ASRState.kt` | `ASRStatus`, `ASRState` | Reactive ASR state (status, availability, transcript, error, amplitudes, voice turn) | UI and voice loop observe one state model |
| `me/rerere/asr/ASRVoiceTurn.kt` | `ASRVoiceTurn` | Tracks one server-VAD utterance and final transcript sequencing | Correct handling of stopped events without transcripts |
| `me/rerere/asr/AudioAmplitude.kt` | `calculateRmsAmplitude` and amplitude helpers | Computes RMS audio amplitude from PCM16 buffers | Visualizer/level feedback during recording |
| `me/rerere/asr/Wav.kt` | WAV wrapping helpers | Wraps raw PCM16 little-endian audio in a minimal RIFF/WAVE header | Enables HTTP ASR endpoints that require WAV uploads |
| `me/rerere/asr/providers/DashScopeASRController.kt` | `DashScopeASRController` | Streaming ASR over DashScope realtime WebSocket | Adds DashScope provider support |
| `me/rerere/asr/providers/DeepSeekASRController.kt` | `DeepSeekASRController` | Non-streaming DeepSeek HTTP multipart recognition of complete audio | Adds DeepSeek ASR support |
| `me/rerere/asr/providers/MiMoASRController.kt` | `MiMoASRController` | Segments PCM while recording and submits MiMo chat/completions one-shot HTTP recognition | Adds Xiaomi MiMo ASR support |
| `me/rerere/asr/providers/OpenAIRealtimeASRController.kt` | `OpenAIRealtimeASRController` | OpenAI Realtime transcription WebSocket controller | Streaming OpenAI ASR with VAD |
| `me/rerere/asr/providers/StepASRController.kt` | `StepASRController` | StepFun segmented SSE recognition controller | Adds Step ASR support |
| `me/rerere/asr/providers/VolcengineASRController.kt` | `VolcengineASRController` | Volcengine streaming ASR WebSocket controller | Adds Volcengine ASR support |
| `me/rerere/asr/providers/VolcengineASRProtocol.kt` | `VolcengineASRProtocol` | V3 binary framing and full-result decoding | Shared protocol logic for dictation and voice mode |
| `me/rerere/common/android/ContextUtil.kt` | `Context.appTempFolder`, `Context.getCacheDirectory` | Creates and returns cache/temp directories | Consistent, ready-to-use cache paths |
| `me/rerere/common/android/Logging.kt` | `LogEntry`, `Logging` | In-memory recent log/request-log store with toggled request logging | Debug visibility across speech providers |
| `me/rerere/common/cache/CacheEntry.kt` | `CacheEntry<V>` | Cache value with optional expiry timestamp | Enables TTL-aware cache entries |
| `me/rerere/common/cache/CacheStore.kt` | `CacheStore<K, V>` | Generic cache load/save/remove/clear/keys interface | Decouples cache consumers from storage backend |
| `me/rerere/common/cache/FileIO.kt` | `ensureParentDir`, `atomicWrite` | Creates parent directories and writes files atomically via temp file | Crash-safe cache persistence |
| `me/rerere/common/cache/KeyCodec.kt` | `KeyCodec`, `Base64JsonKeyCodec` | Converts typed cache keys to safe filenames and back | Arbitrary keys in file-based caches |
| `me/rerere/common/cache/LruCache.kt` | `LruCache<K, V>` | In-memory least-recently-used cache | Bounded memory usage for hot data |
| `me/rerere/common/cache/PerKeyFileCacheStore.kt` | `PerKeyFileCacheStore<K, V>` | File cache storing one file per key using a `KeyCodec` | Persistent per-entry caching with easy invalidation |
| `me/rerere/common/cache/SingleFileCacheStore.kt` | `SingleFileCacheStore<K, V>` | File cache storing all entries in a single file | Compact persistent cache with fewer files |
| `me/rerere/common/http/AcceptLang.kt` | `AcceptLanguageBuilder` | Builds RFC 7231 Accept-Language headers from preferred locales | Correct language negotiation with providers |
| `me/rerere/common/http/Json.kt` | `jsonObjectOrNull`, `stringOrNull`, `getByKey` and JSON helpers | Convenient safe JSON field access and expression evaluation | Less boilerplate across provider code |
| `me/rerere/common/http/JsonExpression.kt` | `ParseResult`, `Expr` and lexer/parser/evaluator | Evaluates path expressions (fields, indexes, etc.) against JSON | Flexible extraction from provider responses/config |
| `me/rerere/common/http/Request.kt` | `Call.await()` | Suspend extension awaiting an OkHttp `Call` response | Coroutine-friendly HTTP calls |
| `me/rerere/common/http/SSE.kt` | `SseEvent`, `OkHttpClient.sseFlow` | Wraps OkHttp SSE EventSource events into a cold Flow | Reactive streaming events for speech providers |
| `me/rerere/common/http/sse/RealEventSource.kt` | `RealEventSource`, `newEventSource` | Starts an SSE request and forwards server events to listeners | Reliable SSE client without extra dependencies |
| `me/rerere/common/http/sse/ServerSentEventReader.kt` | `ServerSentEventReader` | Parses SSE protocol fields, events and retry intervals | Spec-compliant SSE stream parsing |
| `me/rerere/common/js/QuickJSFetch.kt` | QuickJS `fetch` binding and `HttpResponseDto` | Runs JavaScript with an OkHttp-backed fetch implementation | Executes provider JS payloads with controlled networking |
| `me/rerere/tts/controller/AudioPlayer.kt` | `AudioPlayer` | ExoPlayer-based playback of synthesized audio with observable playback state | Streaming playback with progress/position reporting |
| `me/rerere/tts/controller/TextChunker.kt` | `TextChunker`, `TtsChunk` | Splits long text into speakable chunks with punctuation-aware grouping | Enables low-latency chunked synthesis |
| `me/rerere/tts/controller/TtsController.kt` | `TtsController` | Coordinates chunking, prefetch synthesis, queued playback and status reporting | Smooth queued TTS pipeline |
| `me/rerere/tts/controller/TtsSynthesizer.kt` | `TtsSynthesizer` | Bridges provider audio flow into a single audio buffer | Simplifies synthesis result handling |
| `me/rerere/tts/model/PlaybackState.kt` | `PlaybackStatus`, `PlaybackState` | Unified playback state exposed to the app layer | UI can display/seek/stop speech reliably |
| `me/rerere/tts/model/TTSRequest.kt` | `TTSRequest`, `AudioFormat` | Provider-neutral TTS request and supported audio formats | Shared request shape for all providers |
| `me/rerere/tts/model/TTSResponse.kt` | `TTSResponse`, `AudioChunk` | TTS response and streamed audio chunk models | Streaming audio abstraction |
| `me/rerere/tts/provider/TTSManager.kt` | `TTSManager` | Selects the provider for a setting, delegates synthesis and exposes prompt guidance | One dispatch point for 13 TTS providers |
| `me/rerere/tts/provider/TTSProvider.kt` | `TTSProvider<T>` | Provider contract for speech synthesis and optional prompt guidance | Pluggable TTS provider architecture |
| `me/rerere/tts/provider/TTSProviderException.kt` | `TTSProviderException` | HTTP error with status code from a TTS provider | Callers can decide whether retrying is worthwhile |
| `me/rerere/tts/provider/TTSProviderSetting.kt` | `TTSProviderSetting` sealed class | Serializable per-provider TTS configuration models | Typed provider selection and persistence |
| `me/rerere/tts/provider/providers/DeepSeekTTSProvider.kt` | `DeepSeekTTSProvider` | DeepSeek REST whole-segment synthesis (`/v1/tools/tts`) | DeepSeek TTS support with error propagation |
| `me/rerere/tts/provider/providers/ElevenLabsTTSProvider.kt` | `ElevenLabsTTSProvider` | ElevenLabs speech synthesis adapter | ElevenLabs voice support |
| `me/rerere/tts/provider/providers/FishAudioTTSProvider.kt` | `FishAudioTTSProvider` | Fish Audio speech synthesis adapter | Fish Audio voice support |
| `me/rerere/tts/provider/providers/GeminiTTSProvider.kt` | `GeminiTTSProvider` | Gemini TTS synthesis adapter | High-quality cloud Gemini voices |
| `me/rerere/tts/provider/providers/GroqTTSProvider.kt` | `GroqTTSProvider` | Groq TTS adapter | Fast cloud speech synthesis |
| `me/rerere/tts/provider/providers/MiMoTTSProvider.kt` | `MiMoTTSProvider`, `MiMoTTSseProcessor` | MiMo streaming SSE TTS adapter with chunk processor | Streaming Xiaomi MiMo speech |
| `me/rerere/tts/provider/providers/MiniMaxTTSProvider.kt` | `MiniMaxTTSProvider` | MiniMax TTS adapter with response DTOs | MiniMax voice support |
| `me/rerere/tts/provider/providers/OpenAITTSProvider.kt` | `OpenAITTSProvider` | OpenAI `/v1/audio/speech` TTS adapter | OpenAI voice support |
| `me/rerere/tts/provider/providers/QwenTTSProvider.kt` | `QwenTTSProvider` | Qwen TTS adapter | Qwen voice support |
| `me/rerere/tts/provider/providers/StepTTSProvider.kt` | `StepTTSProvider` | StepFun non-streaming `/v1/audio/speech` TTS adapter returning complete audio | Step voice support |
| `me/rerere/tts/provider/providers/VolcengineTTSProvider.kt` | `VolcengineTTSProvider`, `VolcengineTTSStreamProcessor` | Volcengine streaming TTS adapter with stream processor | Volcengine voice support |
| `me/rerere/tts/provider/providers/XAITTSProvider.kt` | `XAITTSProvider` | xAI TTS adapter | xAI voice support |

### 14.9 `:onnx` — On-device inference

All paths are relative to `onnx/src/main/java/` unless noted. The Kotlin package mirrors the upstream sherpa-onnx bindings and wraps the native `.so` libraries.

| File | Key declarations | Why used | Benefits |
|---|---|---|---|
| `onnx/build.gradle.kts` | Android library config, ABI splits, test defaults | Configures the ONNX module (namespace `com.k2fsa.sherpa.onnx`) | Packages native inference libraries per ABI |
| `onnx/src/main/AndroidManifest.xml` | Manifest header | Minifests module metadata | Keeps library buildable independently |
| `onnx/src/main/keepRules/rules.keep` | Keep rules | Preserves JNI/native wrapper classes in release builds | Prevents R8 stripping native bridge classes |
| `onnx/src/main/assets/wake-word/` | `keywords.txt`, `tokens.txt`, `encoder-...onnx`, `decoder-...onnx`, `joiner-...onnx`, `README.txt` | Bundled offline wake-word KeywordSpotter model and token vocabulary | On-device "Hey Assistant" wake-word detection with no network/key requirement |
| `onnx/src/main/assets/third_party_licenses/sherpa-onnx-Apache-2.0.txt` | License text | Required attribution for sherpa-onnx | License compliance |
| `onnx/src/main/jniLibs/{armeabi-v7a,arm64-v8a,x86,x86_64}/*.so` | `libonnxruntime.so`, `libsherpa-onnx-*.so` | Prebuilt native inference runtime for each ABI | Fast on-device inference across supported architectures |
| `com/k2fsa/sherpa/onnx/AlignmentInterval.kt` | `AlignmentInterval` | One time interval of an alignment tier | Structured word/phone timing |
| `com/k2fsa/sherpa/onnx/AlignmentTier.kt` | `AlignmentTier` | Named sequence of alignment intervals | Tiered forced-alignment output |
| `com/k2fsa/sherpa/onnx/AudioTagging.kt` | `AudioTaggingModelConfig`, `AudioTaggingConfig`, `AudioEvent`, `AudioTagging` | Offline audio-tagging model wrapper | On-device sound event classification |
| `com/k2fsa/sherpa/onnx/DenoisedAudio.kt` | `DenoisedAudio` | Holds denoised samples and sample rate | Speech-enhancement result model |
| `com/k2fsa/sherpa/onnx/FeatureConfig.kt` | `FeatureConfig` | Shared fbank feature-extraction config | Consistent ASR feature settings |
| `com/k2fsa/sherpa/onnx/ForcedAligner.kt` | `ForcedAligner` | Computes phone/word start and end times from wave + transcript | Accurate alignment results |
| `com/k2fsa/sherpa/onnx/ForcedAlignerConfig.kt` | `ForcedAlignerConfig` | Acoustic model, dictionary and default alignment options | Typed aligner setup |
| `com/k2fsa/sherpa/onnx/ForcedAlignmentOptions.kt` | `ForcedAlignmentOptions` | Per-utterance beam/alignment tuning | Flexible alignment quality/speed control |
| `com/k2fsa/sherpa/onnx/ForcedAlignmentResult.kt` | `ForcedAlignmentResult` | Phone/word boundaries and TextGrid-compatible content | Downstream subtitle/timing use |
| `com/k2fsa/sherpa/onnx/HomophoneReplacerConfig.kt` | `HomophoneReplacerConfig` | Dictionary/rules for homophone replacement | Recognition text normalization |
| `com/k2fsa/sherpa/onnx/KeywordSpotter.kt` | `KeywordSpotterConfig`, `KeywordSpotterResult`, `KeywordSpotter` | On-device keyword/wake-word spotter with asset/file loading | Powers wake-word detection without cloud calls |
| `com/k2fsa/sherpa/onnx/OfflineDiacritization.kt` | `OfflineDiacritizationModelConfig`, `OfflineDiacritizationConfig`, `OfflineDiacritization` | Adds diacritics to offline recognized text | Improved text fidelity for supported languages |
| `com/k2fsa/sherpa/onnx/OfflinePunctuation.kt` | `OfflinePunctuationModelConfig`, `OfflinePunctuationConfig`, `OfflinePunctuation` | Restores punctuation in batch transcripts | Cleaner offline ASR output |
| `com/k2fsa/sherpa/onnx/OfflineRecognizer.kt` | `OfflineRecognizerResult`, model configs (transducer/paraformer/ctc/whisper/etc.), `OfflineRecognizer` | Offline (non-streaming) ASR with multiple model families | Accurate batch speech recognition |
| `com/k2fsa/sherpa/onnx/OfflineSpeakerDiarization.kt` | model/clustering configs, `OfflineSpeakerDiarizationSegment`, `OfflineSpeakerDiarization` | Speaker segmentation and clustering | Multi-speaker transcript labeling |
| `com/k2fsa/sherpa/onnx/OfflineSpeechDenoiser.kt` | model configs, `OfflineSpeechDenoiser` | Batch speech enhancement | Cleaner recordings before recognition |
| `com/k2fsa/sherpa/onnx/OfflineStream.kt` | `OfflineStream` | Native stream handle for offline inference | JNI resource wrapper for batch models |
| `com/k2fsa/sherpa/onnx/OnlinePunctuation.kt` | `OnlinePunctuationModelConfig`, `OnlinePunctuationConfig`, `OnlinePunctuation` | Streaming punctuation restoration | Readable live transcripts |
| `com/k2fsa/sherpa/onnx/OnlineRecognizer.kt` | endpoint/model configs, `OnlineRecognizerResult`, `OnlineRecognizer` | Streaming ASR with endpoint detection and multiple model families | Real-time transcription foundation |
| `com/k2fsa/sherpa/onnx/OnlineSpeechDenoiser.kt` | `OnlineSpeechDenoiserConfig`, `OnlineSpeechDenoiser` | Streaming noise suppression | Cleaner live audio |
| `com/k2fsa/sherpa/onnx/OnlineStream.kt` | `OnlineStream` | Native streaming inference handle | JNI resource wrapper for streaming models |
| `com/k2fsa/sherpa/onnx/QnnConfig.kt` | `QnnConfig` | Qualcomm QNN/NPU execution-provider configuration | Hardware-accelerated inference where available |
| `com/k2fsa/sherpa/onnx/Speaker.kt` | `SpeakerEmbeddingExtractor`, `SpeakerEmbeddingManager`, `SpeakerRecognition` | Speaker embedding extraction and verification | On-device speaker identification |
| `com/k2fsa/sherpa/onnx/SpeakerEmbeddingExtractorConfig.kt` | `SpeakerEmbeddingExtractorConfig` | Speaker extractor model/provider configuration | Typed speaker-model setup |
| `com/k2fsa/sherpa/onnx/SpokenLanguageIdentification.kt` | Whisper/custom configs, `SpokenLanguageIdentification` | Spoken-language detection for audio | Multilingual routing and settings |
| `com/k2fsa/sherpa/onnx/Tts.kt` | `OfflineTts*ModelConfig` (Vits/Matcha/Kokoro/ZipVoice/Kitten/Pocket/Supertonic), `OfflineTtsModelConfig`, `OfflineTtsConfig`, `GeneratedAudio`, `GenerationConfig`, `OfflineTts` | On-device TTS model configuration and synthesis wrapper | Offline speech synthesis capability |
| `com/k2fsa/sherpa/onnx/Vad.kt` | `SileroVadModelConfig`, `TenVadModelConfig`, `VadModelConfig`, `SpeechSegment`, `Vad` | Voice-activity detection and speech segmentation | Endpointing and efficient audio processing |
| `com/k2fsa/sherpa/onnx/VersionInfo.kt` | `VersionInfo` | Exposes native sherpa-onnx runtime version | Diagnostics and compatibility checks |
| `com/k2fsa/sherpa/onnx/WaveReader.kt` | `WaveData`, `WaveReader` | Reads WAV files/assets into sample buffers | Consistent input for offline inference APIs |
| `com/k2fsa/sherpa/onnx/mithi/MithiEngine.kt` | `MithiEngine` (`initialize`, `synthesize`, `stop`, `release`, `ensureAssets`, `SAMPLE_RATE`, `LANGUAGES`, `DEFAULT_VOICE`) | Runs the bundled offline Mithi Tiny (Oomni, Apache-2.0) graph pipeline with the female Charvi voice: text → eSpeak IPA → ONNX reader/writer/decoder → 24 kHz float audio | Zero-network neural TTS for English and 10 Indian languages, including Bengali, without any cloud key |
| `com/k2fsa/sherpa/onnx/mithi/MithiDepth.kt` | `MithiDepth` (`sampleCodes`, `prosody`) | Per-row quantized depth-head sampler and f0/energy interpolation from `depth.bin`/`depth.json` | Faithful Mithi prosody without a second runtime |
| `com/k2fsa/sherpa/onnx/mithi/MithiPhonemizer.kt` | `MithiPhonemizer`, `EspeakMapping` (`english`, `generic`, `protectPunctuation`, `withClausePunctuation`, `restoreParens`) | Splits text into Latin runs and native-script runs, phonemizes via eSpeak NG and maps IPA into the Kokoro/Misaki inventory | Correct mixed-language pronunciation matching the Mithi reference frontend |
| `com/k2fsa/sherpa/onnx/mithi/MithiNative.kt` | `MithiNative` (`nativeEspeakInit`, `nativeEspeakPhonemize`, `nativeCreateSession`, `nativeReleaseSession`, `nativeRun`) | JNI surface for eSpeak NG phonemization and the bundled ONNX Runtime C API | Reuses the existing `libonnxruntime.so`; no extra Java runtime dependency |
| `com/k2fsa/sherpa/onnx/mithi/MithiJson.kt` | `MithiJson`, JSON accessor helpers | Shared JSON parsing for `config.json`, `mithi.json`, `voices.json`, `depth.json` | Small dependency-free model metadata reader |
| `onnx/src/main/cpp/CMakeLists.txt` | `mithi_jni` target linking `onnxruntime` and `espeak-ng`, with `-Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384` | Builds the JNI bridge for all four ABIs with 16 KB ELF alignment (NDK r27 defaults to 4 KB) | Reproducible native bridge build that runs on 16 KB-page Android 15+ devices |
| `onnx/src/main/cpp/mithi_jni.c` | eSpeak init/phonemize, ORT session create/release/run | Native implementation of `MithiNative` | Thread-safe phonemization and generic named-tensor inference |
| `onnx/src/main/cpp/include/` | `onnxruntime_c_api.h`, `onnxruntime_ep_c_api.h`, `onnxruntime_error_code.h`, `espeak-ng/speak_lib.h` | ORT 1.28.2 C API and eSpeak NG headers | Compiles the bridge without external includes |
| `onnx/src/main/assets/mithi_tiny/` | `config.json`, `mithi.json`, `voices.json`, `depth.json`, `*.onnx.gz`, `depth.bin.gz` | Bundled Mithi Tiny model, Charvi voice bank and depth sampler | Offline Charvi voice with no download step |
| `onnx/src/main/assets/espeak-ng-data/` | `phondata`, `phontab`, `phonindex`, `intonations`, language dictionaries and `lang/`/`voices/` trees | Trimmed eSpeak NG data for the Mithi languages | IPA phonemization on-device |
| `onnx/src/main/assets/licenses/mithi/` | `mithi-tiny-LICENSE`, `mithi-tiny-README.md` | Mithi Apache-2.0 license and attribution | License compliance |
| `onnx/src/main/jniLibs/{armeabi-v7a,arm64-v8a,x86,x86_64}/libttsespeak.so` | Prebuilt eSpeak NG 1.52.0 (GPLv3), rebuilt from upstream `android/jni` with 16 KB page alignment on the 64-bit ABIs | Provides eSpeak C API for phonemization | Phonemization without compiling eSpeak NG in this project; runs on 16 KB-page devices |

### 14.11 Module build files for speech

| File | Key declarations | Why used | Benefits |
|---|---|---|---|
| `speech/build.gradle.kts` | Android library config; exported OkHttp/Ktor-adjacent HTTP, coroutines, serialization, DateTime, Commons Text and QuickJS APIs | Configures `:speech` (namespace `me.rerere.speech`, minSdk 26) and exposes shared runtime dependencies to `:app` | Keeps speech providers isolated while sharing HTTP/cache utilities |
| `speech/src/main/AndroidManifest.xml` | Empty manifest | Module manifest placeholder | Allows the library to build without extra component declarations |

### 14.12 Tests and test fixtures

`:app` unit tests live under `app/src/test/java/com/naira/assistant/` (paths below relative to that root).

| Test file | Focus / what it protects |
|---|---|
| `ExampleUnitTest.kt` | Basic sanity test |
| `ai/AgentContinuationPolicyTest.kt` | Agent continuation policy decisions |
| `ai/AgentOrchestratorTest.kt` | Specialist delegation parsing, limits and progress |
| `ai/AssistantApiServiceTest.kt` | Prompt augmentation, URL validation, tool/model adapters |
| `ai/AssistantSamplingTest.kt` | Fixed sampling profile invariants |
| `ai/ConversationHistoryTest.kt` | History compaction and character budget behavior |
| `ai/IntentResolverTest.kt` | Rule-based intent detection including Bangla phrasing |
| `ai/chat/MessageContextLimitTest.kt` | Context-limit handling |
| `ai/chat/MessageMetadataTest.kt` | Provider metadata schema round trips |
| `ai/chat/MessageNoticeTest.kt` | Notice message behavior and extraction |
| `ai/chat/MessageToolMigrationTest.kt` | Migration of legacy tool message parts |
| `ai/chat/MessageUploadValidationTest.kt` | Attachment upload validation |
| `ai/chat/MessageVisibilityTest.kt` | Visibility and synthetic message flags |
| `ai/chat/StreamChunkHandlerTest.kt` | Interleaved stream chunk merging |
| `ai/chat/ToolApprovalStateTest.kt` | Tool approval state transitions |
| `ai/chat/UIMessagePartTest.kt` | Message part behavior |
| `ai/chat/UIMessageSerializationTest.kt` | Message JSON serialization compatibility |
| `ai/koog/KoogAgentRunnerTest.kt` | Agent loop, tool execution and continuation |
| `ai/koog/KoogPromptMapperTest.kt` | App ↔ Koog prompt/result mapping |
| `ai/koog/KoogSpecialistRunnerTest.kt` | Specialist runner budget and timeout handling |
| `ai/koog/KoogToolBridgeTest.kt` | Tool bridge conversion/execution |
| `ai/model/ModelFilterTest.kt` | Keyword/capability model filtering |
| `ai/model/ModelRegistryTest.kt` | Model resolution and overrides |
| `ai/model/ModelsDevCatalogTest.kt` | models.dev catalog parsing and alias index |
| `ai/util/FileEncoderExifTransformTest.kt` | EXIF orientation transforms |
| `ai/util/JsonTest.kt` | Shared JSON helper behavior |
| `core/database/chat/ChatLabelTest.kt` | Single-line chat label formatting |
| `core/notify/AssistantNotifierTest.kt` | Toast/notification delivery surface resolution |
| `core/prompt/InstructionsTest.kt` | System prompt structure and content |
| `core/service/AuthErrorMessagesTest.kt` | Friendly auth error mapping |
| `core/service/screen/ScreenAccessEnablementTest.kt` | Accessibility enabled-services parsing |
| `core/service/wikipedia/WikipediaApiServiceTest.kt` | Wikipedia request/parse behavior |
| `core/sound/AppMediaPlayerStateTest.kt` | Media player state snapshots |
| `core/sound/AsrProviderSettingsTest.kt` | ASR provider settings storage |
| `core/sound/GeminiSchemaSanitizerTest.kt` | Gemini tool schema subset stripping |
| `core/sound/SpeechRecognizerErrorTest.kt` | Speech recognizer error mapping |
| `core/sound/SpokenSpeechTrackerTest.kt` | Sentence boundaries for streamed TTS |
| `core/sound/VoiceSessionFactoryTest.kt` | Voice pipeline selection and Live declarations |
| `core/sound/WakeWordKeywordsTest.kt` | Bundled wake-word keyword/token contract against `onnx` assets |
| `core/sound/live/GeminiLiveProtocolTest.kt` | Gemini Live protocol DTOs/constants |
| `core/sound/live/GeminiLiveServerMessageTest.kt` | Gemini Live server event parsing |
| `core/sync/model/SupabaseRecordMappingTest.kt` | Supabase record mapping |
| `core/tools/CricketToolsTest.kt` | Cricket tool response formatting |
| `core/tools/RandomToolExecutorTest.kt` | Random tool behavior |
| `core/tools/ToolExecutorTest.kt` | Tool schema validation |
| `core/tools/ToolRegistrySchemaTest.kt` | Independent-tool registry inventory and schema consistency |
| `sandbox/SandboxSharedStorageAccessTest.kt` | The full-access rule by Android version: write permission on the legacy view, never a scoped view, all-files access, and which permissions each version requests |
| `sandbox/files/SandboxFileSearchTest.kt` | Read-only sandbox file tools: bounded reads with a hash, and glob/grep that stay inside the sandbox and skip version-control directories |
| `sandbox/files/SandboxPathResolverTest.kt` | `/mnt/shared` is refused while closed, resolves inside the granted directory when open, and is its own root that `..` cannot climb above |
| `sandbox/jobs/SandboxJobOutputTest.kt` | The UTF-8 byte ring: tail retention, truncation counting and boundary-safe text |
| `sandbox/jobs/SandboxJobStoreTest.kt` | Durable job state, output retention, stop, stop-all with reopening admission, and that a running job leaves the rootfs mutation lock free (uses `BlockingProcessMain.kt`) |
| `sandbox/manager/SandboxOperationStateTest.kt` | The operation runner's cancel, package label, single-operation guard and bounded output log |
| `sandbox/download/SandboxDownloaderTest.kt` | Retry, mirror fallback, HTTP Range resume, verification and prompt cancellation of the shared downloader |
| `sandbox/packages/AlpineDownloadsTest.kt` | HTTPS host-source rule and Alpine `.apk` gzip-member checksum verification |
| `sandbox/packages/AlpinePackageIndexTest.kt` | APKINDEX parsing, Alpine version ordering and dependency change resolution |
| `sandbox/packages/PackageManagementTest.kt` | apt and apk flows against a fake executor: base-package protection, naming rules and world metadata |
| `sandbox/process/SandboxProcessRunnerTest.kt` | Real child process: the start lock is released while the process runs and is awaited while a caller holds it |
| `sandbox/rootfs/ProotRootfsInstallerTest.kt` | Pinned archive URLs and hashes, and what rootfs configuration writes for each distribution |
| `sandbox/rootfs/RootfsArchiveExtractorTest.kt` | Tar extraction through guest-aware path resolution, including hard links |
| `presentation/terminal/tool/TerminalManagementToolTest.kt` | Every independent terminal tool's schema, and that the chat approval prompt and the gate for callers without approval agree on each tool |
| `presentation/terminal/tool/TerminalToolExecutorTest.kt` | Terminal action routing against a fake sandbox: default wait budget, plain-text results, setup guidance, tool-side timeouts returning errors instead of cancelling, and the storage note |
| `presentation/terminal/tool/result/BoundedFileReadJsonTest.kt` | Byte- and line-mode file_read paging, envelopes and error normalization |
| `presentation/terminal/tool/result/ShellFileEditTest.kt` | file_edit matching, line endings, SHA-256 preconditions and snippets |
| `presentation/terminal/tool/result/ShellTextUtilitiesTest.kt` | UTF-8 slicing, line counting, glob matching and path normalization |
| `presentation/terminal/tool/result/ShellToolTextTest.kt` | The plain-text rendering of terminal tool envelopes for the model |
| `core/tools/ToolSearchEngineTest.kt` | BM25 tool ranking |
| `core/tools/definition/DeviceManagementToolSchemaTest.kt` | Device management schema shape |
| `core/tools/executor/AppToolExecutorTest.kt` | Installed-app matching/open behavior |
| `core/tools/executor/CalendarToolExecutorTest.kt` | Calendar action handling |
| `core/tools/executor/CommunicationToolExecutorTest.kt` | Communication drafts and contact resolution |
| `core/tools/executor/MediaToolExecutorTest.kt` | Media key/volume action handling |
| `core/tools/executor/NotificationToolExecutorTest.kt` | Notification action delegation |
| `core/tools/executor/ReminderToolExecutorTest.kt` | Reminder action behavior |
| `core/tools/executor/TodoToolExecutorTest.kt` | To-do action behavior |
| `core/tools/executor/ToolArgumentParsingTest.kt` | Tag argument parsing |
| `core/tools/executor/WikipediaToolExecutorTest.kt` | Wikipedia tool handling |
| `core/tools/memory/MemoryManagerTest.kt` | Zero-start Markdown memory library, category extraction, insert/update/remove/merge, per-file limits with spill into related numbered files, chain-wide lookup, prompt caps, unique patches and path safety |
| `core/tools/skill/SkillManagerTest.kt` | Markdown skill library CRUD, seeding, migration, metadata recovery and built-in tool filtering |
| `presentation/skills/SkillManagementSchemaTest.kt` | Five `skill_*` tool schemas and settings gating |
| `core/util/YouTubeLinkFormatTest.kt` | YouTube URL and duration helpers |
| `domain/ApiKeyStorageTest.kt` | Provider/model resolution and key storage |
| `domain/AssistantVoiceTest.kt` | Voice enum mapping |
| `domain/LanguageManagerTest.kt` | Language parsing and STT language tags |
| `domain/LegacySettingsCleanupTest.kt` | Legacy preference cleanup |
| `domain/settings/EmailContactTest.kt` | Email validation and contacts |
| `presentation/main/AssistantErrorMappingTest.kt` | User-facing assistant error mapping |
| `presentation/main/AssistantModelSelectionTest.kt` | Model ID resolution for providers |
| `presentation/main/AssistantMoodTest.kt` | Mood decoding and canonical lookup |
| `presentation/main/AssistantToolMappingTest.kt` | Tool calls mapped to UI models |
| `presentation/main/AssistantTurnDecodingTest.kt` | Streaming assistant turn decoding |
| `presentation/main/component/SpaceSceneTest.kt` | Sparse deterministic star field, twinkle alpha bounds, comet cycle quiet/travel/fade behavior |
| `presentation/settings/permission/PermissionRequestOutcomeTest.kt` | Permission request outcome mapping |
| `tool/PhoneControlToolSchemaTest.kt` | Independent phone tool schemas |
| `tool/ManagedToolArchitectureTest.kt` | Independent-tool provider registry and policy behavior |
| `presentation/memories/MemoryManagementSchemaTest.kt` | Independent category memory tool schemas and settings gating |
| `tool/domain/callback/` | Tool callback contracts | Callback contracts for alarm, calendar, notes, reminder and to-do tools | Decouples tool specs from storage |

`:speech` and `:onnx` tests:

| Test file | Focus |
|---|---|
| `speech/src/test/java/me/rerere/asr/ASRProviderSettingDeepSeekTest.kt` | DeepSeek ASR settings |
| `speech/src/test/java/me/rerere/asr/ASRProviderSettingMiMoTest.kt` | MiMo ASR settings |
| `speech/src/test/java/me/rerere/asr/ASRProviderSettingStepTest.kt` | Step ASR settings |
| `speech/src/test/java/me/rerere/asr/ASRProviderSettingVolcengineTest.kt` | Volcengine ASR settings |
| `speech/src/test/java/me/rerere/asr/ASRVoiceTurnTest.kt` | Server-VAD utterance sequencing |
| `speech/src/test/java/me/rerere/asr/providers/VolcengineASRProtocolTest.kt` | Volcengine V3 framing/result decoding |
| `speech/src/test/java/me/rerere/common/ExampleUnitTest.kt` | Common module sanity test |
| `speech/src/test/java/me/rerere/common/http/sse/RealEventSourceTest.kt` | SSE client behavior |
| `speech/src/test/java/me/rerere/tts/ExampleUnitTest.kt` | TTS module sanity test |
| `speech/src/test/java/me/rerere/tts/provider/TTSProviderSettingDeepSeekTest.kt` | DeepSeek TTS settings |
| `speech/src/test/java/me/rerere/tts/provider/TTSProviderSettingElevenLabsTest.kt` | ElevenLabs TTS settings |
| `speech/src/test/java/me/rerere/tts/provider/TTSProviderSettingFishAudioTest.kt` | Fish Audio TTS settings |
| `speech/src/test/java/me/rerere/tts/provider/TTSProviderSettingMiMoTest.kt` | MiMo TTS settings |
| `speech/src/test/java/me/rerere/tts/provider/TTSProviderSettingStepTest.kt` | Step TTS settings |
| `speech/src/test/java/me/rerere/tts/provider/providers/MiMoTTSProviderTest.kt` | MiMo SSE TTS streaming/parsing |
| `speech/src/test/java/me/rerere/tts/provider/providers/VolcengineTTSProviderTest.kt` | Volcengine TTS streaming/parsing |
| `onnx/src/test/java/com/k2fsa/sherpa/onnx/ExampleUnitTest.kt` | ONNX module sanity test |
| `onnx/src/test/java/com/k2fsa/sherpa/onnx/mithi/MithiMappingTest.kt` | eSpeak→Kokoro phoneme mapping and Mithi JSON helper contracts |

Instrumented tests (Compose/Android stubs): `app/src/androidTest/java/com/naira/assistant/ExampleInstrumentedTest.kt`, `speech/src/androidTest/java/me/rerere/tts/ExampleInstrumentedTest.kt`, `speech/src/androidTest/java/me/rerere/common/ExampleInstrumentedTest.kt`, `onnx/src/androidTest/java/com/k2fsa/sherpa/onnx/ExampleInstrumentedTest.kt`.

Stream-trace fixtures (`app/src/test/resources/stream-traces/`):

| Fixture | Purpose |
|---|---|
| `README.md` | Explains the recorded SSE trace format (`events.jsonl` + `expected.json`) |
| `generated/claude/deepseek-anthropic-tool/` | Claude-compatible streaming trace for DeepSeek tool call |
| `generated/claude/openrouter-claude-tool/` | Claude-compatible streaming trace via OpenRouter |
| `generated/google-generateContent/gemini-image/` | Gemini generateContent image event trace |
| `generated/google-generateContent/gemini-search-continue/` | Gemini search continuation trace |
| `generated/google-generateContent/gemini-search-tool/` | Gemini search tool trace |
| `generated/google-generateContent/gemini-tool/` | Gemini tool-call trace |
| `generated/openai-chat/deepseek-chat-tool/` | OpenAI chat-completions trace for DeepSeek tool call |
| `generated/openai-chat/openrouter-completions-tool/` | OpenAI chat-completions trace via OpenRouter |
| `generated/openai-responses/deepseek-responses-server-tool/` | Responses API trace for DeepSeek server tool |
| `generated/openai-responses/deepseek-responses-tool/` | Responses API trace for DeepSeek tool call |
| `generated/openai-responses/openai-responses-tool/` | Responses API trace for OpenAI tool call |
| `generated/openai-responses/openrouter-gpt-responses-tool/` | Responses API trace for OpenRouter GPT tool call |

### 14.13 `:app` Android resources

| Resource | Why used | Benefits |
|---|---|---|
| `app/src/main/res/drawable/app_icon.webp`, `app_icon_round.webp` | Launcher icon artwork (WebP) | Consistent branded app icon at a fraction of the PNG size |
| `app/src/main/res/drawable/ic_google.webp` | Google sign-in/provider mark | Branded auth/provider UI |
| `app/src/main/res/drawable/ic_launcher_background.xml`, `ic_launcher_foreground.xml` | Adaptive icon layers | Correct launcher icon on API 26+ |
| `app/src/main/res/drawable/ic_stat_assistant.xml` | Notification small icon | Status-bar notification icon |
| `app/src/main/res/drawable/login_illustration.webp` | Auth screen illustration | Friendlier sign-in UI |
| `app/src/main/res/drawable/naira_base.webp`, `naira_eyes_{closed,half,open}.webp`, `naira_mouth_{closed,mid,small,wide}.webp` | Layered Naira avatar face/mouth/eyes frames (WebP) | Animated mood-aware assistant avatar without the multi-MB PNG cost |
| `app/src/main/res/font/inter_variable.ttf` | Inter variable font | Weight-flexible typography |
| `app/src/main/res/font/plus_jakarta_sans_{light,regular,medium,semi_bold,bold,extra_bold}.ttf` | Plus Jakarta Sans weights | Brand/display typography |
| `app/src/main/res/raw/inter_ofl.txt` | Inter font OFL license | Font license compliance |
| `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml`, `ic_launcher_round.xml` | Adaptive icon descriptors | API 26+ icon rendering |
| `app/src/main/res/mipmap-{m,h,xh,xxh,xxxh}dpi/ic_launcher.webp`, `ic_launcher_round.webp` | Density-specific launcher bitmaps | Crisp launcher icons on all densities |
| `app/src/main/res/values/colors.xml`, `strings.xml`, `themes.xml` | Base colors, app name/accessibility strings, terminal install/reset snackbars, light theme | Shared resource values |
| `app/src/main/res/values-night/themes.xml` | Night theme variant | Dark launch theme |
| `app/src/main/res/xml/accessibility_service_config.xml` | Accessibility service capabilities/feedback config | Safe phone-control binding |
| `app/src/main/res/xml/backup_rules.xml`, `data_extraction_rules.xml` | Backup/transfer exclusion rules | Keeps local credentials/device data out of cloud backup |
| `app/.gitignore` | App build-ignore rules | Prevents committing build output |

---

## 15. Final Directives

1. Full project development access is authorized.
2. No existing module is automatically read-only.
3. Root Gradle configuration may be modified when necessary.
4. Valid architectural improvements are permitted.
5. Existing functionality must be preserved unless intentionally changed.
6. Security, compatibility and maintainability are mandatory.
7. Avoid unnecessary dependencies and duplicate implementations.
8. Verify changes instead of assuming success.
9. Keep documentation synchronized with significant architecture changes.
10. Never misrepresent implementation or test results.

**Final Principle: Analyze intelligently, make valid changes across the entire project, maintain architectural integrity, and deliver a verified implementation—not just suggestions.**