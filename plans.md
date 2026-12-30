# Naira Assistant — Project Plans

This file is the central place for the project's plan: version roadmap, completed milestones, active workstreams, and open engineering follow-ups. It complements `docs/planning/VERSION.md` (canonical version-name sequence) and `AGENTS.md` (engineering rules and the complete file/class catalog).

## 1. Project Goal

Build **Naira Assistant** (`com.naira.assistant`), a private Android AI assistant that combines:

- Multi-provider chat (Gemini, OpenRouter, Tokens BD) through a Koog-based agent runtime.
- Android device control and automation through a typed tool system (phone UI, apps, media, device toggles, alarms, reminders, notes, to-do lists, calendar, weather, cricket, Wikipedia, communication drafts).
- Voice interaction: ASR, TTS, hands-free voice loop, wake-word detection, and optional Gemini Live speech-to-speech.
- Supabase-backed authentication and explicit settings + memories backup/restore; reminders and chat history are stored locally.
- A polished Compose UI with settings stored locally in SQLite.

## 2. Current Release State

| Item | Value |
|---|---|
| Current version | `0.0.11-shagor` |
| Version code | `10011` |
| Completed version names | `0.0.1-jonaki` … `0.0.11-shagor` |
| Next version name | `0.0.12-batash` |
| Modules | `:app`, `:speech`, `:onnx` |
| CI | `.github/workflows/build-apk.yml` builds `:app:assembleDebug` on push/PR |

Latest completed workstreams visible in the repository and history:

- Replaced the former `:common` and `:ai` modules with Koog inside `:app`.
- Reduced APK/AAB size without removing features: full-app R8 optimization in release (dropped the `packageScope` that limited shrinking to `androidx`/`kotlin`/`kotlinx`), minified and resource-shrunk debug builds, Rhino/JNI keep rules, `en`/`bn` locale filtering, and WebP conversion of the bundled PNG drawables (11 MB of avatar layers became ~1.2 MB). The arm64 debug APK dropped from ~86 MB to ~42 MB and the arm64 release split APK is ~34 MB; `:app:bundleRelease` builds an AAB and ABI splits turn off automatically for bundle tasks.
- Removed the Termux-based `:terminal` module together with its `termux_command` and `web_browser` tools, terminal/web skills, workspace web server, and Sensitive Command setting.
- Re-added the terminal in a new form: an opt-in on-device PRoot sandbox in `:app` (`sandbox/`), reachable by the model through the approval-gated independent `shell_*` and `file_*` tools and by the user through Settings → Terminal. See the terminal rules in `AGENTS.md` §4.1; `targetSdk` must stay at 28 for it to run. A later reorganization moved the sandbox core under `sandbox/` and the tool/settings/UI files under `presentation/terminal/` and split the large classes into one type per short file; see `AGENTS.md` §14.3c.
- Added Settings → Terminal → Sandbox (on by default). On, the terminal cannot reach anything outside its sandbox. Off, the device's shared storage is mounted at `/mnt/shared` once the user grants the storage permission; turning it back on stops every running shell job.
- Restored the three-distribution on-device terminal (Alpine, Debian, Ubuntu) following Agora's Local Sandbox design: pinned archive URLs + SHA-256 per distribution, mirror-backed package sources, the apk/host-index and apt package managers, per-distribution rootfs and selection, and the environment switcher; the shared `SandboxDownloader` still handles retries, mirror fallback, HTTP Range resume, size/checksum verification and prompt cancellation, and percentage progress covers rootfs, extraction and package downloads.
- Hardened and polished the terminal across stability, UX and AI tools: background `shell_exec` defaults to the full 2h runtime cap, expiry envelopes keep the partial output snapshot, `shell_job_get` accepts `head_lines`/`tail_lines`, model-facing output is bounded at 48k characters with a truncation notice, damaged job metadata files are quarantined instead of blocking startup, a timed-out job reports `timed_out`, operation cleanup runs on completion so cancellation before a coroutine starts never strands busy state, and sandbox commands show percentage progress and a Cancel action. The terminal screen now has installed-aware quick-install chips, expandable package details, a follow-output latch with Jump to end, a background jobs card that polls and stops live jobs, and IME padding.
- Migrated cloud services from Firebase to Supabase Auth/Postgres (schema, RLS policies, settings/keys/reminders/chat history).
- Consolidated the tool framework (`ToolRegistry`, `ToolManager`, `ManagedTool`, per-domain providers) and added a reusable BM25 search engine for tools and skills.
- Replaced grouped multi-action `*Management` tools with independent tools owned by their provider (for example `create_note`, `read_note`, `shell_exec`, `tap_screen`), restored `get_naira_info`, and added the independent long-term memory tools (`create_memory`, `read_memory`, ...).
- Chat history, reminders and settings are stored locally; Supabase keeps only the explicit `settings_backups` table, whose payload holds the local settings snapshot and the user's Markdown memory files.
- Removed the Profile UI/tab, AI contribution panel, and human-facing terminal/Workspace/editor UI; the bottom nav now exposes Home, Chat, and the center mic action.
- Added Notifications page reachable from the main header bell.
- Added the Koog `LongTermMemory` feature (beta `agents-features-longterm-memory`): device-local SQLite memory store with per-user namespaces, content-hashed idempotent ingestion, BM25 keyword retrieval injected as an idempotent `<long_term_memory>` system-prompt block, a Memories drawer screen with on/off toggle/search/delete, and unit tests.
- Replaced the structured JSON/Kotlin skill catalog with Agora's Markdown `skill_db` format: per-user `.md` files under `filesDir/skill_db/<user>/` plus `skill_meta.json` descriptions, a compact `<skill_catalog>` prompt block, the five independent `skill_list`/`skill_read`/`skill_create`/`skill_edit`/`skill_delete` tools, built-in Markdown seeding, one-time legacy JSON migration, Settings → Skills (Skill access switch + Manage Skills) and the Skills drawer screen. The old `find_skills`/`get_skill` tools and per-turn shortlist were removed.
- Iterated on settings/provider UI, permissions, skills/knowledge, plugins, and general UI/UX.

## 3. Version Roadmap

`docs/planning/VERSION.md` defines 100 sequential version names (Bangla nature/season words). A version is checked here only when its scope is implemented, documented, and verified.

### Completed

- [x] `0.0.1-jonaki`
- [x] `0.0.2-shiuli`
- [x] `0.0.3-meghdoot`
- [x] `0.0.4-brishti`
- [x] `0.0.5-shonali`
- [x] `0.0.6-tara`
- [x] `0.0.7-chand`
- [x] `0.0.8-surjo`
- [x] `0.0.9-akash`
- [x] `0.0.10-nodi`
- [x] `0.0.11-shagor`

### Planned (next: `0.0.12-batash`)

- [ ] `0.0.12-batash`
- [ ] `0.0.13-megh`
- [ ] `0.0.14-roudro`
- [ ] `0.0.15-shishir`
- [ ] `0.0.16-kuasha`
- [ ] `0.0.17-him`
- [ ] `0.0.18-tusar`
- [ ] `0.0.19-jhor`
- [ ] `0.0.20-kalboishakhi`
- [ ] `0.0.21-indradhanu`
- [ ] `0.0.22-dhumketu`
- [ ] `0.0.23-ulka`
- [ ] `0.0.24-neharika`
- [ ] `0.0.25-chhayapath`
- [ ] `0.0.26-dhruvtara`
- [ ] `0.0.27-shuktara`
- [ ] `0.0.28-purnima`
- [ ] `0.0.29-amaboshya`
- [ ] `0.0.30-usha`
- [ ] `0.0.31-godhuli`
- [ ] `0.0.32-bhor`
- [ ] `0.0.33-shondha`
- [ ] `0.0.34-ratri`
- [ ] `0.0.35-dupur`
- [ ] `0.0.36-swapno`
- [ ] `0.0.37-asha`
- [ ] `0.0.38-maya`
- [ ] `0.0.39-sneho`
- [ ] `0.0.40-mamata`
- [ ] `0.0.41-bhalobasha`
- [ ] `0.0.42-shanti`
- [ ] `0.0.43-anondo`
- [ ] `0.0.44-utsob`
- [ ] `0.0.45-mela`
- [ ] `0.0.46-nobanno`
- [ ] `0.0.47-boishakh`
- [ ] `0.0.48-jyoishtho`
- [ ] `0.0.49-asharh`
- [ ] `0.0.50-srabon`
- [ ] `0.0.51-bhadro`
- [ ] `0.0.52-ashwin`
- [ ] `0.0.53-kartik`
- [ ] `0.0.54-agrahayon`
- [ ] `0.0.55-poush`
- [ ] `0.0.56-magh`
- [ ] `0.0.57-falgun`
- [ ] `0.0.58-choitro`
- [ ] `0.0.59-boshonto`
- [ ] `0.0.60-grishmo`
- [ ] `0.0.61-borsha`
- [ ] `0.0.62-sharat`
- [ ] `0.0.63-hemonto`
- [ ] `0.0.64-sheet`
- [ ] `0.0.65-golap`
- [ ] `0.0.66-beli`
- [ ] `0.0.67-chameli`
- [ ] `0.0.68-hasnahena`
- [ ] `0.0.69-maloti`
- [ ] `0.0.70-kadom`
- [ ] `0.0.71-krishnochura`
- [ ] `0.0.72-radhachura`
- [ ] `0.0.73-shapla`
- [ ] `0.0.74-jaba`
- [ ] `0.0.75-bakul`
- [ ] `0.0.76-champa`
- [ ] `0.0.77-rajanigandha`
- [ ] `0.0.78-kathgolap`
- [ ] `0.0.79-polash`
- [ ] `0.0.80-shimul`
- [ ] `0.0.81-kashful`
- [ ] `0.0.82-jhau`
- [ ] `0.0.83-tamal`
- [ ] `0.0.84-hijol`
- [ ] `0.0.85-doyel`
- [ ] `0.0.86-koyel`
- [ ] `0.0.87-bulbuli`
- [ ] `0.0.88-tiya`
- [ ] `0.0.89-mayna`
- [ ] `0.0.90-machhranga`
- [ ] `0.0.91-pankouri`
- [ ] `0.0.92-shalik`
- [ ] `0.0.93-pecha`
- [ ] `0.0.94-rajhans`
- [ ] `0.0.95-mayur`
- [ ] `0.0.96-pahar`
- [ ] `0.0.97-jhorna`
- [ ] `0.0.98-jheel`
- [ ] `0.0.99-bon`
- [ ] `0.0.100-alo`

When a version ships, update `app/build.gradle.kts` (`versionCode` / `versionName`), check the version here and in `docs/planning/VERSION.md`, and record the shipped scope under this file.

## 4. Active Workstreams (Backlog)

Feature-to-version assignment is intentionally left open until work starts; assign each item to the next available version name when it is picked up.

### AI runtime and providers
- Keep `:app` on Koog as the single agent runtime; preserve streaming, approvals, and tool-result UI contracts.
- Keep provider-supported models/defaults and reasoning mapping aligned with the live provider APIs (Gemini, OpenRouter, Tokens BD).
- Continue hardening intent resolution, tool catalog prompts, and specialist delegation timeouts/limits.
- Add provider error mapping and retry/continuation coverage.

### Voice and audio
- Keep the local pipeline (ASR → chat → TTS) and optional Gemini Live speech-to-speech path working with shared tool declarations.
- Maintain ASR/TTS provider adapters in `:speech` and wake-word inference in `:onnx`.
- Verify audio focus, echo handling, and session cleanup across lifecycle changes.

### Tools, skills, and plugins
- Keep tool specs and dispatchers in sync (schema validation, action routing, permission gating).
- Keep skills as Agora-style Markdown files (`skill_db/*.md` + `skill_meta.json`) read on demand through the five `skill_*` tools; keep built-in skills tool-validated and hidden when their required tools are not offered.
- Keep the memory library category-based and unlimited across files (`profile.md`, `guidelines.md`, `preferences.md`, ...), bounded per file by `MemoryLimits` with a full category spilling into related numbered files (`preferences_2.md`, ...); keep `memory_list` and the Memories screen reporting per-file usage.
- Maintain plugin availability gating for Weather and Cricket tools.
- Keep the terminal's single approval rule (`TerminalAction.needsUserApproval`) shared by the chat prompt and every caller that cannot ask the user, and keep a skill hidden whenever its tool is not offered.

### UI/UX
- Continue the profile-free UI direction; keep the bottom navigation limited to Home, Chat, the mic action, Recent and Explore.
- Keep Settings categories lean (current root categories: Profile, Assistant, AI Providers, Email, WhatsApp, Permissions, Terminal, Skills, About).
- Polish chat rendering, media dialogs, notifications, and accessibility.
- Avoid reintroducing removed Profile, AI contribution panel, the old Termux terminal/Workspace/editor screens, Storage/Preferences settings pages, or deprecated menu entries. The PRoot terminal's management screen (Settings → Terminal → Manage Terminal) is the only terminal UI.

### Cloud and data
- Maintain `supabase/migrations/*.sql`: `public.users` holds account state (premium, offer window, banned, balance, discount, points) with an auth signup trigger; `settings_backups` holds explicit settings + memory snapshots; all other Supabase app tables are dropped.
- Local SQLite remains the source for Recent chats, reminders, settings and memories; nothing syncs in the background.
- Complete any explicit Firebase → Supabase data migration workflow as a separate, secure import; never put service-role keys in the app.
- Keep local database names compatible through `LegacyDatabaseFiles` rename handling.

### Release and engineering
- [ ] Wire crash/error reporting: `NairaApp.kt:96` has a TODO to forward startup errors to Crashlytics/Sentry once integrated.
- [ ] Move the hardcoded `IMGBB_API_KEY` in `core/config/Enviroment.kt` into `local.properties`/BuildConfig or server-side configuration and rotate the exposed key.
- [ ] Expand CI beyond the debug APK build: run unit tests and lint on pull requests.
- [ ] Keep `AGENTS.md` file/class catalog synchronized with added, renamed, or deleted files.
- [ ] Maintain unit test coverage for new tools, providers, parsing, and state transitions.

## 5. Verification Baselines

Before closing a planned version:

1. Run relevant unit tests: `./gradlew :app:testDebugUnitTest :speech:testDebugUnitTest :onnx:testDebugUnitTest`.
2. Compile the app: `./gradlew :app:assembleDebug`.
3. Confirm `docs/planning/VERSION.md`, `plans.md`, and `app/build.gradle.kts` agree on the current version name/code.
4. Update the `AGENTS.md` catalog if files, classes, or architecture responsibilities changed.

Known gap on the current baseline: seven `SpokenSpeechTrackerTest` tests fail. They encode sentence-boundary rules (trailing whitespace after a terminator, the Bangla danda `।`) that `SpokenSpeechTracker` does not implement. This predates the terminal work and is unrelated to it, but it should be resolved before a release is signed off.
The terminal's own behaviour on a real device (PRoot executing the rootfs on Android 10+) is not covered by unit tests; verify it once on hardware after installing an environment. The same goes for full access: confirm on an Android 11+ device that granting the storage permission mounts the device's shared storage read/write at `/mnt/shared`, and that Sandbox back on makes it unreachable and stops running jobs.
