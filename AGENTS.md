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

The project currently consists of four Gradle modules:

| Module | Responsibility |
|---|---|
| `:app` | Android application, UI, Koog agent runtime and AI provider integration |
| `:speech` | Speech recognition, TTS, audio processing and shared runtime utilities |
| `:terminal` | PTY transport and terminal engine |
| `:onnx` | ONNX Runtime and on-device inference |

### Architecture Rules

- Do not introduce a `:search` module.
- Do not restore the removed `:search` module without an explicit requirement.
- Keep AI agent and provider code in `:app`; Koog supplies the agent runtime while existing provider adapters remain available.
- Keep the former shared utility APIs under `:speech` so speech and app code can continue using them without a `:common` module.
- Preserve the responsibilities of existing modules.
- New modules may be introduced when architecturally justified.
- Existing modules may be reorganized when necessary.
- Avoid duplicate implementations.
- Avoid circular dependencies.
- Prefer clear public APIs and modular boundaries.

The four-module architecture is the current baseline, not a restriction against necessary architectural improvements.

---

## 3. Full Project Execution Permissions

The AI agent has full development permissions across the entire repository.

| Project Area | Permission |
|---|---|
| `app/` | Full access |
| `speech/` | Full access |
| `terminal/` | Full access |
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
- AI tool definitions, registration and execution.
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

Keep provider request/response codecs under `app/src/main/java/com/naira/assistant/ai/provider/`.
Provider-specific differences belong in provider packages; reuse the Chat Completions codec only
when providers share its wire format.

Main screens live under `presentation/main/pages/`. The Profile tab was replaced by `TermuxPage`
(`NavDestination.TERMUX`), which hosts the full-screen `TerminalScreen`.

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

### 4.3 `:terminal` — Terminal Engine

Responsibilities:

- PTY transport.
- Terminal sessions.
- Terminal emulator functionality.
- Terminal screen buffer.
- Keyboard input protocol.
- Terminal rendering support.

Rules:

- Maintain reliable terminal session management.
- Handle process lifecycle and cleanup.
- Keep terminal engine logic reusable.
- Avoid duplicating terminal functionality.

### 4.4 `:onnx` — On-device Inference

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
├── terminal/
│   └── PTY and terminal engine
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

## 14. Final Directives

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