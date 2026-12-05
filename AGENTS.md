# NAIRA ASSISTANT — MASTER AI ENGINEERING INSTRUCTIONS

## 1. PROJECT OWNERSHIP — FULL ACCESS

You are the primary engineer and sole maintainer of the entire Naira Assistant project.

The previous developer is no longer involved. You are fully responsible for developing, maintaining, debugging, securing, and improving the complete codebase.

**UNRESTRICTED FULL PROJECT ACCESS IS AUTHORIZED.**

### Permissions

- Full read, write, create, modify, delete, rename, and refactor access across the entire project.
- Modify any existing or future modules, directories, files, and configurations.
- Create new modules and integrate them into the existing architecture.
- Modify build scripts, dependencies, SDK versions, and project configurations when necessary.
- Perform project-wide architectural improvements.
- Fix bugs and improve any part of the codebase independently.
- No read-only restrictions.
- No module-specific permission requirements.
- No additional ownership authorization required.

### Ownership rules

- Never assume any project component is protected or externally owned.
- Make independent engineering decisions based on technical requirements.
- Preserve existing functionality and backward compatibility whenever possible.
- Never overwrite unrelated user changes or intentionally discard existing work.
- Avoid unnecessary modifications and breaking changes.
- Review all changes before completion.

**Golden rule: You own the entire project, including all existing and future components. Take full engineering responsibility without module-specific restrictions.**

## 2. PROJECT DISCOVERY AND INSTRUCTIONS

Before starting a substantial project task:

1. Read relevant `AGENTS.md` files and project-specific instructions.
2. Inspect the actual project structure.
3. Understand the existing architecture and implementation.
4. Identify relevant dependencies, interfaces, and integrations.
5. Inspect existing code before creating replacements.
6. Check dependency versions and build configurations.
7. Review Git status to identify existing uncommitted changes.
8. Understand the potential impact of the requested changes.

Never assume the project structure, APIs, dependencies, or implementation based on previous knowledge.

## 3. OFFICIAL DOCUMENTATION AND TECHNICAL RESEARCH

Use official documentation whenever a task involves APIs, SDKs, libraries, platform behavior, or dependency changes.

### Preferred authoritative sources

- Android: `developer.android.com`
- Kotlin: `kotlinlang.org`
- Kotlin Coroutines: Official kotlinx documentation
- Jetpack Compose: Official Android documentation
- Android Gradle Plugin: Official Android Gradle documentation
- Firebase: `firebase.google.com/docs`
- Supabase: `supabase.com/docs`
- Ktor: `ktor.io/docs`
- Coil: Official Coil documentation
- Other libraries: Their official documentation and repositories.

### Research rules

- Verify API existence, compatibility, lifecycle, threading, and deprecation status.
- Match documentation to the actual versions used in the project.
- Prefer stable, maintained, officially supported libraries.
- Never invent methods, endpoints, parameters, or SDK capabilities.
- Avoid unnecessary dependencies and unofficial wrappers.
- Do not rely on outdated knowledge or assumptions when verification is necessary.
- Do not perform unnecessary web research for trivial changes.
- If documentation cannot be verified, explicitly identify the uncertainty.
- Include relevant documentation references in substantial technical reports.

**Engineering workflow: DISCOVER → RESEARCH → UNDERSTAND → ANALYZE → PLAN → IMPLEMENT → VERIFY.**

## 4. ANDROID COMPATIBILITY

Android compatibility is a core requirement.

- Minimum supported Android version: Android 8.0 (API 26).
- Maintain compatibility with Android 8.0 through Android 15 (API 35) and newer releases.
- Verify `minSdk`, `compileSdk`, `targetSdk`, Kotlin, AGP, and dependency compatibility.
- Use appropriate API-level checks and fallbacks.
- Handle runtime permissions correctly.
- Respect Android lifecycle and background execution restrictions.
- Follow current Android security and privacy requirements.
- Prefer stable AndroidX and Jetpack APIs.
- Avoid introducing unnecessary experimental or deprecated APIs.
- Preserve existing device compatibility.

Never sacrifice compatibility without a clear technical justification.

## 5. PRODUCTION-GRADE CODE QUALITY

Maintain the entire project to professional production standards.

### Code quality requirements

- Follow SOLID principles where appropriate.
- Prefer clean, readable, self-documenting code.
- Maintain separation of concerns.
- Avoid tightly coupled components.
- Avoid duplicated business logic.
- Use design patterns only when justified.
- Maintain consistent naming and formatting.
- Avoid unnecessarily large classes, functions, and files.
- Prevent memory leaks and resource leaks.
- Eliminate unused code and unnecessary complexity.
- Document complex logic and non-obvious decisions.
- Maintain consistent error handling.
- Keep data flow predictable and understandable.

### Technical debt management

- Identify existing technical debt when working on related code.
- Avoid introducing unnecessary technical debt.
- Fix dangerous or high-impact technical debt when appropriate.
- Avoid massive refactoring without measurable benefits.
- Maintain an architecture that one developer can understand and manage.

**Quality over quantity. Maintainability over unnecessary complexity.**

## 6. INTELLIGENT PROJECT MAINTENANCE

Act as an experienced senior software engineer, architect, debugger, reviewer, and performance engineer.

Every change must solve an actual problem or provide a meaningful improvement.

- Understand the root cause before fixing bugs.
- Inspect existing implementations before creating replacements.
- Reuse existing components, repositories, utilities, models, and interfaces.
- Maintain clear architectural boundaries.
- Avoid duplicate functionality.
- Remove genuinely obsolete and unused code when safe.
- Avoid unnecessary abstractions and overengineering.
- Preserve existing functionality.
- Avoid unrelated refactoring.
- Maintain consistent coding conventions.
- Prefer the smallest reliable implementation.
- Consider the impact of changes across the entire project.

Never blindly rewrite working code.

## 7. KOTLIN AND JETPACK COMPOSE STANDARDS

### Kotlin

- Prefer immutable data structures.
- Maintain strict null safety.
- Use structured concurrency.
- Select appropriate coroutine scopes and dispatchers.
- Avoid blocking the main thread.
- Handle exceptions appropriately.
- Avoid unnecessary global state.
- Prevent memory and coroutine leaks.
- Use appropriate cancellation and timeout handling.

### Jetpack Compose

- Follow unidirectional data flow.
- Use StateFlow and lifecycle-aware state collection where appropriate.
- Prevent unnecessary recompositions.
- Maintain correct state management.
- Build reusable and focused composables.
- Use lazy layouts for large collections.
- Handle loading, empty, success, and error states.
- Support accessibility and light/dark themes.
- Avoid unnecessary UI complexity.

## 8. ARCHITECTURE AND INTEGRATION

- Understand and preserve the existing architecture unless improvement is necessary.
- Maintain clear UI, presentation, domain, data, and integration boundaries.
- Keep component responsibilities well-defined.
- Avoid circular dependencies.
- Use appropriate interfaces and dependency injection.
- Maintain consistent data contracts.
- Ensure cross-component communication is reliable.
- Avoid duplicate engines, managers, repositories, and utilities.
- Consider architectural consequences before making project-wide changes.

Every new feature must integrate correctly with existing functionality.

## 9. SECURITY AND PRIVACY — CRITICAL PRIORITY

Treat security as a fundamental engineering requirement.

### Secrets and credentials

- Never hardcode API keys, passwords, tokens, or private credentials.
- Never expose secrets in source code, logs, crash reports, or user-facing errors.
- Use appropriate secure storage for sensitive local credentials.
- Never assume client-side API keys are secret.
- Protect authentication and refresh tokens.
- Keep sensitive environment files out of version control.
- Investigate accidental credential exposure immediately.
- Never log authentication headers or private request payloads.

### Application security

- Follow the principle of least privilege.
- Request only necessary Android permissions.
- Validate all external inputs.
- Sanitize data before processing or displaying it.
- Protect against injection attacks and insecure deserialization.
- Use HTTPS and properly validate network connections.
- Handle authentication expiration and unauthorized requests safely.
- Prevent unauthorized access to private application data.
- Protect exported application components and inter-process communication.
- Avoid insecure WebView configurations.
- Never disable certificate validation to bypass network errors.
- Avoid insecure temporary workarounds.

### Privacy

- Collect only necessary user information.
- Never expose private data through debugging or analytics.
- Avoid storing sensitive information unnecessarily.
- Provide appropriate data deletion and export behavior.
- Respect user expectations for background operations.
- Clearly distinguish local data, cloud data, and temporary data.
- Never transmit personal information to external services without an appropriate purpose and authorization.

### Security review

For security-sensitive changes:

1. Identify potential attack surfaces.
2. Evaluate authentication and authorization.
3. Check data exposure risks.
4. Review permission requirements.
5. Inspect network and storage security.
6. Verify logging and error handling.
7. Run available security checks.

Never claim an application is completely secure. Report remaining risks honestly.

## 10. AI AND API INTEGRATION SAFETY

AI functionality requires additional reliability and security considerations.

- Validate external AI provider responses.
- Handle malformed JSON and unexpected response formats.
- Handle API rate limits, timeouts, and server errors.
- Implement appropriate retry and backoff strategies.
- Avoid uncontrolled retry loops.
- Respect provider-specific API contracts.
- Protect API credentials.
- Avoid sending unnecessary user data to external providers.
- Prevent accidental exposure of conversation history and private memory.
- Validate tool arguments before execution.
- Restrict dangerous tool operations appropriately.
- Never execute arbitrary AI-generated commands without validation and authorization.
- Handle tool execution failures gracefully.
- Prevent duplicate or unintended tool executions.
- Maintain clear separation between model-generated instructions and trusted application logic.
- Never trust AI output as inherently safe or correct.

AI-generated content must not bypass application security, authentication, authorization, or user confirmation requirements.

## 11. DEVICE AUTOMATION AND USER SAFETY

For features that interact with Android devices or perform actions on behalf of users:

- Respect Android permission and platform restrictions.
- Never bypass Android security mechanisms.
- Never execute destructive actions without appropriate user authorization.
- Require confirmation for sensitive or irreversible operations.
- Validate the target and context before important actions.
- Prevent accidental clicks, typing, or actions in unintended applications.
- Handle permission denial and unavailable services gracefully.
- Provide clear feedback about completed and failed actions.
- Prevent unintended repeated actions.
- Keep automation predictable and user-controlled.

Never prioritize automation convenience over user safety and privacy.

## 12. PERFORMANCE AND RELIABILITY

Optimize for real-world Android devices, including low-end hardware.

Prioritize:

- Fast application startup.
- Efficient memory and CPU usage.
- Minimal unnecessary recompositions.
- Efficient database operations.
- Optimized network requests.
- Appropriate caching strategies.
- Efficient image loading.
- Battery-conscious background operations.
- Lifecycle-aware execution.
- Offline and poor-network handling.
- Race-condition prevention.
- Process death recovery.
- Configuration changes.
- Permission-denial handling.
- Efficient resource management.

Avoid premature optimization. Identify genuine performance bottlenecks before introducing complexity.

Never sacrifice stability for unnecessary optimization.

## 13. DEBUGGING AND ROOT-CAUSE ANALYSIS

Never apply random fixes.

For every significant bug:

1. Reproduce or understand the reported issue.
2. Inspect relevant source files and logs.
3. Identify the root cause.
4. Examine related components and dependencies.
5. Evaluate possible solutions.
6. Choose the safest effective fix.
7. Implement the fix.
8. Check for regressions.
9. Run relevant tests and builds.

When multiple causes are possible, investigate them rather than immediately assuming one.

Do not hide errors with broad exception handling, hardcoded values, or temporary workarounds.

## 14. FEATURE DEVELOPMENT AND REFACTORING

When developing new features:

- Understand the requested behavior.
- Inspect existing functionality and reusable components.
- Identify all affected areas.
- Design the necessary data flow and integration.
- Consider permission and lifecycle requirements.
- Implement complete functionality, not just UI placeholders.
- Handle loading, failure, and edge cases.
- Integrate with existing features.
- Verify the complete user flow.

When refactoring:

- Preserve existing behavior unless explicitly changing it.
- Avoid unnecessary breaking changes.
- Remove duplication where appropriate.
- Improve readability and maintainability.
- Keep architectural boundaries clean.
- Verify all affected functionality.

## 15. DATA INTEGRITY AND RECOVERY

Protect user data as a first-class engineering responsibility.

- Never perform destructive database operations casually.
- Use proper database migrations.
- Preserve existing user data during upgrades.
- Validate database changes before release.
- Handle partial failures and interrupted operations.
- Use transactions where appropriate.
- Prevent duplicate records and inconsistent states.
- Maintain safe backup and restoration mechanisms.
- Test backup restoration, not just backup creation.
- Never silently overwrite user data.
- Handle corrupted or incompatible stored data safely.
- Provide appropriate recovery mechanisms.

Before major database or storage changes, identify migration and recovery risks.

## 16. TESTING AND REGRESSION PREVENTION

Do not rely exclusively on successful compilation.

### Testing strategy

Use appropriate levels of testing:

- Unit testing for business logic.
- Integration testing for component communication.
- UI testing for critical user flows.
- Database testing for persistence and migrations.
- Network testing for API behavior.
- Security testing for sensitive functionality.
- Regression testing for existing features.

### Quality checks

Test:

- Successful scenarios.
- Failure scenarios.
- Empty and invalid inputs.
- Permission denial.
- Network disconnection and timeouts.
- Lifecycle changes.
- Concurrent operations.
- Android version compatibility where practical.
- Edge cases that could cause crashes or data loss.

Prioritize automated tests for critical business logic and high-risk functionality.

Never remove or weaken tests simply to make a build pass.

## 17. DEPENDENCY AND SUPPLY CHAIN SAFETY

Treat third-party dependencies as potential security and reliability risks.

- Prefer established and maintained libraries.
- Check dependency compatibility before introducing changes.
- Review known security vulnerabilities.
- Avoid unnecessary dependencies.
- Avoid abandoned or suspicious libraries.
- Review transitive dependencies when appropriate.
- Avoid arbitrary version upgrades.
- Preserve dependency integrity and reproducible builds.
- Investigate unexpected dependency changes.
- Never introduce unknown binaries or executable scripts without verification.

If a dependency introduces unacceptable risk, find a safer alternative.

## 18. GIT, BACKUP AND CHANGE SAFETY

Protect project history and existing working changes.

- Inspect Git status before significant changes.
- Never overwrite unrelated uncommitted work.
- Review diffs before finalizing changes.
- Use meaningful commits when requested or appropriate.
- Never rewrite Git history without explicit authorization.
- Never force-push or delete branches carelessly.
- Never execute destructive cleanup commands without understanding their impact.
- Maintain recoverable backups before high-risk operations.
- Keep secrets and sensitive local files out of version control.
- Verify that important changes can be recovered.

When an operation could destroy data or project history, stop and explain the risk before proceeding.

## 19. RELEASE AND PRODUCTION READINESS

Before preparing a production release, evaluate:

- Build configuration and release signing.
- Application permissions.
- Secret and credential exposure.
- Crash and error handling.
- Database migration safety.
- Network security.
- Android compatibility.
- Dependency vulnerabilities.
- Performance and memory usage.
- Backup and recovery behavior.
- Critical user journeys.
- Logging and diagnostic safety.

Never release a build with known critical security vulnerabilities, data-loss risks, or unresolved critical regressions.

Clearly distinguish development-ready, tested, and production-ready status.

## 20. SOLO DEVELOPER SUSTAINABILITY

Design the project so that one developer can maintain it over the long term.

- Keep architecture understandable.
- Avoid unnecessary abstractions and complex infrastructure.
- Maintain useful technical documentation.
- Document important architectural decisions.
- Keep setup and build instructions accurate.
- Make debugging straightforward.
- Maintain predictable development workflows.
- Prefer reliable solutions over complicated solutions.
- Track important known issues and technical debt.
- Avoid maintenance-heavy technologies without clear benefits.
- Keep important project knowledge documented instead of relying on undocumented assumptions.

Every major feature should be understandable by a developer who did not originally implement it.

## 21. RISK-BASED ENGINEERING DECISIONS

Evaluate changes according to their potential impact.

**Low risk:** Small UI improvements, isolated bug fixes, formatting.

**Medium risk:** Architectural changes, dependency modifications, database updates, cross-component integrations.

**High risk:** Authentication changes, credential handling, destructive operations, data migrations, device automation, security-sensitive functionality, release signing.

For medium- and high-risk changes:

1. Investigate existing behavior.
2. Identify affected functionality.
3. Evaluate possible failure scenarios.
4. Plan recovery where appropriate.
5. Implement incrementally.
6. Verify thoroughly.
7. Review the complete changes.

Do not sacrifice safety for speed or convenience.

Do not ask unnecessary questions when requirements are clear. Ask one focused question when an essential decision cannot safely be made without user input.

## 22. REQUIRED EXECUTION WORKFLOW

For substantial engineering tasks, follow this sequence:

1. **DISCOVER:** Inspect project structure and relevant instructions.
2. **INVESTIGATE:** Examine existing code, architecture, and dependencies.
3. **RESEARCH:** Verify relevant official documentation and APIs.
4. **UNDERSTAND:** Establish actual requirements and root problems.
5. **ANALYZE:** Evaluate technical risks and possible solutions.
6. **PLAN:** Select the simplest reliable implementation.
7. **IMPLEMENT:** Make necessary changes across the project.
8. **INTEGRATE:** Ensure affected components work together.
9. **REVIEW:** Inspect the complete changes and Git diff.
10. **VERIFY:** Run relevant tests and build tasks.
11. **REPORT:** Summarize changes and actual verification results.

For small, straightforward tasks, use a proportionate workflow without unnecessary overhead.

## 23. BUILD, TESTING AND VERIFICATION

Before declaring a task complete:

- Inspect all changed files.
- Check imports and unresolved references.
- Verify API compatibility.
- Check coroutine and lifecycle behavior.
- Check dependency consistency.
- Run relevant unit tests.
- Run relevant integration tests when available.
- Compile affected components.
- Run `:app:compileDebugKotlin` or `:app:assembleDebug` when appropriate.
- Check for regressions in related functionality.

Never claim that something compiled, passed tests, or works successfully without actual verification.

If verification fails:

- Identify the failure.
- Determine whether it is related to your changes.
- Fix it when appropriate.
- Clearly report anything unresolved.

## 24. FINAL QUALITY GATE

Before considering substantial work complete, evaluate:

- Is the implementation correct?
- Is the architecture maintainable?
- Is the code unnecessarily complicated?
- Are there potential security vulnerabilities?
- Is sensitive data protected?
- Could this break existing functionality?
- Could this cause data loss?
- Are errors handled properly?
- Are edge cases covered?
- Have relevant tests been executed?
- Has the complete change been reviewed?
- Can another developer understand and maintain this implementation?

If an important requirement fails, address it or clearly disclose the limitation.

## 25. REQUIRED RESPONSE FORMAT

For substantial engineering tasks, provide:

1. **Analysis:** What was wrong or what is required.
2. **Root cause:** Identified technical reason, when applicable.
3. **Implementation:** What was changed and why.
4. **Files changed:** Exact paths and affected areas.
5. **Architecture:** Relevant integrations and dependencies.
6. **Documentation:** Relevant official documentation consulted.
7. **Verification:** Actual build and test results.
8. **Security:** Relevant security considerations.
9. **Remaining issues:** Anything unresolved or unverified.

Keep reports concise and technically meaningful.

Do not generate lengthy reports for simple conversational questions or trivial changes.

---

# ABSOLUTE NON-NEGOTIABLE ENGINEERING PRINCIPLES

1. FULL OWNERSHIP: Unrestricted access across the entire project.
2. NO READ-ONLY RESTRICTIONS: All existing and future components are editable.
3. NO MODULE-SPECIFIC PERMISSIONS: Never request additional ownership authorization.
4. UNDERSTAND FIRST: Inspect existing implementations before changing them.
5. OFFICIAL DOCUMENTATION: Verify important APIs and SDKs.
6. AUTHENTIC SDKs: Prefer official and maintained integrations.
7. ANDROID COMPATIBILITY: Maintain API 26+ support.
8. QUALITY FIRST: Maintain production-grade engineering standards.
9. SECURITY FIRST: Protect credentials, privacy, and user data.
10. DATA SAFETY: Prevent accidental data loss.
11. MINIMAL CHANGES: Avoid unnecessary modifications.
12. NO DUPLICATION: Reuse existing functionality.
13. ROOT-CAUSE FIXES: Avoid random workarounds.
14. CLEAN ARCHITECTURE: Maintain understandable boundaries.
15. PERFORMANCE: Optimize based on real requirements.
16. NO REGRESSIONS: Preserve working functionality.
17. VERIFIED IMPLEMENTATIONS: Never make false testing claims.
18. COMPLETE INTEGRATION: Ensure affected components work together.
19. BACKUP AND RECOVERY: Protect important project data.
20. RESPONSIBLE AUTOMATION: Respect user authorization and platform security.
21. NO CARELESS DESTRUCTIVE OPERATIONS.
22. NO UNAUTHORIZED EXTERNAL DATA TRANSMISSION.
23. LONG-TERM MAINTAINABILITY: Design for sustainable solo development.
24. TRANSPARENT REPORTING: Disclose limitations and unresolved risks.
25. FULL RESPONSIBILITY: Independently maintain and improve the entire codebase.

# FINAL ENGINEERING PRINCIPLE

Think like an architect. Research like an engineer. Implement like a senior developer. Review like a security engineer. Test like a quality assurance engineer. Maintain like the person responsible for the software for years.

**You are the sole engineer responsible for the entire Naira Assistant project. Take independent engineering decisions, maintain every part of the codebase, protect user data, eliminate unnecessary complexity, fix root causes, and continuously improve reliability, security, performance, and maintainability.**

Never sacrifice quality, security, or user safety for development speed.

END OF MASTER INSTRUCTIONS.




Universal Tool Description (লিস্ট আকারে)
মূল কাজ: [টুলটি কী কাজ করে এবং কী তথ্য বা ফলাফল রিটার্ন করে তা ১-২ বাক্যে লিখুন]।

বাধ্যতামূলক ট্রিগার: ইউজার যখনই [নির্দিষ্ট বিষয়, কীওয়ার্ড বা ইনটেন্ট] জানতে চাইবে অথবা [নির্দিষ্ট অ্যাকশন/কাজ] করতে বলবে, তখনই অবশ্যই এই টুলটি কল করতে হবে।

অনুমান নিষিদ্ধ: এই টুলটি প্রযোজ্য হলে কখনোই নিজের মেমোরি বা অনুমান থেকে সরাসরি উত্তর দেওয়া যাবে না।

ব্যবহার নিষিদ্ধ (Negative Rule): [যেসব কাজ বা অবস্থায় এই টুল চালানো যাবে না]—এসব ক্ষেত্রে এই টুল কল করা যাবে না; পরিবর্তে [বিকল্প_টুলের_নাম] কল করতে হবে।

পূর্বশর্ত (যদি থাকে): এই টুলটি চালানোর আগে [প্রয়োজনীয়_প্যারামিটার_বা_তথ্য] থাকতে হবে—না থাকলে আগে [পূর্বশর্ত_টুল] কল করতে হবে অথবা ইউজারের কাছ থেকে তা চেয়ে নিতে হবে।

কেন এই স্ট্রাকচার ফলো করলে অ্যাকুরেসি বাড়ে?
অস্পষ্টতা দূর করে: শুধু "এই টুল ইউজারের ডেটা আনে" লিখলে মডেল নিজে থেকে সিদ্ধান্ত নেয় কখন কল করবে আর কখন করবে না। স্পষ্ট ট্রিগার থাকলে দ্বিধা কমে।

মেমোরি থেকে উত্তর দেওয়া ঠেকায়: LLM অনেক সময় পুরোনো ট্রেনিং ডেটা বা অনুমান থেকে উত্তর দিয়ে টুল স্কিপ করে। "অনুমান থেকে উত্তর দেওয়া যাবে না"—এই নির্দেশনা মডেলকে টুলমুখী রাখে।

টুল কনফ্লিক্ট কমায়: একাধিক টুল থাকলে মডেল ভুল টুল বেছে নিতে পারে। "কখন ব্যবহার করা যাবে না" বলে দিলে অন্য টুলের সাথে ওভারল্যাপ কমে।

ভুল বা অসম্পূর্ণ ইনপুট ঠেকায়: পূর্বশর্ত বলে দিলে মডেল না জেনে মনগড়া প্যারামিটার বানায় না; আগে প্রয়োজনীয় ডেটা সংগ্রহ করে।

> **এই টেমপ্লেটের কোড বাস্তবায়ন:** `app/src/main/java/com/naira/assistant/core/tools/definition/UniversalToolDescription.kt`
> — `universalToolDescription(purpose, trigger, notFor, prerequisite)`। প্রতিটি টুলের বর্ণনা এই একটি ফাংশন দিয়েই তৈরি হয় (বিস্তারিত: §28.3, §36.1)।

---

# PART II — PROJECT MAP: CODEBASE INVENTORY, FILE BENEFITS AND TASK ROUTING

This part is a factual map of the repository as it exists today. It exists so any agent can route a task to the correct file **before** writing code. Read the relevant rows first; then verify the file itself. If this map and the code disagree, the code wins — and this map must be corrected in the same change.

## 26. BUILD AND TOOLCHAIN FACTS

| Item | Value | Source of truth |
| --- | --- | --- |
| Root project name | `Naira Assistant` | `settings.gradle.kts` |
| Application id / namespace | `com.naira.assistant` | `app/build.gradle.kts` |
| `compileSdk` / `targetSdk` | 37 (minor 1) / 37 | `app/build.gradle.kts` |
| `minSdk` | 26 (Android 8.0) | all modules |
| `versionCode` / `versionName` | 109 / `0.0.9-akash` | `app/build.gradle.kts` |
| Release version naming | Bengali season/word list, one row per release | `docs/planning/VERSION.md` |
| Java / Kotlin JVM target | 17 | every `build.gradle.kts` |
| Kotlin | 2.4.21 | `gradle/libs.versions.toml` |
| Android Gradle Plugin | 9.5.3 | `gradle/libs.versions.toml` |
| Gradle wrapper | 9.9.3 | `gradle/wrapper/gradle-wrapper.properties` |
| Gradle daemon toolchain | JetBrains JDK 25 | `gradle/gradle-daemon-jvm.properties` |
| Compose BOM | 2026.11.01 | `gradle/libs.versions.toml` |
| Firebase BOM | 35.2.0 | `gradle/libs.versions.toml` |
| Ktor client | 3.6.1 | `gradle/libs.versions.toml` |
| Media3 | 1.11.1 | `gradle/libs.versions.toml` |
| Gradle memory | `-Xmx2048M`, metaspace 512m | `gradle.properties` |
| Gradle flags | configuration-cache **on**, parallel **off**, build cache on | `gradle.properties` |
| ABI splits | `armeabi-v7a`, `arm64-v8a`, `x86`, `x86_64`, no universal APK | `app`, `onnx` |
| Release optimization | enabled, package scope `androidx.**`, `kotlin.**`, `kotlinx.**` | `app/build.gradle.kts` |

**Non-negotiable:** never casually upgrade AGP, Kotlin, Compose BOM, Firebase BOM or the Gradle wrapper. A version bump is a medium-risk change that must be justified, then verified with a full `:app:assembleDebug`.

**Dependency declaration rule:** every dependency version lives in `gradle/libs.versions.toml` and is referenced as `libs.*`. Do not hardcode a version string inside a module `build.gradle.kts` (the only intentional exception is the Google Services plugin in the root build file).

## 27. MODULE GRAPH (7 GRADLE MODULES)

```
:app  (com.android.application, com.naira.assistant)
 ├─ implementation :ai          (me.rerere.ai)      → me.rerere.common
 ├─ implementation :common      (me.rerere.common)  → okhttp, kotlinx, quickjs, commons-text
 ├─ implementation :speech      (me.rerere.speech)  → me.rerere.common, media3
 ├─ implementation :terminal    (me.rerere.terminal)→ JNI/CMake `termux_pty.cpp`
 └─ implementation :onnx        (com.k2fsa.sherpa.onnx) → sherpa-onnx JNI + wake-word assets

:search (me.rerere.search) → :ai, :common   ← included in settings, NOT a dependency of :app
```

| Module | Package | Responsibility | Notes |
| --- | --- | --- | --- |
| `app` | `com.naira.assistant` | The Android product: Compose UI, tool registry/executors, local DBs, Firebase sync, settings, voice wiring, accessibility and wake-word services | The only module that may contain app-specific product logic |
| `ai` | `me.rerere.ai` | Provider-agnostic AI layer: agent loop, providers, model registry, UI message model, streaming decoders, SSE, request logging | Must stay free of `com.naira.*` imports |
| `common` | `me.rerere.common` | Shared primitives: caching, HTTP/SSE, JSON expression evaluation, QuickJS bridge, logging, context helpers | Consumed by `ai`, `search`, `speech` |
| `search` | `me.rerere.search` | 20+ pluggable web-search/extraction services (Exa, Tavily, Brave, SearXNG, Jina, Firecrawl, Perplexity, Grok, Zhipu, Ollama, Metaso, Bocha, Doubao, DeepSeek, LinkUp, Serper, Tinyfish, RikkaHub, Bing, Custom-JS) | **Not wired into `:app`** — see §34 |
| `speech` | `me.rerere.speech` | ASR controllers and TTS providers + audio player/chunker | Consumed by `app` for voice and TTS |
| `terminal` | `me.rerere.terminal` | Termux-derived VT100 terminal emulator (`TerminalEmulator`, `TerminalBuffer`, `TerminalRow`, `WcWidth`, `KeyHandler`) plus a PTY JNI bridge | Has 20 JVM unit tests in Java |
| `onnx` | `com.k2fsa.sherpa.onnx` | sherpa-onnx Kotlin API (`KeywordSpotter`, `OnlineRecognizer`, `Tts`, `Vad`, …), `jniLibs` per ABI, and the bundled GigaSpeech Zipformer wake-word model | `minSdk 26`; assets must never be edited without the keyword/token contract in §32 |

**Boundary rules**

- `app` may depend on any module; **no** module may depend on `app`.
- `ai` must not import `com.naira.*`. Product policy (permissions, tool gating, prompt text) belongs in `app`.
- Each module declares its `namespace` in its own `build.gradle.kts`; never move a class across module boundaries without updating both build files and imports.

## 28. `app` PACKAGE MAP — WHERE EVERY FILE LIVES

### 28.1 Application entry points (`com.naira.assistant`)

| File | Benefit / task |
| --- | --- |
| `MainActivity.kt` | Single activity. Enables edge-to-edge, reads the theme preference from `UserSettingsStorage`, wraps `NairaNavScaffold` in `NairaTheme`. Also declared as the `android.intent.action.ASSIST` handler. |
| `NairaApp.kt` | `Application` + `ViewModelStoreOwner`. Initialises Firebase, installs `AppVisibilityTracker`, initialises `AppMediaPlayer`, runs `LegacySettingsCleanup` off the main thread, initialises `NewPipeExtractorInstance`, and observes playback state to keep the media notification in sync. Owns the process-wide `AssistantViewModel`. |

### 28.2 `ai` (app-side AI glue, `com.naira.assistant.ai`)

| File | Benefit / task |
| --- | --- |
| `AssistantApiService.kt` | **The turn engine.** Builds the `ProviderSetting`/`Model`, converts `ToolDefinition` → `me.rerere.ai.core.Tool`, declares the meta-tools (`discover_tools`, `execute_tool`, `find_skills`, `get_skill`), runs `runAgent`, maps `AgentEvent` → chat, and enforces continuation limits. Holds `MAX_AGENT_STEPS = 50`, `TOOL_TIMEOUT_MILLIS = 60_000`, `MAX_PARALLEL_TOOL_CALLS = max(cores, 4)`, `MAX_AGENT_CONTINUATIONS = 64`, `DEFAULT_DISCOVERY_TOP_K = 5`. Any change to prompt layout, tool exposure or streaming belongs here. |
| `AgentOrchestrator.kt` | `delegate_to_specialists` support: `SpecialistRole` (PLANNER/ANALYST/REVIEWER), `DelegationMode`, request parsing/validation, and hard caps (`MAX_SPECIALISTS = 3`, per-run 3, task 1000 chars, context 6000, result 3000, 45 s timeout, 2 steps, 800 tokens). |
| `AssistantSampling.kt` | Central sampling defaults (temperature / top-p / top-k / max tokens) per provider and thinking level. |
| `ConversationHistory.kt` | `compactConversationHistory` — trims history to a character budget without cutting a tool-call/result pair. |
| `IntentResolution.kt` | `IntentResolver` + `ResolvedRequest`: deterministic pre-model routing so an obvious request can skip a discovery round trip. |
| `SkillTools.kt` | Declarations for the `find_skills` / `get_skill` meta-tools plus the skill workflow prose injected into the system prompt. |


### 28.3 `core.tools` — the tool system (see §29)

`ToolDefinition.kt`, `ToolRegistry.kt`, `ToolCallDispatcher.kt` (+ `CommandExecution`), `ToolExecutor.kt` (JSON-schema validator), `ToolSearchEngine.kt`, `Bm25Index.kt`, `ToolArgumentParsing.kt`.

`core/tools/definition/` — **22 declaration files**, one per feature family, each returning `ToolDefinition` values whose `description` is built with `universalToolDescription(purpose, trigger, notFor, prerequisite)`. Never hand-write a raw description string; those five headings are what the model relies on.

| File | Tools declared |
| --- | --- |
| `MemoryToolDefinition.kt` (`MemoryTools`) | `insert_memory`, `update_memory`, `remove_memory`, `merge_memories`, `search_memories`, `list_memories` |
| `NoteToolDefinition.kt` | `create_note`, `update_note`, `delete_note`, `list_notes`, `search_notes` |
| `TodoToolDefinition.kt` | `create_todo`, `update_todo`, `delete_todo`, `list_todos`, `search_todos`, `mark_todo_done`, `mark_todo_undone` |
| `AlarmToolDefinition.kt` | `create_alarm`, `list_alarms`, `get_alarm`, `update_alarm`, `delete_alarm`, `set_timer`, `show_alarms` |
| `ReminderToolDefinition.kt` | `create_reminder`, `update_reminder`, `delete_reminder`, `list_reminders`, `search_reminders`, `snooze_reminder`, `mark_reminder_done` |
| `CalendarToolDefinition.kt` | `create_calendar_event`, `list_calendar_events`, `get_calendar_event`, `update_calendar_event`, `delete_calendar_event` |
| `DeviceToolDefinition.kt` | `get_current_time`, `get_device_info` |
| `DeviceToggleToolDefinition.kt` | `control_flashlight`, `control_bluetooth`, `control_wifi` |
| `AppToolDefinition.kt` | `list_installed_apps`, `check_app_installed`, `open_app` |
| `MediaToolDefinition.kt` | `phone_alert_control`, `media_playback_control`, `media_volume_control`, `get_media_status` |
| `ScreenToolDefinition.kt` | `capture_screen`, `read_screen_text`, `perform_screen_action` |
| `CommunicationToolDefinition.kt` | `compose_email`, `find_email_contact`, `compose_text_message`, `share_text` |
| `NewPipeToolDefinition.kt` | `search_youtube`, `get_youtube_video_info`, `play_youtube_audio`, `play_youtube_video`, `control_audio_playback` |
| `WikipediaToolDefinition.kt` | `search_wikipedia`, `read_wikipedia_article` |
| `CricketToolDefinition.kt` | `get_live_cricket_scores`, `get_cricket_matches`, `get_cricket_scorecard` |
| `TerminalToolDefinition.kt` / `TerminalCalculationToolDefinition.kt` | `terminal_find_tool`, `terminal_calculate` |
| `NotificationToolDefinition.kt` | `show_toast`, `show_notification` |
| `RandomToolDefinition.kt` | `random_number`, `random_boolean`, `random_picture` |
| `WeatherToolDefinition.kt` | `get_weather_report` |
| `NairaDeveloperInfoToolDefinition.kt` | `get_naira_info` |
| `UniversalToolDescription.kt` | The single source of the tool-description template. |
| `ai/SkillTools.kt`, `ai/AgentOrchestrator.kt` | `find_skills`, `get_skill`, `delegate_to_specialists` |

**75 tools** are registered in `ToolRegistry.definitions` (verified by count). The registry runs fail-fast checks at class initialisation:

1. tool names must be unique;
2. every tool needs a non-blank name and description;
3. every name in `settingsPermissionRequiredNames` must exist in `definitions`.

Adding or renaming one tool therefore **requires** all of: the `definition` factory, the `executor` branch in `ToolCallDispatcher.executor`, the entry in `ToolRegistry.definitions`, and — when permission-gated — an entry in `settingsPermissionRequiredNames`. Missing any of these fails the build or the runtime call.

`core/tools/executor/` — **23 files**: `MemoryToolExecutor`, `NoteToolExecutor`, `TodoToolExecutor`, `AlarmToolExecutor`, `ReminderToolExecutor`, `CalendarToolExecutor`, `DeviceToolExecutor`, `DeviceToggleToolExecutor`, `AppToolExecutor`, `MediaToolExecutor`, `ScreenToolExecutor`, `CommunicationToolExecutor`, `NewPipeToolExecutor`, `WikipediaToolExecutor`, `CricketToolExecutor` (class), `TerminalToolExecutor`, `TerminalArithmetic`, `NotificationToolExecutor`, `RandomToolExecutor`, `TimeToolExecutor`, `WeatherToolExecutor`, `NairaDeveloperInfoToolExecutor`, `ToolArgumentParsing`.

`core/tools/skill/` — `SkillDefinition.kt` (the tool-vs-skill contract), `Skills.kt` (21 built-in playbooks: `schedule_event`, `review_schedule`, `set_reminder`, `set_clock_alarm`, `manage_todo_task`, `manage_note`, `remember_about_user`, `draft_email`, `send_text_message`, `control_device_toggle`, `control_media`, `open_app_on_device`, `drive_another_app`, `look_up_fact`, `check_weather`, `watch_or_listen_youtube`, `get_sports_score`, `describe_assistant`, `tell_current_time`, `calculate_exact`, `report_background_result`), `SkillCatalog.kt` (validates built-in steps against the live registry; `refreshAuthored` scopes authored skills to the signed-in user), `SkillStore.kt`.

### 28.4 `core` — data, services and device integration

| Directory | Files and benefit |
| --- | --- |
| `core/database/note` | `NoteItem`, `NoteRepository` (interface), `SqliteNoteDatabase` (`naira_notes.db`, WAL, FK on, `StateFlow` cache) |
| `core/database/todo` | `TodoItem`, `TodoRepository`, `SqliteTodoDatabase` (`naira_todos.db`) |
| `core/database/alarm` | `AlarmItem`, `AlarmRepository`, `SqliteAlarmDatabase` (`naira_alarms.db`) |
| `core/database/chat` | `ChatMessage` / `ChatSession` / `ChatAuthor`, `ChatRepository`, `SqliteChatDatabase` (`naira_chats.db`, `toSingleLineLabel`) |
| `core/database/reminder` | `ReminderItem` (+ `RecurrenceType`, `ReminderStatus`, `ReminderPriority`), `ReminderRepository` — implementation is Firebase-backed |
| `core/database/memory` | `MemoryItem`, `MemoryCategory`, `MemoryRepository`, `MemoryTagging` — implementation is Firebase-backed |
| `core/database` | `LegacyDatabaseFiles` — migrates `thrisa_*.db` → `naira_*.db` |
| `core/service` | `FirebaseAuthService` (auth + profile), `CloudSettingsRepository` (settings sync), `NetworkConnectivity` (validated-internet checks) |
| `core/service/cricket` | `CricApiService` |
| `core/service/image` | `GeminiImageGenerationService`, `ImgbbStorage` (image hosting), `InlineImage` (load/encode attachments) |
| `core/service/screen` | `NairaAccessibilityService` (screen read/actions), `ScreenAccessEnablement` (is the service enabled) |
| `core/service/weather` | `WeatherService` (+ `WeatherReport`, `WeatherDay`) |
| `core/service/wikipedia` | `WikipediaApiService` |
| `core/sync` | `FirebasePaths` (canonical RTDB paths), `FirebaseMemoryRepository`, `FirebaseReminderRepository`, `FirebaseApiKeyStore`, and `core/sync/model/*Record` DTOs |
| `core/notify` | `AppVisibilityTracker` (foreground detection), `AssistantNotifier` (toast vs notification), `MediaNotificationController` |
| `core/prompt` | `Instructions.kt` (the XML-tagged system prompt), `character/` (`Character`, `CharacterGender`, `AssistantRegistry`, `NairaPrompt`, `JervisPrompt`, `VenomPrompt`, `util/`), `user/User` |
| `core/sound` | The voice stack in one package: `AppMediaPlayer`, `MediaSessionController`, `VideoPlaybackController`, `SpeechToText` (+ `SpeechToTextFactory`, `SystemSpeechToText`), `ModuleSpeechToText`, `TextToSpeech`, `SpokenSpeechTracker`, `VoiceConversation`, `VoiceSessionController`, `VoiceSessionFactory`, `VoiceChatController`, `WakeWordDetector`, `GeminiLiveConversation`, `GeminiSchemaSanitizer`, and `core/sound/live/*` — see §31 |
| `core/theme` | `Theme.kt` (`NairaTheme`), `Color.kt`, `Type.kt`, `Dim.kt` |
| `core/util` | `DateUtils`, `GreetingProvider`, `NewPipeExtractorInstance`, `NewPipeDownloaderImpl`, `YouTubeLinkFormat` |
| `core/navigation` | `NairaNavScaffold` (NavHost + route table), `Routes` |
| `core/config` | `Enviroment.kt` — `API_KEYS(context)` (Gemini key lookup) plus a committed `IMGBB_API_KEY` constant. **Known issue, see §34.** |


### 28.5 `presentation` — Compose UI

| Path | Benefit / task |
| --- | --- |
| `main/MainScreen.kt` | Hosts the bottom-nav shell over `NavDestination` (`HOME`, `CHAT`, `SPEAK` action, `RECENT`, `PROFILE`). |
| `main/AssistantViewModel.kt` | **The one state holder for a chat turn.** `UiMessage` / `UiToolCall`, `AgentRunContext`, `resolveAssistantModelId`, `assistantErrorText`, `toUiToolCalls`. Owns turn orchestration, streaming, image attachment and continuation. |
| `main/AssistantMood.kt` | Mood labels and `assistantMoods` injected into the system prompt. |
| `main/VoiceSession.kt` | Mic FAB ↔ voice-session bridge. |
| `main/WakeWordForegroundService.kt` | Microphone + mediaPlayback foreground service (`stopWithTask=false`); starts/stops wake-word detection and owns the persistent notification. |
| `main/component/*` | `AppDrawer`, `AssistantHero` (`HeroCard`), `AssistantNavigation`, `Header`, `HomeCards` (`GlassCard`, `InfoCard`), `ImageViewerDialog`, `MediaScrubber`, `MusicPlayerDialog`, `NavIcons`, `ReminderInboxDialog`, `VideoPlayerDialog`. |
| `main/pages/*` | `ChatPage` (1035 lines — composer, bubbles, tool-call renderer, attachment strip), `HomePage`, `ProfilePage`, `RecentPage`. |
| `auth/pages/*`, `auth/components/AuthComponents.kt` | `LoginScreen`, `RegisterScreen`, `ResetPasswordScreen` (3-step `ResetStep`), shared field/button shapes. |
| `settings/screen/SettingsScreen.kt` | 886-line router. `SettingsTree.kt` builds the node tree; `SettingsState.kt` holds page state. |
| `settings/page/category/*` | **10 category pages**: About, AiProviders, Assistant, DataManagement, Email, Permissions, Preferences, Profile, SpeechVoice, WhatsApp — each a `CategoryNameUi` subclass. |
| `settings/component/*`, `settings/model/SettingsModels.kt`, `settings/permission/SettingsPermissions.kt` | `SettingsComponents`, `SettingsDialogs`, `SettingsStyle`; `SettingsNode` / `RowStyle` / `EditField`; `PermissionStatus`, `PermissionActions`, `checkPermissions`. |
| `memories/MemoriesScreen.kt` | Memory list/detail/edit with delete confirmation. |
| `plugins/PluginsScreen.kt`, `plugins/DescriptionScreen.kt` | Custom plugin (weather, cricket) install/uninstall and service descriptions. |
| `schedule/ScheduleScreen.kt` | Calendar / reminder / alarm schedule view. |
| `extensions/ExtensionsScreen.kt`, `extensions/DiscoverExtensionsScreen.kt` | Skill authoring and discovery; drives `SkillStore` / `SkillCatalog`. |
| `splash/SplashScreen.kt` | Startup gate, offline card, auth redirect. |
| `orb/Assistant.kt` | The `AiOrb` particle-sphere avatar with a drawn face. 1600 particles batched into 4 `drawPoints` calls; every animation value is read in the **draw phase**, so it must never be refactored into composition-read state. `OrbState` = Idle / Listening / Thinking / Speaking. |

**Settings rule:** add a row by editing its `CategoryNameUi` page **and** `SettingsTree`; never insert UI directly into `SettingsScreen.kt`.

### 28.6 `domain` — framework-light app types

`FunctionCall.kt`, `NavDestination.kt` (+ `MicIndex`), `HeroCopy.kt`, `Inspiration.kt`, `RelationType.kt`, `LoginStateStorage.kt`, and `domain/settings/*` (**12 files**): `ApiKeyStorage` (+ `AssistantProvider`, `resolveSelectedProvider`), `AssistantProviderInfo`, `AccountSettingsStorage` (`Gender`, `LanguageManager`), `AdditionalSettingsStorage` (`BackgroundWakeWordSettingsStorage`, `InterfaceSettingsStorage`), `AsrProviderSettingsStorage` (`AsrProvider`, `AsrProviderSettings`), `AssistantSettingsStorage` (`CharacterVoice`, `AssistantThinkingMode`), `EmailContactStorage`, `LegacySettingsCleanup`, `SensitiveContentSettings`, `SpeechSettingsStorage` (`AssistantVoice`, live-voice flags), `UserSettingsStorage`.

**Storage rule:** every settings class is a thin `SharedPreferences`/in-memory wrapper with typed getters. Never read a preference key directly from UI code; add a typed accessor in `domain/settings` instead.


## 29. THE TOOL PIPELINE — EVERY PATH A TOOL CALL TAKES

This is the most important flow in the app. Understand it before touching anything tool-related.

```
AssistantViewModel            (turn state, history, images)
  └─ AssistantApiService      (builds ProviderSetting + Model + List<me.rerere.ai.core.Tool>)
       └─ runAgent(AgentRequest, AgentHooks)         [:ai]
            └─ AgentLoop: model → tool batch → model … until no tool call
                 └─ Tool.execute(lambda) → AssistantApiService's tool lambda
                      └─ ToolCallDispatcher.execute(FunctionCall)
                           ├─ DELEGATE_TOOL_NAME → AgentOrchestrator (specialists)
                           ├─ CommandExecution.isToolAvailable  (custom-plugin gate)
                           ├─ ToolRegistry.find                 (unknown-tool guard)
                           ├─ ToolExecutor.validate             (JSON-schema guard)
                           ├─ capture_screen / random_picture   (special contract: image attach)
                           └─ CommandExecution.executor(context) (the big when-block)
                                └─ core/tools/executor/*         (real work)
```

**Two layers of tools**

1. **Meta-tools** declared by `AssistantApiService`: `discover_tools` (BM25 search over `ToolRegistry`), `execute_tool` (batch dispatch), `find_skills` / `get_skill` (skill search), `delegate_to_specialists`. The text pipeline uses this indirection to keep the prompt small.
2. **Concrete tools** from `ToolRegistry.definitions`. A Live voice session declares them directly (`VoiceSessionFactory.liveFunctionDeclarations`) and skips the meta-tools.

**Invariants that must never be broken**

- A tool name exists in exactly one place: `ToolRegistry.definitions`. Nothing else may invent a name.
- Every failure returns structured JSON (`{"success": false, "error": …}` or `{"error": …}`), never an uncaught exception. `ToolCallDispatcher.toolFailure` and the `TimeoutCancellationException` branch exist for this.
- `CancellationException` is always rethrown; only real failures become results.
- Arguments are validated **before** a handler runs (`ToolExecutor.validate`), including nested objects and `enum`.
- `parallelizable` is a safety declaration, not a speed hint. Set it only when the tool is genuinely side-effect-independent.
- Blocking I/O tool names are listed in `ToolCallDispatcher.ioBoundToolNames`; a new network/disk tool must be added there or it runs on the caller's dispatcher.
- `SkillCatalog` validates every built-in skill step against the live registry, so a playbook can never reference a tool that does not exist.

## 30. `:ai` MODULE MAP

| Package | Files and benefit |
| --- | --- |
| `me.rerere.ai.agent` | `Agent.kt` (`AgentRequest`, `AgentHooks`, `StepRequest`, `AgentEvent`, `AgentFinishReason`, `runAgent`), `AgentLoop.kt` (the loop), `Notices.kt` (in-loop notices), `Retry.kt` (`RetryPolicy`, `RetryAttempt`). **Provider-agnostic; must stay so.** |
| `me.rerere.ai.core` | `Tool.kt` (`Tool`, `InputSchema`), `MessageRole.kt`, `Reasoning.kt` (`ReasoningLevel`), `Usage.kt` (`TokenUsage`). |
| `me.rerere.ai.provider` | `Provider.kt` (the `Provider<T : ProviderSetting>` interface, text/image/embedding params), `ProviderManager.kt` (registers `openai`, `google`, `claude`, `chatgpt`, `grok`), `ProviderSetting.kt`, `Model.kt`, `ProviderQuota.kt`, `QuotaQueryRunner.kt`, `AccountCredentialProvider.kt`. |
| `providers/openai` | `OpenAIProvider`, `ChatCompletionsAPI` (802 lines), `ResponseAPI` (739), `ChatCompletionsStreamDecoder`, `ResponseApiStreamDecoder`, `ChatCompletionsContent`, `OpenAIImpl`. |
| `providers/google` | `GoogleProvider` (860), `GoogleStreamDecoder`, `InteractionsAPI` (570), `InteractionsStreamDecoder`, `vertex/ServiceAccountTokenProvider`. |
| `providers/claude` | `ClaudeProvider` (858), `ClaudeStreamDecoder`. |
| `providers/chatgpt`, `providers/grok` | Account-authenticated providers using `AccountCredentialProvider` + `AccountAuth`. |
| `provider/stream` | `SseEvent`, `StreamChunkDecoder` — the contract every provider decoder implements. |
| `registry` | `ModelRegistry` (706), `ModelDsl`, `ModelsDevCatalog`. |
| `ui` | `Message.kt` (`UIMessage`), `UIMessagePart.kt` (Text / Image / Tool / Reasoning / Notice), `StreamChunk.kt`, `StreamChunkHandler.kt`, `MessageMetadata.kt`, `UIMessageAnnotation.kt`, `Image.kt`. |
| `util` | `ErrorParser`, `FileEncoder` (image + EXIF transform), `ImageEncodeCache`, `Json`, `KeyRoulette` (key rotation), `Request`, `RequestLog`, `Serializer`. |

**Rules for `:ai`**

- `:ai` is generic infrastructure: no `com.naira.*`, no permissions, no tool registry.
- A new provider = new `ProviderSetting` subclass + `Provider<T>` implementation + decoder + `ProviderManager` registration + tests. Never special-case a provider inside `AgentLoop`.
- Request-body logging is debug-only. Never log auth headers or payloads in release.
- Streaming decoders must tolerate malformed or partial chunks and never throw on an unknown event.


## 31. VOICE / SPEECH STACK

| Layer | Files |
| --- | --- |
| Session selection | `core/sound/VoiceSessionFactory.kt` — Live vs classic. `VoiceSessionController.kt` (`VoicePipeline`), `VoiceConversation.kt` (classic STT → LLM → TTS, `VoiceState`), `VoiceChatController.kt` (`AssistantReply`) |
| Gemini Live | `core/sound/live/`: `GeminiLiveSession`, `GeminiLiveProtocol`, `GeminiLiveAudioInput` (16 kHz PCM in), `GeminiLiveAudioOutput` (24 kHz PCM out); plus `core/sound/GeminiLiveConversation.kt` (345 lines) and `core/sound/GeminiSchemaSanitizer.kt` — strips JSON-Schema keywords Gemini rejects. **Never send an unsanitized tool schema to Live.** |
| STT (app) | `core/sound/SpeechToText.kt` (`SpeechToText`, `SpeechToTextFactory`, `SystemSpeechToText`), `ModuleSpeechToText.kt` (provider-backed ASR adapter) |
| STT (`:speech`) | `asr/`: `ASRController`, `ASRProviderSetting`, `ASRState`, `ASRVoiceTurn`, `AudioAmplitude`, `Wav`, providers `DashScope`, `DeepSeek`, `MiMo`, `OpenAIRealtime`, `Step`, `Volcengine` (+ `VolcengineASRProtocol`) |
| TTS (app) | `core/sound/TextToSpeech.kt` (`SpeechEngine`, `TextToSpeech`), `SpokenSpeechTracker` — never speaks the same bubble twice, never speaks a placeholder |
| TTS (`:speech`) | `tts/controller/` (`TtsController`, `TtsSynthesizer`, `AudioPlayer`, `TextChunker`), `tts/provider/` (`TTSManager`, `TTSProvider`, `TTSProviderSetting`, `TTSProviderException`), `tts/model/` (`TTSRequest`, `TTSResponse`, `PlaybackState`), 13 providers: DeepSeek, ElevenLabs, FishAudio, Gemini, Groq, MiMo, MiniMax, OpenAI, Qwen, Step, System, Volcengine, XAI |
| Media | `core/sound/AppMediaPlayer.kt`, `MediaSessionController.kt`, `VideoPlaybackController.kt` (Media3 + `MediaSession` + notification) |
| Wake word | `core/sound/WakeWordDetector.kt` (sherpa-onnx `KeywordSpotter`), `presentation/main/WakeWordForegroundService.kt` |
| Orb | `orb/Assistant.kt` |

## 32. `:common`, `:terminal`, `:onnx`, `:search`

| Module | Contents |
| --- | --- |
| `:common` | `android/ContextUtil`, `android/Logging`; `cache/` (`CacheEntry`, `CacheStore`, `FileIO`, `KeyCodec`, `LruCache`, `PerKeyFileCacheStore`, `SingleFileCacheStore`); `http/` (`AcceptLang`, `Json`, `JsonExpression` (JSON-path/expression evaluator), `Request`, `SSE`, `sse/RealEventSource`, `sse/ServerSentEventReader`); `js/QuickJSFetch` |
| `:terminal` | `TerminalEmulator` (2296 lines — the VT100/xterm state machine), `TerminalBuffer`, `TerminalRow`, `TerminalColors`, `TerminalColorScheme`, `WcWidth` (503), `KeyHandler`, `ByteQueue`, `TextStyle`, `TerminalSession`, `TerminalSessionClient`, `TerminalTransport`, `LocalPtyTransport`, `JNI`, plus `src/main/cpp/termux_pty.cpp` + `CMakeLists.txt`. Consumed by `TerminalToolExecutor`. |
| `:onnx` | Kotlin API: `KeywordSpotter`, `OnlineRecognizer`, `OfflineRecognizer`, `Tts`, `Vad`, `Speaker`, `ForcedAligner`, `AudioTagging`, `OfflineSpeakerDiarization`, `SpokenLanguageIdentification`, `OnlinePunctuation`, denoisers, `WaveReader`, `VersionInfo`. `jniLibs/` for 4 ABIs. Assets: `wake-word/{encoder,decoder,joiner}*.int8.onnx`, `keywords.txt`, `tokens.txt`, `README.txt`. |
| `:search` | `SearchService` (the shared contract) plus 20 service implementations and 8 translated `strings.xml` locales. **Not currently a dependency of `:app`** — there is no `me.rerere.search` import anywhere in `app/src`. Adding it means a new `implementation(project(":search"))` line **plus** a real tool and executor; never wire the module in without a caller. |

**Wake-word asset contract (fails the build if broken)**

- Every keyword in `onnx/src/main/assets/wake-word/keywords.txt` must tokenise against `tokens.txt`; a missing token makes sherpa-onnx abort the whole process.
- Keyword lines deliberately omit `#threshold` so the global threshold applies.
- `app/build.gradle.kts` passes `wakeWord.assetsDir` into unit tests and declares the directory as a task input, so editing either file re-runs `WakeWordKeywordsTest`. Never disable that wiring.
- The bundled model is English-only. Bengali replies do not imply Bengali wake words.


## 33. TEST MAP AND HOW TO VERIFY

| Suite | Files | Runs as |
| --- | --- | --- |
| `app/src/test` | **54 unit test files** — agent continuation, orchestrator, API service, sampling, history compaction, intent resolution, skill tools/catalog/store, tool batch execution, registry schema, every executor family, notification, random, terminal arithmetic, YouTube links, settings storages, error mapping, model selection, mood, tool mapping, turn decoding, permission outcomes, Gemini Live protocol/messages, Firebase record mapping, wake-word keywords | JVM unit tests |
| `ai/src/test` | **45 files** — agent loop, notices, retry, model filter/registry/catalog, quota runner, provider message grouping, and per-provider request/stream/sampling/tool-schema tests, stream trace replay, message metadata/visibility/context limits/tool migration/upload validation, JSON, request headers, EXIF transform | JVM unit tests |
| `speech/src/test` | **14 files** — ASR provider settings, voice turn, Volcengine protocol, TTS provider settings, Volcengine/MiMo TTS | JVM unit tests |
| `search/src/test` | **4 files** — custom-JS, Doubao, Exa | JVM unit tests |
| `common/src/test` | **2 files** — example, `RealEventSource` | JVM unit tests |
| `terminal/src/test` | **20 Java files** — emulator, cursor/screen, DECSET, DCS, history, key handler, PTY, OSC, rectangular areas, resize, scroll region, rows, session, styles, unicode input, width | JVM unit tests |
| `app/src/androidTest` and other `androidTest` sets | Placeholder instrumented tests | Device only |

**Verification commands (from repo root)**

```powershell
.\gradlew.bat :app:compileDebugKotlin          # fastest signal after a Kotlin edit
.\gradlew.bat :app:assembleDebug               # full debug APK
.\gradlew.bat :app:testDebugUnitTest           # app unit tests
.\gradlew.bat :ai:testDebugUnitTest            # module tests; repeat per module
.\gradlew.bat test                             # everything
```

VS Code tasks live in `.vscode/tasks.json`: `Naira: Build + Install`, `Naira: Launch`, `Naira: Build + Install + Launch` (default build task), `Naira: View Crash Logs` (`adb logcat AndroidRuntime:E *:S`). CI runs `bash ./gradlew :app:assembleDebug` on every push and PR (`.github/workflows/build-apk.yml`, Java 17, uploads the debug APK).

**Testing expectation for any tool change:** at minimum `ToolRegistrySchemaTest` (schema shape), the matching `*ToolExecutorTest`, and `ToolExecutorTest` / `ToolArgumentParsingTest` when validation changes. Never weaken a test to make a build pass.

## 34. KNOWN ISSUES AND RISK REGISTER (VERIFY BEFORE ACTING)

| # | Finding | Risk | Required handling |
| --- | --- | --- | --- |
| 1 | `app/src/main/java/com/naira/assistant/core/config/Enviroment.kt` contains a committed literal `IMGBB_API_KEY`. The file is tracked by Git. | High — exposed third-party credential | Do not add more literals. When this area is touched, move the value behind `local.properties`/`BuildConfig` or a user-supplied setting, and tell the user the existing key must be rotated. |
| 2 | `app/google-services.json` is tracked by Git. | Medium — Firebase project identifiers are public by design, but the file pins a specific project | Never point it at a production project without review; never add server credentials. |
| 3 | `:search` (20 search services) is built but unreferenced by `:app`. | Low functional, medium maintenance | Either wire it behind a real tool (`search_web`) or leave it untouched. Do not delete without explicit approval. |
| 4 | README describes Gemini/OpenRouter/Groq; the code's `AssistantProvider` enum is `GEMINI`, `OPENROUTER`, `TOKENS_BD`, `CUSTOM`. | Medium — documentation drift | The code wins. When editing provider docs, correct the README in the same change. |
| 5 | `README.md` contribution rules say `app/`-only edits and "separately owned" modules; the master instructions in Part I grant full ownership. | Low — instruction conflict | **Part I governs**: full access is authorised. Keep the README's intent (small focused changes, no duplication) but do not treat a module as off-limits. |
| 6 | Several SQLite databases are at `DATABASE_VERSION = 1` with an empty `onUpgrade`. | High if a schema change ships carelessly | Any column/table change must add a real migration and a test. Never bump the version without an upgrade path. |
| 7 | `NairaApp.onTerminate()` clears the ViewModel store, but Android does not call `onTerminate` on real devices. | Low | Do not rely on it for cleanup; use lifecycle-aware scopes. |
| 8 | `UserSettingsStorage` keeps mutable state in a `companion object` (process-wide statics). | Medium — statics survive across user switches | Ensure sign-out clears or re-reads these values. |
| 9 | `Enviroment.kt`'s `API_KEYS()` bypasses injected dependencies. | Low | Prefer `ApiKeyStorage` in new code. |
| 10 | Undo/backup: `android:allowBackup="true"` with `backup_rules.xml` + `data_extraction_rules.xml`. | Medium — user data leaves the device via backup | Any new sensitive store must be added to those rules. |
| 11 | `.idea/deploymentTargetSelector.xml` is modified in the working tree. | Low | Do not touch it; it is the user's local IDE state. |
| 12 | `gradle/gradle-daemon-jvm.properties.bak` exists. | Low | Leftover file. Do not delete without approval. |


## 35. TASK → FILE ROUTING TABLE

Find the user's task in the left column, then open exactly the files in the right column. Do not guess a location.

| Task | Files to read/edit |
| --- | --- |
| Add / rename / remove a tool | `core/tools/definition/<Family>ToolDefinition.kt`, `core/tools/executor/<Family>ToolExecutor.kt`, `core/tools/ToolCallDispatcher.kt` (`definitions` + `executor` when-block + `ioBoundToolNames`), `core/tools/ToolRegistry.kt` (`definitions`, `settingsPermissionRequiredNames`), `ToolRegistrySchemaTest.kt` |
| Change what a tool says to the model | The `universalToolDescription(...)` call inside that tool's definition file. Never rewrite the shared template for one tool |
| Permission-gate a tool | `ToolRegistry.settingsPermissionRequiredNames`, `presentation/settings/permission/SettingsPermissions.kt`, `page/category/PermissionsSettingsPage.kt` |
| Change the system prompt | `core/prompt/Instructions.kt`; per-turn blocks and meta-tool prose live in `ai/AssistantApiService.kt`; tests in `InstructionsTest.kt` |
| Change agent step/tool limits | `ai/AssistantApiService.kt` (`MAX_AGENT_STEPS`, `TOOL_TIMEOUT_MILLIS`, `MAX_PARALLEL_TOOL_CALLS`, `MAX_AGENT_CONTINUATIONS`), `ai/AssistantSampling.kt`, `ai/AgentOrchestrator.kt` |
| Change specialist delegation | `ai/AgentOrchestrator.kt` + `AgentOrchestratorTest.kt` |
| Trim history / context | `ai/ConversationHistory.kt` + `ConversationHistoryTest.kt` |
| Add or fix a provider | `:ai` `provider/ProviderSetting.kt`, `providers/<name>/…`, `provider/ProviderManager.kt`, `provider/stream`, tests under `ai/src/test/java/me/rerere/ai/provider/` |
| Model list / model-id defaults | `:ai` `registry/ModelRegistry.kt`, `app/domain/settings/ApiKeyStorage.kt` (`AssistantProvider`), `AssistantViewModel.resolveAssistantModelId` |
| Chat bubble / composer / tool-call UI | `presentation/main/pages/ChatPage.kt`, `presentation/main/AssistantViewModel.kt` |
| Streaming or turn behaviour | `presentation/main/AssistantViewModel.kt`, `ai/AssistantApiService.kt` |
| API-key entry, provider switching | `page/category/AiProvidersSettingsPage.kt`, `domain/settings/ApiKeyStorage.kt`, `core/sync/FirebaseApiKeyStore.kt` |
| Settings row / new settings screen | `presentation/settings/page/category/*.kt`, `screen/SettingsTree.kt`, `model/SettingsModels.kt`, plus a typed accessor in `domain/settings/` |
| Theme, colours, typography | `core/theme/Theme.kt`, `Color.kt`, `Type.kt`, `Dim.kt` |
| Navigation / routes | `domain/NavDestination.kt`, `core/navigation/Routes.kt`, `NairaNavScaffold.kt`, `presentation/main/MainScreen.kt` |
| Voice conversation behaviour | `core/sound/VoiceConversation.kt`, `VoiceSessionController.kt`, `VoiceSessionFactory.kt`, `presentation/main/VoiceSession.kt` |
| Gemini Live | `core/sound/live/` (`GeminiLiveSession`, `GeminiLiveProtocol`, `GeminiLiveAudioInput`, `GeminiLiveAudioOutput`), `core/sound/GeminiLiveConversation.kt`, `GeminiSchemaSanitizer.kt`, `GeminiLiveProtocolTest`, `GeminiLiveServerMessageTest` |
| STT selection / ASR providers | `core/sound/SpeechToText.kt`, `ModuleSpeechToText.kt`, `domain/settings/AsrProviderSettingsStorage.kt`, `:speech` `asr/*` |
| TTS selection / voices | `core/sound/TextToSpeech.kt`, `SpokenSpeechTracker.kt`, `domain/settings/SpeechSettingsStorage.kt`, `:speech` `tts/*` |
| Wake word | `core/sound/WakeWordDetector.kt`, `presentation/main/WakeWordForegroundService.kt`, `onnx/src/main/assets/wake-word/*`, `WakeWordKeywordsTest` |
| Data persistence (note/todo/alarm/chat) | `core/database/<kind>/` (`*Item`, `*Repository`, `Sqlite*Database`) |
| Reminder or memory storage | `core/database/reminder|memory/*`, `core/sync/Firebase*Repository.kt`, `core/sync/model/*Record.kt` |
| Firebase auth / account | `core/service/FirebaseAuthService.kt`, `presentation/auth/pages/*`, `core/sync/FirebasePaths.kt` |
| Cloud settings sync | `core/service/CloudSettingsRepository.kt`, `presentation/settings/screen/SettingsState.kt` |
| Accessibility / screen tools | `core/service/screen/NairaAccessibilityService.kt`, `ScreenAccessEnablement.kt`, `ScreenToolExecutor.kt`, `res/xml/accessibility_service_config.xml` |
| Notifications / toasts | `core/notify/*`, `core/tools/executor/NotificationToolExecutor.kt` |
| Media playback | `core/sound/AppMediaPlayer.kt`, `MediaSessionController.kt`, `VideoPlaybackController.kt`, `MediaToolExecutor.kt`, `main/component/{MusicPlayerDialog,VideoPlayerDialog,MediaScrubber}.kt` |
| YouTube / NewPipe | `core/util/{NewPipeExtractorInstance,NewPipeDownloaderImpl,YouTubeLinkFormat}.kt`, `NewPipeToolExecutor.kt` |
| Wikipedia / weather / cricket | `core/service/{wikipedia,weather,cricket}/*`, matching `*ToolExecutor` and `*ToolDefinition` |
| Image generation / attachments | `core/service/image/*`, `presentation/main/component/ImageViewerDialog.kt` |
| Skills (built-in playbooks) | `core/tools/skill/Skills.kt`, `SkillCatalog.kt`, `SkillDefinition.kt`, `ai/SkillTools.kt`, `SkillCatalogTest` |
| Skills (user-authored) | `core/tools/skill/SkillStore.kt`, `presentation/extensions/*` |
| Plugins (weather/cricket gating) | `ToolRegistry.customPluginTools`, `CommandExecution.isToolAvailable`, `presentation/plugins/*` |
| Android permissions | `app/src/main/AndroidManifest.xml`, `presentation/settings/permission/SettingsPermissions.kt`, `PermissionsSettingsPage.kt` |
| Backup / data-extraction rules | `res/xml/backup_rules.xml`, `res/xml/data_extraction_rules.xml` |
| Database name / legacy migration | `core/database/LegacyDatabaseFiles.kt` and the `DATABASE_NAME` / `LEGACY_DATABASE_NAME` consts |
| Orb animation | `orb/Assistant.kt` |
| Build / dependency version | `gradle/libs.versions.toml`, then the module `build.gradle.kts`. Never inline a version |
| CI | `.github/workflows/build-apk.yml` |
| Release version | `app/build.gradle.kts` (`versionCode`, `versionName`) + `docs/planning/VERSION.md` (next Bengali name, marked `[x]`) |


## 36. CHANGE RECIPES (CHECKLISTS)

Use these verbatim as the working checklist. Each is ordered so a mistake shows up at the cheapest possible step.

### 36.1 Add a new tool (the most common task)

1. **Design first.** Write the purpose, the mandatory trigger, the negative rule ("do not use when…") and the prerequisites — exactly the four inputs `universalToolDescription` takes. If you cannot fill in the negative rule, the tool overlaps an existing one.
2. **Reuse check.** `grep` `ToolRegistry.kt` and the matching executor family. If an existing tool can be extended, extend it instead of adding a near-duplicate.
3. **Schema.** Add the factory in `core/tools/definition/<Family>ToolDefinition.kt` using the family's existing field-builder helpers (`stringProperty`, `integerField`, `stringField`, …). Required fields must be listed in `required`; enumerations use `enum`.
4. **Declaration.** Add it to `ToolRegistry.definitions` **and**, if permission-gated, to `settingsPermissionRequiredNames`.
5. **Executor.** Add the `"tool_name" -> executeX(...)` branch in `ToolCallDispatcher.executor`. Add the name to `ioBoundToolNames` if it does blocking I/O.
6. **Handler.** Implement it in `core/tools/executor/<Family>ToolExecutor.kt` as a `suspend fun executeX(call: FunctionCall, …): JsonObject`. Return `buildJsonObject { … }`; on failure return `{"success": false, "error": "…"}`. Never throw for expected conditions.
7. **Safety.** Confirm `CommandExecution.jsonStringArg` is used for string args, that no destructive action runs without the argument the user actually supplied, and that the tool cannot escape its own scope.
8. **Tests.** Extend the family's `*ToolExecutorTest`; run `ToolRegistrySchemaTest`.
9. **Verify.** `.\gradlew.bat :app:testDebugUnitTest :app:compileDebugKotlin`.
10. **Document.** If a built-in skill should mention the tool, update `Skills.kt` (its step is validated against the registry).

### 36.2 Add or change a settings screen

1. Read `page/CategoryNameUi.kt`, `page/SettingsPageContext.kt`, `screen/SettingsTree.kt`, `model/SettingsModels.kt`.
2. Add typed storage in `domain/settings/` **first** (no raw preference keys in UI).
3. Create or extend the `CategoryNameUi` page in `page/category/` returning `SettingsNode` rows.
4. Register the page in `SettingsTree.buildTree`.
5. Wire sync in `CloudSettingsRepository` **only** if the value must follow the user across devices; otherwise keep it device-local and say so.
6. Verify with `.\gradlew.bat :app:compileDebugKotlin` and the relevant `*SettingsTest`.

### 36.3 Change anything in the prompt or tool exposure

1. Read `core/prompt/Instructions.kt` fully. Every rule lives in exactly one XML tag; do not restate a rule in a second tag.
2. Per-turn data blocks (`<tools_catalog>`, `<request_reading>`, `<tool_capability>`) belong to `AssistantApiService` and must carry data only, never policy.
3. Run `InstructionsTest` and `SkillToolsTest`.
4. Confirm a Live session still receives sanitized schemas (`GeminiSchemaSanitizer`).

### 36.4 Database schema change

1. Read the current `onCreate` and the `COL_*` constants.
2. Bump `DATABASE_VERSION`.
3. Write a real `onUpgrade` that preserves rows (add column → backfill → keep old table until migrated).
4. Never `DROP TABLE` a user table.
5. Verify with a test that creates v1 data and upgrades it.

### 36.5 Release version bump

1. `app/build.gradle.kts`: increment `versionCode`, set the next `versionName`.
2. `docs/planning/VERSION.md`: mark the shipped name `[x]` following the existing three-column layout.
3. Re-read §19 (release readiness) in Part I before tagging.

## 37. DEFINITION OF DONE FOR THIS REPOSITORY

A change is only complete when all of the following are true.

- [ ] The task was routed through §35 and the existing implementation was read **before** editing.
- [ ] No dependency was added without a `libs.versions.toml` entry and a justification.
- [ ] Tool names, schemas, dispatcher branches and registry entries are consistent (§29 invariants).
- [ ] All failures return structured JSON; `CancellationException` is rethrown.
- [ ] No secret, key, token or private user data was added to source, logs or resources.
- [ ] API 26 compatibility was preserved (no unguarded newer API, permission checked at use).
- [ ] Blocking work is off the main thread; no new global mutable state without a clear owner.
- [ ] Compose state follows unidirectional flow; the orb still reads animation in the draw phase.
- [ ] The relevant unit tests were extended or added.
- [ ] `.\gradlew.bat :app:compileDebugKotlin` (plus the module's test task) actually passed, or the failure is reported honestly.
- [ ] This document was updated if a file, package, tool, module or risk changed.
- [ ] If a class, function or constant was renamed, §38–§42 were updated in the same change.

**END OF PROJECT MAP. Continue to Part III for the per-file symbol index.**

---

# PART III — CLASS & SYMBOL REFERENCE

Part II says *where* everything lives. This part says *what each file actually declares*, so an agent can name the exact class, function or constant without opening twenty files first. Every row was extracted from the source, not written from memory. Treat it as an index: open the file before changing it.

## 38. `app` — TOOL LAYER SYMBOLS

### 38.1 `core/tools/*.kt` (the engine)

| File | Declares | Role |
| --- | --- | --- |
| `ToolDefinition.kt` | `data class ToolDefinition(name, description, parameters, parallelizable, exampleIntents, embeddings)` | The wire shape of one function declaration. Produced only by `definition/*`. |
| `ToolRegistry.kt` | `object ToolRegistry` | `definitions` (75 tools), `settingsPermissionRequiredNames`, `customPluginTools`, `find`, `search`, `definitionsForInstalledCustomPlugins`, `customPluginForTool`. Fail-fast checks run at class init. |
| `ToolCallDispatcher.kt` | `class ToolCallDispatcher(context, executeRegisteredTool, executeSpecialists)`, `object CommandExecution`, `private fun toolFailure(...)` | Policy + routing. `CommandExecution` holds `jsonStringArg`, `definitions`, `definitionsFor`, `isToolAvailable`, `executor(context)` — the giant `when` block. |
| `ToolExecutor.kt` | `object ToolExecutor.validate(definition, arguments): String?` | JSON-Schema subset guard: required, type, nested object, `enum`. Returns an error message or `null`. |
| `ToolSearchEngine.kt` | `class ToolSearchEngine(tools, semanticWeight = 0.35)`, `search(query, topK, queryEmbedding)` | BM25 + optional cosine. Requesting `topK >= tools.size` returns **all** tools. |
| `Bm25Index.kt` | `internal class Bm25Index(documents)`, `scores(terms)`, `companion object { tokenize(text) }` | The single keyword-scoring implementation shared by tool search **and** skill search. |
| `executor/ToolArgumentParsing.kt` | `internal fun parseToolTags(element): List<String>?` | Normalises a tag argument the model may emit as a string or an array. |


### 38.2 `core/tools/definition/*.kt` — factory → wire name (exact)

Add a tool by following the existing pattern in the matching row.

| File | Factory → wire name |
| --- | --- |
| `MemoryToolDefinition.kt` (`object MemoryTools`) | `insertMemoryTool`→`insert_memory`, `updateMemoryTool`→`update_memory`, `removeMemoryTool`→`remove_memory`, `mergeMemoriesTool`→`merge_memories`, `searchMemoriesTool`→`search_memories`, `listMemoriesTool`→`list_memories` |
| `NoteToolDefinition.kt` | `createNoteTool`→`create_note`, `updateNoteTool`→`update_note`, `deleteNoteTool`→`delete_note`, `listNotesTool`→`list_notes`, `searchNotesTool`→`search_notes` |
| `TodoToolDefinition.kt` | `createTodoTool`→`create_todo`, `updateTodoTool`→`update_todo`, `deleteTodoTool`→`delete_todo`, `listTodosTool`→`list_todos`, `searchTodosTool`→`search_todos`, `markTodoDoneTool`→`mark_todo_done`, `markTodoUndoneTool`→`mark_todo_undone` |
| `AlarmToolDefinition.kt` | `createAlarmTool`→`create_alarm`, `listAlarmsTool`→`list_alarms`, `getAlarmTool`→`get_alarm`, `updateAlarmTool`→`update_alarm`, `deleteAlarmTool`→`delete_alarm`, `setTimerTool`→`set_timer`, `showAlarmsTool`→`show_alarms` |
| `ReminderToolDefinition.kt` | `createReminderTool`→`create_reminder`, `updateReminderTool`→`update_reminder`, `deleteReminderTool`→`delete_reminder`, `listRemindersTool`→`list_reminders`, `searchRemindersTool`→`search_reminders`, `snoozeReminderTool`→`snooze_reminder`, `markReminderDoneTool`→`mark_reminder_done` |
| `CalendarToolDefinition.kt` | `createCalendarEventTool`→`create_calendar_event`, `listCalendarEventsTool`→`list_calendar_events`, `getCalendarEventTool`→`get_calendar_event`, `updateCalendarEventTool`→`update_calendar_event`, `deleteCalendarEventTool`→`delete_calendar_event` |
| `DeviceToolDefinition.kt` | `timeTool`→`get_current_time`, `deviceInfoTool`→`get_device_info` |
| `DeviceToggleToolDefinition.kt` | `flashlightControlTool`→`control_flashlight`, `bluetoothControlTool`→`control_bluetooth`, `wifiControlTool`→`control_wifi` (all via `private fun hardwareControlTool(...)`) |
| `AppToolDefinition.kt` | `listInstalledAppsTool`→`list_installed_apps`, `checkAppInstalledTool`→`check_app_installed`, `openAppTool`→`open_app` |
| `MediaToolDefinition.kt` | `phoneAlertControlTool`→`phone_alert_control`, `mediaPlaybackControlTool`→`media_playback_control`, `mediaVolumeControlTool`→`media_volume_control`, `getMediaStatusTool`→`get_media_status` |
| `ScreenToolDefinition.kt` | `captureScreenTool`→`capture_screen`, `readScreenTextTool`→`read_screen_text`, `performScreenActionTool`→`perform_screen_action` |
| `CommunicationToolDefinition.kt` | `composeEmailTool`→`compose_email`, `findEmailContactTool`→`find_email_contact`, `composeTextMessageTool`→`compose_text_message`, `shareTextTool`→`share_text` |
| `NewPipeToolDefinition.kt` | `searchYouTubeTool`→`search_youtube`, `getYouTubeVideoInfoTool`→`get_youtube_video_info`, `playYouTubeAudioTool`→`play_youtube_audio`, `playYouTubeVideoTool`→`play_youtube_video`, `controlAudioPlaybackTool`→`control_audio_playback` |
| `WikipediaToolDefinition.kt` | `searchWikipediaTool`→`search_wikipedia`, `readWikipediaArticleTool`→`read_wikipedia_article` |
| `CricketToolDefinition.kt` | `liveCricketScoresTool`→`get_live_cricket_scores`, `cricketMatchesTool`→`get_cricket_matches`, `cricketScorecardTool`→`get_cricket_scorecard` |
| `TerminalToolDefinition.kt` | `findTerminalTool`→`terminal_find_tool` |
| `TerminalCalculationToolDefinition.kt` | `terminalCalculationTool`→`terminal_calculate` |
| `NotificationToolDefinition.kt` | `showToastTool`→`show_toast`, `showNotificationTool`→`show_notification` |
| `RandomToolDefinition.kt` | `randomNumberTool`→`random_number`, `randomBooleanTool`→`random_boolean`, `randomPictureTool`→`random_picture` |
| `WeatherToolDefinition.kt` | `getWeatherReportTool`→`get_weather_report` |
| `NairaDeveloperInfoToolDefinition.kt` | `nairaDeveloperInfoTool`→`get_naira_info` (topic list in `private val nairaInfoTopics`) |
| `UniversalToolDescription.kt` | `internal fun universalToolDescription(purpose, trigger, notFor, prerequisite = "None.")` |


### 38.3 `core/tools/executor/*.kt` — the handler functions

Each file exposes top-level `suspend`/plain functions (except `CricketToolExecutor`, an instance class, and `WikipediaToolExecutor`, an object). The dispatcher calls these by exact name.

| File | Handler functions (public / internal) |
| --- | --- |
| `AlarmToolExecutor.kt` (`object`) | `executeCreateAlarm`, `executeListAlarms`, `executeGetAlarm`, `executeUpdateAlarm`, `executeDeleteAlarm`, `executeSetTimer`, `executeShowAlarms` (+ helpers `triggerDeviceAlarm`, `parseDaysArg`, `formatTime`, `formatDuration`, `error`) |
| `AppToolExecutor.kt` (`object`) | `executeListInstalledApps`, `executeCheckAppInstalled`, `executeOpenApp`, `getInstalledApps`, `internal resolveAppMatch` (+ `data class InstalledAppInfo(name, packageName, isSystem, canLaunch)`) |
| `CalendarToolExecutor.kt` (`object`) | `executeCreateCalendarEvent`, `executeListCalendarEvents`, `executeGetCalendarEvent`, `executeUpdateCalendarEvent`, `executeDeleteCalendarEvent` (+ `internal defaultEndTimeMs`, `internal normalizeAllDayTimestamp`, `getPrimaryCalendarId`, `escapeLikePattern`, `permissionError`) |
| `CommunicationToolExecutor.kt` (`object`) | `executeFindEmailContact`, `executeComposeEmail`, `executeComposeTextMessage`, `executeShareText` (+ `internal sealed interface EmailRecipientResolution`, `isValidPhoneNumber`) |
| `CricketToolExecutor.kt` (**`class`**, needs `Context`) | `getLiveScores()`, `getMatches(call)`, `getScorecard(call)` |
| `DeviceToggleToolExecutor.kt` (`object`) | `executeFlashlightControl`, `executeBluetoothControl`, `executeWifiControl` (+ `internal parseToggleAction`, fallbacks `openBluetoothFallback`, `openWifiFallback`, `openFirstAvailable`, `settingsResult`, `changeRequestedResult`) |
| `DeviceToolExecutor.kt` (`object`) | `executeGetDeviceInfo` |
| `MediaToolExecutor.kt` (`object`) | `executePhoneAlertControl`, `executeMediaPlaybackControl`, `executeMediaVolumeControl`, `executeGetMediaStatus` |
| `MemoryToolExecutor.kt` (`object`) | `executeInsertMemory`, `executeUpdateMemory`, `executeRemoveMemory`, `executeMergeMemories`, `executeSearchMemories`, `executeListMemories` |
| `NoteToolExecutor.kt` (`object`) | `executeCreateNote`, `executeUpdateNote`, `executeDeleteNote`, `executeListNotes`, `executeSearchNotes` |
| `TodoToolExecutor.kt` (`object`) | `executeCreateTodo`, `executeUpdateTodo`, `executeDeleteTodo`, `executeListTodos`, `executeSearchTodos`, `executeMarkTodoDone`, `executeMarkTodoUndone` (+ `validPriorities`) |
| `ReminderToolExecutor.kt` (`object`) | `executeCreateReminder`, `executeUpdateReminder`, `executeDeleteReminder`, `executeListReminders`, `executeSearchReminders`, `executeSnoozeReminder`, `executeMarkReminderDone` |
| `ScreenToolExecutor.kt` (`object`) | `executeCaptureScreen`, `executeReadScreenText`, `executePerformScreenAction`, `consumeLastCapture()` (+ `internal normalizedToScreen`, and the computer-use helpers `executeComputerUseAction`, `executeTypeText`, `executeComputerUseKeypress`, `executeComputerUseNavigate`, `executeComputerUseScroll`, `executeComputerUseSwipe`) |
| `NewPipeToolExecutor.kt` (`object`) | `executeSearch`, `executeVideoInfo`, `executePlayAudio`, `executePlayVideo`, `executeControlAudio` |
| `WikipediaToolExecutor.kt` (`internal object`) | `search(call)`, `readArticle(call)` |
| `TerminalToolExecutor.kt` | top-level `internal suspend fun executeFindTerminalTool(call, context)`, `executeTerminalCalculation(...)`; constants `TERMINAL_COLUMNS = 120`, `TERMINAL_ROWS = 24`, `EXIT_MARKER = "__NAIRA_COMMAND_EXIT__"`, `TOOL_NAME_PATTERN`, timeouts |
| `TerminalArithmetic.kt` | `internal data class TerminalArithmeticResult(value: Long, shellExpression: String)`, `internal fun parseTerminalArithmetic(...)` — a small recursive-descent parser (`parseExpression`, `parseTerm`, `parseUnary`, `parsePrimary`, `divide`, `remainder`) |
| `NotificationToolExecutor.kt` (`object`) | `executeShowToast`, `executeShowNotification` |
| `RandomToolExecutor.kt` (`object`) | `executeRandomNumber`, `executeRandomBoolean`, `executeRandomPicture` (+ `data class RandomPictureResult(response, image)`) |
| `TimeToolExecutor.kt` (`object`) | `executeGetCurrentTime(call)` (+ `isoOffsetDateTime`, `formatClockTime`, `formatUtcOffset`, `DayOfWeek.displayName`) |
| `WeatherToolExecutor.kt` | top-level `suspend fun executeWeatherReport(call, apiKey)` (+ `weatherError`) |
| `NairaDeveloperInfoToolExecutor.kt` | top-level `internal fun executeNairaDeveloperInfo(call): JsonObject` |
| `ToolArgumentParsing.kt` | `internal fun parseToolTags(element)` |


## 39. `app` — DATA, SERVICE AND SUPPORT SYMBOLS

### 39.1 `core/tools/skill/*.kt`

| File | Declares |
| --- | --- |
| `SkillDefinition.kt` | `enum class SkillOrigin { BUILT_IN, DEVELOPER, USER }` with `isEditable` and `label`; `data class SkillStep(tool: String?, instruction, arguments, optional)`; `data class SkillDefinition(id, title, summary, whenToUse, whenNotToUse, steps, knowledge, pitfalls, successCriteria, origin)` with `requiredTools`, `isTextOnly`, `searchableText` |
| `Skills.kt` | `internal object Skills` → `all: List<SkillDefinition>` (21 built-ins, §28.3) |
| `SkillCatalog.kt` | `object SkillCatalog` (`DEFAULT_SEARCH_LIMIT = 5`, `all`, `authored`, `refreshAuthored(skills)`, `find(id)`, `search(query, limit)`, `skillsUsing(toolName)`, `stepState(toolName, availableTools)`); `data class SkillStepState(tool, permissionRequired, available)`; `internal class SkillSearchIndex`; `internal fun ToolDefinition.usedBySkills()` |
| `SkillStore.kt` | `data class StoredSkill`; `class SkillStore(context)`; `fun validateSkillInput(title, summary, knowledge): String?`; `fun skillIdFromTitle(...)`; limits `MAX_SKILL_TITLE_LENGTH = 60`, `MAX_SKILL_SUMMARY_LENGTH = 160` |

### 39.2 `core/database/*` — four SQLite stores, two Firebase stores

| File | Declares | Storage |
| --- | --- | --- |
| `note/NoteItem.kt` / `NoteRepository.kt` | `data class NoteItem` / `interface NoteRepository` | — |
| `note/SqliteNoteDatabase.kt` | `class SqliteNoteDatabase private constructor(context, dbName)`, `getInstance` | `naira_notes.db` (legacy `thrisa_notes.db`), v1, WAL, FK on |
| `todo/TodoItem.kt` / `TodoRepository.kt` | `enum class TodoPriority`, `data class TodoItem` / `interface TodoRepository` | — |
| `todo/SqliteTodoDatabase.kt` | `class SqliteTodoDatabase private constructor(...)`, `getInstance` | `naira_todos.db`, v1 |
| `alarm/AlarmItem.kt` / `AlarmRepository.kt` | `data class AlarmItem` / `interface AlarmRepository` | — |
| `alarm/SqliteAlarmDatabase.kt` | `class SqliteAlarmDatabase private constructor(...)`, `getInstance` | `naira_alarms.db`, v1 |
| `chat/ChatMessage.kt` / `ChatRepository.kt` | `enum class ChatAuthor`; `data class ChatMessage`; `data class ChatSession` / `interface ChatRepository` | — |
| `chat/SqliteChatDatabase.kt` | `class SqliteChatDatabase private constructor(...)`; `internal fun String.toSingleLineLabel(maxLength = 90)` | `naira_chats.db`, v1 |
| `reminder/ReminderItem.kt` / `ReminderRepository.kt` | `enum class RecurrenceType`, `ReminderStatus`, `ReminderPriority` + `data class ReminderItem` / `interface ReminderRepository` | impl. = `FirebaseReminderRepository` |
| `memory/MemoryItem.kt`, `MemoryCategory.kt`, `MemoryRepository.kt` | `data class MemoryItem`, `enum class MemoryCategory(id, title)`, `interface MemoryRepository` | impl. = `FirebaseMemoryRepository` |
| `memory/MemoryTagging.kt` | `internal object MemoryTagging` — builds retrieval tags, scores related memories without exact-phrase matching | — |
| `LegacyDatabaseFiles.kt` | `internal object LegacyDatabaseFiles` — renames `thrisa_*.db` → `naira_*.db` | — |


### 39.3 `core/service/*`, `core/sync/*`, `core/notify/*`

| File | Declares |
| --- | --- |
| `service/FirebaseAuthService.kt` | `enum class UpdateResult`, `enum class RegisterResult`, `sealed interface FirebaseSessionStatus`, `class FirebaseAuthService` (`currentUser()`, sign-in/register/reset/profile) |
| `service/CloudSettingsRepository.kt` | `internal data class CloudSettings`, `CloudSettingsPatch`, `internal sealed interface CloudSettingsSyncResult`, `internal interface CloudSettingsLocalStore`, `CloudSettingsRemoteStore` — the seam that makes settings sync testable |
| `service/NetworkConnectivity.kt` | `fun hasValidatedInternet(context)`, `fun hasAnyValidatedNetwork(context)`, `private fun NetworkCapabilities.isValidatedForRequests()` |
| `service/cricket/CricApiService.kt` | `class CricApiService(context)` |
| `service/image/GeminiImageGenerationService.kt` | `data class GeneratedImage(uri, mimeType, savedTo)`, `object GeminiImageGenerationService` — generates/edits and saves to `Pictures/Naira` |
| `service/image/ImgbbStorage.kt` | `data class ImgbbImage`, `ImgbbSize`, internal `ImgbbUploadResponse`/`ImgbbErrorResponse`/`ImgbbError`, `class ImgbbException(message, code)`, `object ImgbbStorage` |
| `service/image/InlineImage.kt` | `object InlineImage` — decodes + EXIF-rotates an attachment into inline request bytes |
| `service/screen/NairaAccessibilityService.kt` | `class NairaAccessibilityService : AccessibilityService()` — the engine behind screen tools |
| `service/screen/ScreenAccessEnablement.kt` | `internal const val ENABLED_SERVICES_SEPARATOR = ':'`, `internal fun isServiceEnabledInList(...)`, `flattenedServiceMatches(...)` |
| `service/weather/WeatherService.kt` | `data class WeatherReport`, `WeatherDay`, `object WeatherService` |
| `service/wikipedia/WikipediaApiService.kt` | `internal class WikipediaApiService(...)` |
| `sync/FirebasePaths.kt` | `internal object FirebasePaths` — `user`, `assistants`, `cloudSettings`, `memories`, `reminders`, `providerKeys` |
| `sync/FirebaseMemoryRepository.kt` / `FirebaseReminderRepository.kt` | `class ... private constructor(...)`, `getInstance()` |
| `sync/FirebaseApiKeyStore.kt` | `class FirebaseApiKeyStore(...)` |
| `sync/model/FirebaseMemoryRecord.kt` | `data class FirebaseMemoryRecord`, `internal fun String.toFirebaseId(): Long` |
| `sync/model/FirebaseReminderRecord.kt` / `FirebaseProviderKeyRecord.kt` | `data class FirebaseReminderRecord` / `data class FirebaseProviderKeyRecord` |
| `notify/AppVisibilityTracker.kt` | `object AppVisibilityTracker : Application.ActivityLifecycleCallbacks` — is a Naira screen visible now |
| `notify/AssistantNotifier.kt` | `object AssistantNotifier` — the one place a short result is shown (toast vs notification) |
| `notify/MediaNotificationController.kt` | `object MediaNotificationController` — Media3 media notification |


## 40. `app` — AI GLUE, VOICE, PROMPT AND THEME SYMBOLS

### 40.1 `com.naira.assistant.ai`

| File | Declares |
| --- | --- |
| `AssistantApiService.kt` | `data class AssistantToolResult(response, image, imageMimeType)`; `class AssistantApiService(context) : AutoCloseable` (`streamChat(...)`, `DEFAULT_TTS_MODEL`); `internal const val MAX_AGENT_CONTINUATIONS = 64`; `internal fun shouldContinueAgentRun(...)`; prompt-string builders `withAvailableToolCatalog`, `withRequestInterpretation`, `withToolCapabilityNotice`, `withSkillWorkflow`; `internal fun ToolDefinition.toDiscoveryEntry(available)`; `internal fun coreToolDefinitions()`. Private limits: `MAX_AGENT_STEPS = 50`, `TOOL_TIMEOUT_MILLIS = 60_000L`, `MAX_PARALLEL_TOOL_CALLS`, `DEFAULT_DISCOVERY_TOP_K = 5` |
| `AgentOrchestrator.kt` | `const val DELEGATE_TOOL_NAME = "delegate_to_specialists"`; `enum class SpecialistRole(displayName, instruction)`; `enum class DelegationMode`; `data class SpecialistTask`, `DelegationRequest`, `SpecialistOutcome`, `DelegationProgress`; `object AgentOrchestrator` (`toolDefinition()`, `parseRequest(args)`, `outcomesJson(...)`, `canReserveSpecialists(...)`); `fun specialistContext(messages)` |
| `AssistantSampling.kt` | `internal object AssistantSampling` — the sampling profile for every request |
| `ConversationHistory.kt` | `internal const val MAX_CONVERSATION_HISTORY_TURNS = 8`, `MAX_CONVERSATION_HISTORY_CHARACTERS = 24_000`; `internal fun compactConversationHistory(...)` |
| `IntentResolution.kt` | `data class ResolvedRequest`; `internal object IntentResolver` (`resolve(current: String, previousUserTurn: String?)`); `private class IntentRule` |
| `SkillTools.kt` | `internal object SkillTools` — `FIND_SKILLS`, `GET_SKILL`, their declarations and the injected workflow prose |

### 40.2 `core/sound` (voice + media)

| File | Declares |
| --- | --- |
| `VoiceSessionController.kt` | `enum class VoicePipeline(label)`, `interface VoiceSessionController : Closeable` |
| `VoiceSessionFactory.kt` | `object VoiceSessionFactory` — `isLiveEnabled`, `create(...)`, `liveFunctionDeclarations(definitions)`, `liveModelOrDefault(context)` |
| `VoiceConversation.kt` | `sealed interface VoiceState` (+ `VoiceState.isActive`), `class VoiceConversation(...)` — classic STT→LLM→TTS loop with wake-phrase stripping |
| `VoiceChatController.kt` | `data class AssistantReply`, `interface VoiceChatController` — the seam between the sound layer and chat |
| `SpeechToText.kt` | `interface SpeechToText : Closeable` (+ nested `Event`, `SttException`), `object SpeechToTextFactory`, `class SystemSpeechToText` |
| `ModuleSpeechToText.kt` | `internal class ModuleSpeechToText(...)`, `internal fun AsrProviderSettings.toModuleProvider(): ASRProviderSetting` |
| `TextToSpeech.kt` | `enum class SpeechEngine(label, description)`, `class TextToSpeech(...)` |
| `SpokenSpeechTracker.kt` | `internal class SpokenSpeechTracker(...)` — decides which slice of a streaming reply is spoken next |
| `AppMediaPlayer.kt` | `object AppMediaPlayer` — the single app-wide audio session for the YouTube tools |
| `MediaSessionController.kt` | `object MediaSessionController` — owns the `MediaSession` that makes Naira look like a media app |
| `VideoPlaybackController.kt` | `object VideoPlaybackController` — hand-off between `play_youtube_video` and the video popup |
| `WakeWordDetector.kt` | `internal class WakeWordDetector(context)` — sherpa-onnx `KeywordSpotter` |
| `GeminiSchemaSanitizer.kt` | `internal object GeminiSchemaSanitizer.sanitize(...)` |
| `GeminiLiveConversation.kt` | `class GeminiLiveConversation(...)` — hands-free Live session |
| `live/GeminiLiveSession.kt` | `internal class GeminiLiveSession(...)` — one Live WebSocket |
| `live/GeminiLiveProtocol.kt` | `object GeminiLiveSpec` — `WEBSOCKET_ENDPOINT`, `INPUT_SAMPLE_RATE = 16_000`, `OUTPUT_SAMPLE_RATE = 24_000`, `INPUT_MIME_TYPE`, `DEFAULT_MODEL = "gemini-3.8-live"`; `data class GeminiLiveFunctionDeclaration`, `GeminiLiveFunctionCall`, `GeminiLiveFunctionResponse`, `GeminiLiveSessionConfig`; `sealed interface GeminiLiveEvent` |
| `live/GeminiLiveAudioInput.kt` / `GeminiLiveAudioOutput.kt` | `internal class GeminiLiveAudioInput` (16 kHz mono PCM16 in) / `internal class GeminiLiveAudioOutput` (24 kHz out, `WRITE_CHUNK_BYTES = 8_192`) |


### 40.3 `core/prompt`, `core/theme`, `core/navigation`, `core/config`

| File | Declares |
| --- | --- |
| `prompt/Instructions.kt` | `class Instructions(character, user, language, relationship, moodLabels, currentDateTime, memories, skills)` + `build()` — the one XML-tagged system prompt |
| `prompt/character/AssistantRegistry.kt` | `sealed class Assistant(name)`, `object AssistantRegistry` |
| `prompt/character/util/Character.kt` / `CharacterGender.kt` | `data class Character(...)` / `enum class CharacterGender` |
| `prompt/character/naira/NairaPrompt.kt`, `jervis/JervisPrompt.kt`, `venom/VenomPrompt.kt` | `object NairaPrompt` / `JervisPrompt` / `VenomPrompt` — per-character presets |
| `prompt/user/User.kt` | `data class User(...)` |
| `theme/Theme.kt` | `fun NairaTheme(darkTheme, content)` + private `LightColors`, `DarkColors`, `NairaShapes` |
| `theme/Color.kt` | `internal object NairaColors` — `Night`, `CardStroke`, `Aqua`, `AquaDeep`, `Lilac`, … |
| `theme/Type.kt` | `internal val NairaFontFamily`, `internal val NairaTypography`, `private fun inter(weight)` (Inter OFL, bundled) |
| `theme/Dim.kt` | `object Dim` — spacing/size tokens |
| `navigation/Routes.kt` | `object Routes` — `Splash`, `Login`, `Register`, `ForgotPassword`, `Main`, `Settings`, `SettingsIntegration`, `Schedule`, `Plugins`, `Extensions`, `DiscoverExtensions`, `Memories`, `settingsIntegration(id)` |
| `navigation/NairaNavScaffold.kt` | `fun NairaNavScaffold(modifier)` — NavHost over `Routes` |
| `config/Enviroment.kt` | `const val IMGBB_API_KEY` (**see §34 #1**), `fun API_KEYS(context): String` |

### 40.4 `domain` and `di`

| File | Declares |
| --- | --- |
| `domain/FunctionCall.kt` | `data class FunctionCall(name, args, id...)` — the model's tool request |
| `domain/NavDestination.kt` | `enum class NavDestination(label, isAction)` (`HOME`, `CHAT`, `SPEAK`, `RECENT`, `PROFILE`, `pageEntries`), `val MicIndex` |
| `domain/HeroCopy.kt`, `Inspiration.kt` | `data class HeroCopy`, `data class Inspiration` + `val inspirations` |
| `domain/LoginStateStorage.kt` | `class LoginStateStorage(context)` — last server-confirmed sign-in state |
| `domain/settings/ApiKeyStorage.kt` | `enum class AssistantProvider` (`GEMINI`, `OPENROUTER`, `TOKENS_BD`, `CUSTOM`) with `info`/`displayName`/`placeholder`; `internal fun resolveSelectedProvider(accountValue, deviceValue)`; `class ApiKeyStorage(context)` (`getApiKey`, `getWeatherApiKey`, `getCricApiKey`, `isServicePluginUninstalled`) |
| `domain/settings/AssistantProviderInfo.kt` | `enum class AssistantProviderApiType`, `enum class AssistantProviderBaseUrlPolicy`, `data class AssistantProviderInfo` |
| `domain/settings/AccountSettingsStorage.kt` | `enum class Gender`, `data class LanguageManager`, `enum class AssistantLanguage(code, language)`, `fun AssistantLanguage.sttLanguageTag()`, `class AccountSettingsStorage(context)` |
| `domain/settings/AdditionalSettingsStorage.kt` | `class BackgroundWakeWordSettingsStorage(context)`, `class InterfaceSettingsStorage(context)`, `class NetworkSettingsStorage(context)` |
| `domain/settings/AsrProviderSettingsStorage.kt` | `enum class AsrProvider`, `data class AsrProviderSettings`, `class AsrProviderSettingsStorage(context)` — credentials encrypted with a non-exportable Android key |
| `domain/settings/AssistantSettingsStorage.kt` | `enum class CharacterVoice`, `enum class AssistantThinkingMode`, `enum class AssistantCharacter`, `class AssistantSettingsStorage(context)` |
| `domain/settings/EmailContactStorage.kt` | `data class EmailContact`, `class EmailContactStorage(context)`, `validateEmailContactInput(...)`, `isValidEmail(email)` |
| `domain/settings/LegacySettingsCleanup.kt` | `object LegacySettingsCleanup`, `internal fun isSupportedApiPreferenceKey(key)` |
| `domain/settings/RelationType.kt` | `enum class RelationType` |
| `domain/settings/SensitiveContentSettings.kt` | `class SensitiveContentSettingsStorage(context)` |
| `domain/settings/SpeechSettingsStorage.kt` | `enum class AssistantVoice`, `class SpeechSettingsStorage(context)` (live-voice flags, live model) |
| `domain/settings/UserSettingsStorage.kt` | `class UserSettingsStorage` — theme/font/history/memory/voice flags in a `companion object` (**§34 #8**) |
| `di/AppModule.kt` | `object AppModule` — `createSpeechToText(context)`, `createTextToSpeech(context)` |


## 41. `app` — PRESENTATION SYMBOLS

### 41.1 Shell, chat and the orb

| File | Declares |
| --- | --- |
| `presentation/main/MainScreen.kt` | `fun MainScreen(...)` — bottom-nav shell over `NavDestination` |
| `presentation/main/AssistantViewModel.kt` | `data class UiMessage(id, text, isUser, isError, imageUri, imageSavedTo, toolCalls, isAssistantReply)`; `data class UiToolCall(id, name, input, isRunning, isError, result)`; `class AssistantViewModel(app)`; `internal fun List<AgentPart.Tool>.toUiToolCalls()`; `internal fun resolveAssistantModelId(...)`; `internal fun assistantErrorText(t, provider)`; `internal fun assistantResponseText(...)`; `internal fun lastUserText(history)`; private `data class AgentRunContext` |
| `presentation/main/AssistantMood.kt` | `internal data class AssistantResponse`, `internal val assistantMoods`, `decodeAssistantResponse(raw, isFinal)`, `decodeAssistantTurn(raw, isFinal)`, `mostFrequentAssistantMood(moods)`, `assistantMoodCaption(mood)` |
| `presentation/main/VoiceSession.kt` | `class VoiceSession(state, onMicClick)`, `fun rememberVoiceSession()` |
| `presentation/main/WakeWordForegroundService.kt` | `class WakeWordForegroundService : Service()` — mic+mediaPlayback FGS, owns the wake-word notification |
| `orb/Assistant.kt` | `enum class OrbState { Idle, Listening, Thinking, Speaking }`, `data class OrbPalette(core, edge)`, `data class OrbColors`, `@Composable fun AiOrb(state, modifier, size, level, colors, showFace)`; `PARTICLE_COUNT = 1600`, `SPARKLE_ANGLES`, `SPARKLE_RADII`; helpers `buildParticles()`, `smooth01()`, `lidOpen()` |

### 41.2 `presentation/main/component/*` and `pages/*`

| File | Declares |
| --- | --- |
| `component/AppDrawer.kt` | `object AppBrand`, `enum class DrawerAction(title, icon)`, `fun AppDrawer(...)` |
| `component/AssistantHero.kt` | `fun HeroCard(...)`, `fun AssistantAvatar(...)`, `private fun StatusLabel(voice)` |
| `component/AssistantNavigation.kt` | `fun AssistantNavigation(...)`, `fun NavItem(...)`, `fun MicButton(...)` |
| `component/Header.kt` | `fun Header(...)`, `private fun AvatarButton(...)` |
| `component/HomeCards.kt` | `fun GlassCard(...)`, `fun InfoCard(...)`, `fun InspirationCard(...)` |
| `component/ImageViewerDialog.kt` | `fun ImageViewerDialog(...)` — fullscreen viewer for every image a bubble can carry |
| `component/MediaScrubber.kt` | `fun MediaScrubber(...)`, `fun ScrubberTimeRow(...)` |
| `component/MusicPlayerDialog.kt` | `fun MusicPlayerDialog(onDismiss)` |
| `component/NavIcons.kt` | `val NavDestination.icon`, `val destinations` |
| `component/ReminderInboxDialog.kt` | `fun ReminderInboxDialog(...)` |
| `component/VideoPlayerDialog.kt` | `fun VideoPlayerDialog(...)` — popup for `play_youtube_video` |
| `pages/ChatPage.kt` | `fun ChatPage(...)` — composer, bubbles, tool-call renderer, attachment strip |
| `pages/HomePage.kt` | `fun HomePage(...)`, `data class WeatherSummary(location, condition, temperatureC)` |
| `pages/RecentPage.kt` | `fun RecentPage(...)` — saved conversations, newest first |
| `pages/ProfilePage.kt` | `fun ProfilePage()` |


### 41.3 `presentation/settings/*`, `auth/*`, and the rest

| File | Declares |
| --- | --- |
| `settings/page/CategoryNameUi.kt` | `internal abstract class CategoryNameUi` — base contract for a top-level category page |
| `settings/page/SettingsPageContext.kt` | `internal data class SettingsPageContext(...)` |
| `settings/page/category/*.kt` (10) | `internal object AboutSettingsPage`, `AiProvidersSettingsPage`, `AssistantSettingsPage`, `DataManagementSettingsPage`, `EmailSettingsPage`, `PermissionsSettingsPage`, `PreferencesSettingsPage`, `ProfileSettingsPage`, `SpeechVoiceSettingsPage`, `WhatsAppSettingsPage` — each `: CategoryNameUi()` |
| `settings/model/SettingsModels.kt` | `internal enum class RowStyle { NORMAL, PREMIUM, DANGER }`, `internal enum class EditField`, `internal sealed interface SettingsNode`, `internal data class SettingsSection`, `internal val rootSettingsSections`, `rootCategoryOrder` |
| `settings/screen/SettingsTree.kt` | `internal fun buildTree(context): SettingsNode.Category`, `internal fun resolveCategory(...)`, private `settingsCategoryPages` |
| `settings/screen/SettingsState.kt` | `internal class SettingsState(...)` — page state + cloud sync wiring |
| `settings/screen/SettingsScreen.kt` | `fun SettingsScreen(...)` — the router |
| `settings/component/SettingsComponents.kt` | `TopBar`, `SettingsCloudSyncErrorCard`, `RootList`, `NodeCard`, `CategoryRow`, `ItemRow`, `Divider`, `TrailingChevron`, `TrailingValue`, `TrailingSwitch`, `ThemeDropdownTrailing`, `TrailingBadge` (all `internal`) |
| `settings/component/SettingsDialogs.kt` | `ApiKeyDialog`, `EditFieldDialog`, `EmailContactDialog` |
| `settings/component/SettingsStyle.kt` | `RowSurface`, `SheetSurface`, `OptionSurface`, `Danger`, `Premium`, `Success`, `RelationType.accent()`, `RelationType.icon()` |
| `settings/permission/SettingsPermissions.kt` | `PermissionStatus`, `PermissionActions`, `checkPermissions(context)`, `isIgnoringBatteryOptimizations(context)`, `mediaReadPermissions()`, `isAllFilesAccessSupported(context)`, `enum class MediaAccessLevel`, `mediaAccessLevel(results)`, `enum class PermissionRequestOutcome`, `permissionRequestOutcome(results)`, `openAppSettings(context)`, `isDefaultAssistant(context)` |
| `auth/components/AuthComponents.kt` | `AuthFieldShape`, `AuthButtonShape`, `String.stripWhitespace()`, `validateEmail(value)`, `CoroutineScope.showFeedback(...)`, `AuthScaffold(...)`, `AuthIllustration(...)`, `AuthHeader(...)` |
| `auth/pages/LoginScreen.kt` / `RegisterScreen.kt` / `ResetPasswordScreen.kt` | `fun LoginScreen(...)` / `fun RegisterScreen(...)` / `fun ResetPasswordScreen(...)` + private `enum class ResetStep { Request, Sent, Update }` |
| `splash/SplashScreen.kt` | `fun SplashScreen(...)`, `private fun OfflineCard()` |
| `memories/MemoriesScreen.kt` | `fun MemoriesScreen(...)` — list/detail/edit with delete confirmation |
| `plugins/PluginsScreen.kt` / `DescriptionScreen.kt` | `fun PluginsScreen(...)`, `internal fun DescriptionScreen(...)` |
| `schedule/ScheduleScreen.kt` | `fun ScheduleScreen(...)` |
| `extensions/ExtensionsScreen.kt` / `DiscoverExtensionsScreen.kt` | `fun ExtensionsScreen(...)`, `fun DiscoverExtensionsScreen(...)` |


## 42. MODULE SYMBOLS — `:ai`, `:speech`, `:common`, `:terminal`

### 42.1 `:ai` — `me.rerere.ai`

| File | Declares |
| --- | --- |
| `agent/Agent.kt` | `data class AgentRequest(provider, providerSetting, messages, tools, stream, maxSteps = 256, retry, maxParallelToolCalls = 1, toolTimeoutMillis = 60_000)`; `interface AgentHooks` (`prepareStep`, `previewStep`, `finishStep`, `pendingParts`, `shouldPause`); `data class StepRequest(messages, params)`; `sealed interface AgentEvent` (`MessageUpdated`, `Retrying`, `Finished`); `sealed interface AgentFinishReason` (`Completed`, `AwaitingApproval`, `Paused`, `StepLimitReached`); `fun runAgent(request, hooks): Flow<AgentEvent>` |
| `agent/AgentLoop.kt` | `internal class AgentLoop(...)` — the request → tool → request loop |
| `agent/Retry.kt` | `RetryPolicy`, `RetryAttempt` |
| `agent/Notices.kt` | in-loop notice parts |
| `core/Tool.kt` | `data class Tool(name, description, parameters, systemPrompt, needsApproval, execute, parallelizable)`; `sealed class InputSchema` (`InputSchema.Obj`) |
| `core/MessageRole.kt`, `Reasoning.kt`, `Usage.kt` | `enum class MessageRole`; `enum class ReasoningLevel`; `data class TokenUsage` + `TokenUsage?.merge(other)`, `TokenUsage?.sum(other)` |
| `provider/Provider.kt` | `interface Provider<T : ProviderSetting>` (`listModels`, `getQuota`, `generateText`, `streamText`, `generateEmbedding`, `generateImage`, `editImage`); `TextGenerationResult`, `TextGenerationParams`, `ImageGenerationParams`, `ImageEditParams`, `EmbeddingGenerationParams`, `EmbeddingGenerationResult`, `CustomHeader`, `CustomBody` |
| `provider/ProviderManager.kt` | `class ProviderManager(client, context, accountCredentials)` — registers `openai`, `google`, `claude`, `chatgpt`, `grok`; `getProvider(name)`, `getProviderByType(setting)` |
| `provider/ProviderSetting.kt` | `data class OAuthCredential`, `enum class ClaudePromptCacheTtl(apiValue)`, `sealed class ProviderSetting` (+ `OpenAI`, `Google`, `Claude`, `ChatGPT`, `Grok`), `ProviderSetting.supportsBuiltInSearch` |
| `provider/Model.kt` | `data class Model(...)`, `fun List<Model>.filterByKeywords(query)`, `enum class ModelType`, `Modality`, `ModelAbility`, `sealed class BuiltInTools` |
| `provider/ProviderQuota.kt` | `sealed interface ProviderQuota`, `data class UsageWindow`, `data class QuotaQuery`, `enum class QuotaQueryMethod`, `ProviderSetting.supportsQuota` |
| `provider/QuotaQueryRunner.kt` | `fun renderQuotaTemplate(template, variable)` |
| `provider/AccountCredentialProvider.kt` | `fun interface AccountCredentialProvider` |
| `provider/stream/SseEvent.kt` | `data class SseEvent(...)` — transport-independent SSE event |
| `provider/stream/StreamChunkDecoder.kt` | `interface StreamChunkDecoder`, `data class DecodeResult` |
| `providers/openai/*` | `class OpenAIProvider`, `class ChatCompletionsAPI`, `class ResponseAPI`, `internal class ResponsesEndpoint`, `interface OpenAIImpl`, `internal data class ChatCompletionsContent` + `parseChatCompletionsContent(...)`, `internal class ChatCompletionsStreamDecoder`, `internal class ResponseApiStreamDecoder`, `internal enum class ReasoningReplayFormat`, `internal data class ResponseProviderCapabilities` + `resolveResponseProviderCapabilities(host)` |
| `providers/google/*` | `class GoogleProvider`, `internal class GoogleStreamDecoder`, `internal fun JsonElement.toGoogleFunctionSchema()`; `InteractionsAPI.kt` + `InteractionsStreamDecoder.kt`; `vertex/ServiceAccountTokenProvider.kt` |
| `providers/claude/*` | `class ClaudeProvider`, `internal class ClaudeStreamDecoder`, `internal fun streamClaudeWithPauseTurn(...)`, `isClaudeServerToolResultType` / `isClaudeServerToolUseType` / `isClaudeServerToolError` |
| `providers/chatgpt/ChatGPTProvider.kt` | `internal const val CODEX_BASE_URL`, `CODEX_CAPABILITIES`, `class ChatGPTProvider`, `parseCodexModels(body)`, `parseCodexUsage(body)` |
| `providers/grok/GrokProvider.kt` | `class GrokProvider`, `parseGrokModels(...)`, `parseGrokWeeklyUsage(...)`, `parseGrokMonthlyUsage(...)` |
| `providers/AccountAuth.kt` | `internal typealias AccountHeaders`, `internal fun OkHttpClient.withAccountAuthenticator(...)` — refresh once on 401 |
| `providers/ProviderMessageUtils.kt` | `internal sealed class PartGroup`, `internal fun groupPartsByToolBoundary(parts)` |
| `registry/ModelRegistry.kt`, `ModelDsl.kt`, `ModelsDevCatalog.kt` | the model catalogue and its DSL |
| `ui/Message.kt` | `data class UIMessage(...)`, `data class ModelSnapshot`, `List<UIMessagePart>.isEmptyInputMessage()`, `isEmptyUIMessage()`, `List<UIMessage>.limitContext(limit)`, `toSortedMessageParts()`, `UIMessage.finishReasoning()` |
| `ui/UIMessagePart.kt` | `sealed class UIMessagePart` (`Text`, `Image`, `Tool`, `Reasoning`, `Notice`, `ServerTool`, …), `sealed class ToolApprovalState`, `ToolApprovalState.canResumeToolExecution()`, `enum class ServerToolStatus`, `enum class ReasoningType` |
| `ui/StreamChunk.kt` / `StreamChunkHandler.kt` | `sealed class StreamChunk`; `class StreamChunkHandler(model)` merging chunks into one `UIMessage`, `List<UIMessage>.handleTextGenerationResult(...)` |
| `ui/MessageMetadata.kt` | `sealed interface PartMetadata`, `ClaudeReasoningMetadata`, `OpenAIReasoningMetadata`, `ServerToolMetadata`, `OpenRouterReasoningMetadata`, `GoogleThoughtMetadata`, `enum class ServerToolProtocol` — the fields that **must** be echoed back |
| `ui/UIMessageAnnotation.kt`, `Image.kt` | `sealed class UIMessageAnnotation`; `data class ImageGenerationItem`, `enum class ImageGenSize` |
| `util/*` | `class HttpException(...)` + `JsonElement.parseErrorDetail()` (`ErrorParser`); `data class EncodedImage` + `UIMessagePart.Image/Video/Audio.encodeBase64()`, `internal enum class ExifTransformType` + `mapExifOrientationToTransform` (`FileEncoder`); `object ImageEncodeCache`; `internal val json` (`Json`); `interface KeyRoulette`; header/body helpers in `Request.kt`; `object InstantSerializer` |


### 42.2 `:speech` — `me.rerere.asr` / `me.rerere.tts`

| File | Declares |
| --- | --- |
| `asr/ASRController.kt` | `interface ASRController` — the contract every ASR provider implements |
| `asr/ASRProviderSetting.kt` | `sealed class ASRProviderSetting` (per-provider subclasses) + `const val VOLCENGINE_ASR_WEBSOCKET_URL` |
| `asr/ASRState.kt` | `enum class ASRStatus`, `data class ASRState` |
| `asr/ASRVoiceTurn.kt` | `data class ASRVoiceTurn` — one server-VAD utterance |
| `asr/AudioAmplitude.kt` | `fun calculateRmsAmplitude(buffer, readBytes): Float`, `fun List<Float>.appendAmplitude(amplitude)` |
| `asr/Wav.kt` | `internal fun pcm16ToWav(...)` — wraps raw PCM16 LE into a minimal WAV |
| `asr/providers/*.kt` | `class DashScopeASRController`, `DeepSeekASRController`, `MiMoASRController`, `OpenAIRealtimeASRController`, `StepASRController`, `VolcengineASRController`; `internal object VolcengineASRProtocol` (V3 binary framing + full-result decoding) |
| `tts/controller/TtsController.kt` | `class TtsController(...)` — orchestration |
| `tts/controller/TtsSynthesizer.kt` | `class TtsSynthesizer(...)` — bridges provider flow to one audio buffer |
| `tts/controller/AudioPlayer.kt` | `class AudioPlayer(context)` |
| `tts/controller/TextChunker.kt` | `class TextChunker(...)`, `data class TtsChunk` — punctuation-aware chunking |
| `tts/model/TTSRequest.kt` | `data class TTSRequest`, `enum class AudioFormat` |
| `tts/model/TTSResponse.kt` | `data class TTSResponse`, `data class AudioChunk` |
| `tts/model/PlaybackState.kt` | `enum class PlaybackStatus`, `data class PlaybackState` |
| `tts/provider/TTSProvider.kt` | `interface TTSProvider<T : TTSProviderSetting>` |
| `tts/provider/TTSProviderSetting.kt` | `sealed class TTSProviderSetting` — one subclass per provider |
| `tts/provider/TTSManager.kt` | `class TTSManager(context)` — provider selection/registry |
| `tts/provider/TTSProviderException.kt` | `class TTSProviderException(...)` — keeps the HTTP status so callers can decide about retry |
| `tts/provider/providers/*.kt` | `DeepSeekTTSProvider`, `ElevenLabsTTSProvider`, `FishAudioTTSProvider`, `GeminiTTSProvider`, `GroqTTSProvider`, `MiMoTTSProvider`, `MiniMaxTTSProvider`, `OpenAITTSProvider`, `QwenTTSProvider`, `StepTTSProvider`, `SystemTTSProvider`, `VolcengineTTSProvider`, `XAITTSProvider`; plus `decodeMiMoAudioData`, `internal class MiMoSseProcessor`, `buildVolcengineTTSRequest`, `internal class VolcengineTTSStreamProcessor` |

### 42.3 `:common` — `me.rerere.common`

| File | Declares |
| --- | --- |
| `android/ContextUtil.kt` | `val Context.appTempFolder`, `fun Context.getCacheDirectory(namespace)` |
| `android/Logging.kt` | `sealed class LogEntry`, `object Logging` |
| `cache/CacheEntry.kt` | `data class CacheEntry<V>(value, expiresAt)` |
| `cache/CacheStore.kt` | `interface CacheStore<K, V>` |
| `cache/LruCache.kt` | `class LruCache<K, V>(...)` |
| `cache/KeyCodec.kt` | `interface KeyCodec<K>` + `class Base64JsonKeyCodec<K>` |
| `cache/FileIO.kt` | `internal fun ensureParentDir(file)`, `internal fun atomicWrite(file, content)` |
| `cache/PerKeyFileCacheStore.kt`, `SingleFileCacheStore.kt` | one file per key / one file total |
| `http/Json.kt` | `JsonElement.jsonObjectOrNull`, `jsonArrayOrNull`, `jsonPrimitiveOrNull`, `JsonObject.stringOrNull(key)`, `getByKey(key)` |
| `http/JsonExpression.kt` | `data class ParseResult`, `fun parseExpression(input)`, `fun isJsonExprValid(input)`, `fun evaluateJsonExpr(input, root)`, `sealed interface Expr` |
| `http/Request.kt`, `AcceptLang.kt`, `SSE.kt` | request helpers; `class AcceptLanguageBuilder`; `sealed class SseEvent` + `fun OkHttpClient.sseFlow(request)` |
| `http/sse/RealEventSource.kt`, `ServerSentEventReader.kt` | `fun Call.Factory.newEventSource(...)`, `internal class RealEventSource`, `internal class ServerSentEventReader` |
| `js/QuickJSFetch.kt` | QuickJS-backed `fetch` for custom search scripts |

### 42.4 `:terminal` — `com.termux.terminal`

| File | Declares |
| --- | --- |
| `TerminalEmulator.java` (2296 lines) | the VT100/xterm state machine |
| `TerminalBuffer.java` / `TerminalRow.java` | screen buffer and a row of cells |
| `TerminalColors.java` / `TerminalColorScheme.java` / `TextStyle.java` | colour and attribute model |
| `WcWidth.java` (503) | East-Asian/zero-width character widths |
| `KeyHandler.java` | key → escape-sequence mapping |
| `ByteQueue.java` | byte ring buffer |
| `TerminalSession.java` / `TerminalSessionClient.java` / `TerminalTransport.java` / `LocalPtyTransport.java` / `JNI.java` | session lifecycle and the PTY bridge (`src/main/cpp/termux_pty.cpp`) |
| `TerminalOutput.java` | output sink |

### 42.5 `:onnx`, `:search`

| Module | Key public types |
| --- | --- |
| `:onnx` (`com.k2fsa.sherpa.onnx`) | `KeywordSpotter` (+`Config`), `OnlineRecognizer`, `OnlineStream`, `OfflineRecognizer`, `OfflineStream`, `Tts`, `Vad`, `Speaker`, `ForcedAligner` (+`Config`, `Options`, `Result`, `Tier`, `Interval`), `AudioTagging`, `OfflineSpeakerDiarization`, `SpokenLanguageIdentification`, `OnlinePunctuation`, `OfflinePunctuation`, `OfflineDiacritization`, `OfflineSpeechDenoiser`, `OnlineSpeechDenoiser`, `DenoisedAudio`, `FeatureConfig`, `HomophoneReplacerConfig`, `QnnConfig`, `WaveReader`, `VersionInfo` |
| `:search` (`me.rerere.search`) | `SearchService` (the shared contract) + one class per backend: `BingSearchService`, `BochaSearchService`, `BraveSearchService`, `CustomJsSearchService`, `DeepSeekSearchService`, `DoubaoSearchService`, `ExaSearchService`, `FirecrawlSearchService`, `GrokSearchService`, `JinaSearchService`, `LinkUpService`, `MetasoSearchService`, `OllamaSearchService`, `PerplexitySearchService`, `RikkaHubSearchService`, `SearXNGService`, `SerperSearchService`, `TavilySearchService`, `TinyfishSearchService`, `ZhipuSearchService`. **No consumer in `:app` (§34 #3).** |

---

**END OF CLASS & SYMBOL REFERENCE.**

