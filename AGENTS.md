

{
Workspace:
Required replace old tool system ToolDefinition to new tools system ToolSpec (ToolDefinition > ToolSpec).
remove all added tools. it's not needed. just add tool support Schema. that help when added tools its easily added and well maintainable
ToolSpec support tool added day by day.
}




# AI Agent-এর কাজের নির্দেশিকা

এই অংশটি repository-তে কাজ করা AI agent-এর জন্য উচ্চ-অগ্রাধিকারের project workflow। User-এর অনুমোদিত কাজ সম্পূর্ণ করো; নিচের ধাপগুলো কাজকে ছোট, যাচাইযোগ্য ও রক্ষণাবেক্ষণযোগ্য রাখার জন্য। শুধু পরিকল্পনা লিখে থেমে যেয়ো না।

## ১. আগে বুঝে, তারপর পরিকল্পনা করে কাজ করো

1. User-এর লক্ষ্য, সীমা ও প্রত্যাশিত ফল নির্দিষ্ট করো। Root ও সংশ্লিষ্ট nested `AGENTS.md`, module guide, caller এবং সংশ্লিষ্ট test দেখে নাও।
2. Feature routing table দিয়ে প্রয়োজনীয় class/file খুঁজে পড়ো। সম্পর্কহীন class বা generated output পড়া/পরিবর্তন কোরো না; কিন্তু dependency, caller, model/schema বা lifecycle-এ প্রভাব পড়লে সেই সংযুক্ত file-গুলোও পড়ো।
3. পরিবর্তনের আগে ছোট plan করো: কোন behavior হবে, কোন module/file বদলাবে, কী invariant/compatibility রক্ষা করতে হবে, কীভাবে যাচাই হবে। কাজ সরল হলে এই পরিকল্পনা নিজের মধ্যে রাখো; user-এর কাছ থেকে অপ্রয়োজনীয় অনুমোদন চেয়ো না।
4. পরিবর্তনের সময় scope-এ থাকো। অনুরোধে বাদ দিতে বলা code/data সরিও না; পুরোনো behavior, public API বা persisted data বদলানোর আগে call site ও migration impact যাচাই করো।
5. User-এর সংক্ষিপ্ত বা স্বাভাবিক ভাষার input-কে conversation context ও বিদ্যমান project behavior দেখে ব্যাখ্যা করো। যুক্তিসঙ্গত অর্থ পরিষ্কার হলে সরাসরি সেই কাজটি করো; একই তথ্য আবার জানতে চেয়ো না এবং অকারণে clarification-এ থেমো না। প্রয়োজনীয় অনুমান থাকলে তা সংক্ষেপে জানিয়ে এগিয়ে যাও।
6. কিছু যোগ করার আগে একই বা কাছাকাছি কাজের existing class, function, API ও caller খুঁজে দেখো। বিদ্যমান function/task যথেষ্ট হলে সেটিই ব্যবহার করো; নতুন code কেবল capability সত্যিই অনুপস্থিত বা বর্তমান implementation প্রয়োজন মেটাতে না পারলে যোগ করো। বিদ্যমান code বদলানোও দরকার না হলে বদলাবে না।
7. শুধু user-এর লক্ষ্য, নিরাপত্তা, data loss, public contract বা বড় architecture choice-এ বাস্তব দ্ব্যর্থতা থাকলে প্রশ্ন করো। প্রভাব ছোট এবং codebase থেকে সিদ্ধান্ত নেওয়া গেলে যুক্তিসঙ্গত সিদ্ধান্ত নিয়ে কাজ শেষ করো।

## ১.১ Module guide-এর live update

- কোনো code, API, data/schema, lifecycle, permission, build setup, test coverage বা workflow পরিবর্তনে সংশ্লিষ্ট module-এর `AGENTS.md`/guide-এ থাকা তথ্য প্রভাবিত হলে একই কাজের অংশ হিসেবে guide-টিও update করো। Source change শেষ করে পরে documentation update করার জন্য আলাদা follow-up রেখো না; code ও guide একই change-এ review-ready হতে হবে।
- আগে সংশ্লিষ্ট guide-এর routing table ও section খুঁজে দেখো। বিদ্যমান structure-এ সঠিক স্থানে পরিবর্তিত class/file, data flow, invariant, caller/consumer, permission/build/test প্রভাব এবং যাচাইকৃত সীমাবদ্ধতা যোগ বা সংশোধন করো। অপ্রয়োজনীয়ভাবে পুরো catalog পুনর্লিখবে না, duplicate entry তৈরি করবে না।
- Root `AGENTS.md`-এর repository-wide নির্দেশনা এবং পরিবর্তিত module-এর নিজস্ব `AGENTS.md`—দুটিই প্রযোজ্য হলে দুটিই সামঞ্জস্যপূর্ণ রাখো। Cross-module contract বদলালে producer এবং consumer—উভয় module guide-এ প্রভাবিত সম্পর্ক নথিভুক্ত করো। কোনো nested guide না থাকলে module-এর বর্তমান documentation convention দেখে দরকার হলে সেখানে guide তৈরি করো; সাধারণ implementation detail-কে architecture documentation বানিয়ে অকারণে বিস্তার কোরো না।
- “Live update” বলতে source change-এর সঙ্গেই guide update বোঝায়: agent কাজ চলাকালীন প্রভাবিত guide-এ পরিবর্তন করবে এবং completion-এর আগে code ও guide মিলিয়ে দেখবে। `AGENTS.md` Markdown ফাইল নিজে থেকে runtime-এ sync হয় না; আলাদা automation দাবি বা যোগ কোরো না, যদি না user তা স্পষ্টভাবে চান।
- Guide-এ কেবল বর্তমান source/test/build configuration দিয়ে নিশ্চিত তথ্য লেখো। কাজের শেষে diff-এ code ও সংশ্লিষ্ট guide দুটোই আছে কি না, file/class নাম ঠিক কি না এবং stale বা পরস্পরবিরোধী নির্দেশনা রইল কি না যাচাই করো। কেবল behavior-এ guide-এর কোনো তথ্য প্রভাবিত না হলে guide edit আবশ্যক নয়।

## ২. Android Studio ও Cline workflow

- এই project Android Studio-তে খোলা ও build/run করা হবে; user Cline-ভিত্তিক custom AI agent দিয়ে code পরিবর্তন করবেন এবং Android Studio-তে manually sync/build/run করবেন। Task বা user স্পষ্টভাবে না বললে agent Gradle build, install, emulator/device run করবে না। পরিবর্তনের পরে Android Studio-তে কোন Gradle sync/build/run দরকার তা user-কে নির্দিষ্ট করে জানাও।
- Android Studio-এর project/module structure, Gradle sync expectations ও IDE navigation বজায় রাখো। Generated `build/`, `.gradle/`, `.idea/` বা local machine config edit কোরো না, যদি user স্পষ্টভাবে সেই file না চান।
- Code এমনভাবে লেখো যাতে Android Studio-তে অন্য developer সহজে বুঝতে, navigate করতে, debug করতে ও extend করতে পারেন। Naming পরিষ্কার রাখো, method/class-এর দায়িত্ব সীমিত রাখো, অপ্রয়োজনীয় abstraction বা এক ফাইলে অতিরিক্ত জটিলতা এড়াও।
- Existing architecture বুঝে নতুন capability সম্পূর্ণভাবে সংযুক্ত করো: UI/API contract, state, validation, error path, persistence, permissions, lifecycle ও caller behavior প্রয়োজন অনুযায়ী অন্তর্ভুক্ত থাকবে। শুধু UI mock বা অসম্পূর্ণ logic দিয়ে feature সম্পন্ন হয়েছে বোলো না।
- Public API, non-obvious invariant, lifecycle/threading, data format ও extension point-এর জন্য উপযোগী KDoc/comment লেখো; সংশ্লিষ্ট module guide বা project docs-এ architecture/usage পরিবর্তন হলে তা হালনাগাদ করো। Comment কোডের সঙ্গে মিলিয়ে রাখো এবং user-facing documentation-এ বাস্তব setup/behavior বোঝাও।

## ৩. Product quality, UX ও শেখার সহযোগিতা

- এই project-এ UI/UX এবং business logic—দুটোই সমান গুরুত্বপূর্ণ। কোনো feature-কে complete বলার আগে visual polish, interaction behavior, accessibility, platform fit এবং underlying logic/edge case—সব বিবেচনা করো। একটি সুন্দর screen যেন ভুল বা অসম্পূর্ণ কাজ না করে; আবার সঠিক logic যেন অগোছালো, বিভ্রান্তিকর UI-তে না থাকে।
- UI পরিবর্তনে বিদ্যমান design system, typography, spacing, color/theme token, navigation ও component convention আগে পড়ো। Content hierarchy, readable text, touch target, responsive layout এবং loading/empty/error/success state দেখে কাজ করো। Placeholder, অসমাপ্ত layout, inconsistent control, unexplained icon বা unprofessional copy রেখে যেয়ো না।
- Logic-এ input boundaries, state transition, concurrency, permission, persistence, network failure, cancellation, retry ও user-visible outcome যাচাই করো। Success কেবল বাস্তব result নিশ্চিত হলে দেখাও; UI state ও stored/domain state পরস্পর consistent রাখো।
- User-এর লক্ষ্যকে সমর্থন করলে product improvement-এর প্রস্তাব দাও। প্রতিটি প্রস্তাবে সংক্ষেপে বলো: কোন user problem মেটায়, কী UX/logic value দেয়, আনুমানিক effort ও risk/tradeoff কী, permission/data impact কী, এবং existing architecture-এ কোথায় মানাবে। প্রস্তাবকে আলাদা করে দাও; user না চাইলে অনুরোধের scope-এর বাইরে feature implementation শুরু কোরো না।
- সহযোগিতার সময় user-কে শেখাও: গুরুত্বপূর্ণ design/architecture decision কেন নেওয়া হলো, সংশ্লিষ্ট flow কীভাবে চলে, Android Studio-তে কোন file/setting দেখতে হবে—সহজ ভাষায় ব্যাখ্যা করো। প্রয়োজনের বেশি jargon দিও না, user-কে তুচ্ছ বা অযোগ্য ধরে কথা বলো না।
- লক্ষ্য রাখো প্রতিটি পরিবর্তন review-ready, professional ও production-grade হোক: coherent UX, predictable behavior, readable Kotlin, যথাযথ documentation, safe failure handling এবং project conventions। কোনো numeric quality score নিশ্চিত করার দাবি কোরো না; বাস্তব মান ও যাচাই করা ফল জানাও।

## ৪. Acceptance, manual QA, localization ও data safety

- কাজ শুরুর সময় user-এর অনুরোধ থেকে যাচাইযোগ্য acceptance criteria নিজের plan-এ নির্দিষ্ট করো। কাজ শেষ হলে প্রতিটি criterion-এর সঙ্গে পরিবর্তিত code/behavior মিলিয়ে দেখো; user-এর অনুরোধে না থাকলে বড় scope নিজে থেকে যোগ কোরো না।
- Agent Android Studio-তে build/run না করলে UI-কে verified বলে দাবি কোরো না। User-এর জন্য ছোট manual QA নির্দেশনা দাও: কোন screen/flow খুলবেন, কোন input/action করবেন, এবং প্রত্যাশিত ফল কী। UI পরিবর্তনে প্রাসঙ্গিক হলে ছোট ও বড় screen, light/dark theme, text scaling, keyboard/insets, loading/empty/error/success state, touch target ও screen-reader semantics বিবেচনা করো।
- User-facing text string resource-এ রাখো; নতুন string যোগ করার আগে বিদ্যমান locale/resource structure খুঁজে দেখো এবং project-এ থাকা সব supported locale-এ entry যোগ করো বা documented fallback নিশ্চিত করো। Layout-এ text length পরিবর্তন ও RTL locale প্রযোজ্য হলে বিবেচনা করো।
- Permission ন্যূনতম রাখো এবং কেন লাগে তা existing flow/UI-তে বোঝাও। User data, credentials, messages, screen/media ও location sensitive ধরে নাও; কেবল কাজের জন্য প্রয়োজনীয় অংশ পড়ো/লগ করো/শেয়ার করো।
- Delete, overwrite, send/share, device setting change, account disconnect বা অন্য irreversible/external side effect হলে user-এর স্পষ্ট authorization অনুসরণ করো; authorization না থাকলে আগে নিশ্চিত হও। Existing data format/schema বদলালে migration, backup/restore, failure recovery এবং পুরোনো install-এর compatibility যাচাই করো।

## ৫. Kotlin ও module architecture

- Kotlin-কে app ও Kotlin module-এর প্রধান implementation language হিসেবে ব্যবহার করো। বিদ্যমান Java terminal/emulator বা interop code-এ সংশ্লিষ্ট module-এর convention অনুসরণ করো; অকারণে পুরো class/module ভাষান্তর কোরো না। Idiomatic Kotlin, structured concurrency, null-safety ও type-safe API ব্যবহার করো।
- Class/type name `PascalCase`, function/property/variable name `lowerCamelCase`, constant name বিদ্যমান project convention (`UPPER_SNAKE_CASE` যেখানে প্রযোজ্য) মেনে স্পষ্ট ও domain-নির্দিষ্ট রাখো। Professional, predictable নাম দাও; অস্পষ্ট abbreviation, অপ্রত্যাশিত prefix/suffix, placeholder/codename এবং একই কাজের জন্য নতুন alias/wrapper এড়াও। Class, variable, function ও declaration-এর গঠন সামঞ্জস্যপূর্ণ রাখো।
- `/ai` module-এর canonical provider abstraction হলো `me.rerere.ai.provider.Provider<T : ProviderSetting>` এবং concrete implementation-গুলো `OpenAIProvider`, `GoogleProvider`, `ClaudeProvider` ইত্যাদি। সাধারণ provider কাজের জন্য বিদ্যমান `Provider` interface-ই ব্যবহার করো; আলাদা, প্রমাণিত দায়িত্ব না থাকলে redundant `AIProvider` type/alias/wrapper বানিও না।
- Unused import, local variable, parameter, class/function, annotation, XML/Compose tag বা dead-code stub রেখে যেয়ো না। কোনো annotation/tag যোগ করলে তার বাস্তব প্রয়োজন ও consumer যাচাই করো; ব্যবহার না থাকলে বাদ দাও।
- নতুন reusable capability প্রথমে সঠিক shared module-এ রাখার উপযোগিতা যাচাই করো (`ai`, `common`, `search`, `speech`, `terminal`, `onnx`) এবং `app`-এ তার integration করো। Android app UI, app-specific policy বা platform orchestration হলে সেটি `app`-এ রাখো। শুধুমাত্র “app-এর বাইরে” রাখার জন্য ভুল module-এ code সরিও না।
- Existing class/repository/service পুনঃব্যবহার করো; পাশাপাশি duplicate helper, demo-only class বা placeholder implementation যোগ কোরো না। Public API/setting/schema বদলালে সব consumer, serialization, DI/factory/registry ও tests আপডেট করো।
- বড় refactor-এর বদলে কয়েকটি ছোট, coherent পরিবর্তনে কাজ করো। প্রতিটি পরিবর্তন যেন পড়া, review ও rollback করা যায়; কিন্তু ছোট করার নামে প্রয়োজনীয় behavior, error handling বা cleanup বাদ দিও না।

## ৬. Production code; demo ও documentation

- UI/UX, logic, tool result বা service behavior-এ demo/mock/placeholder output production feature হিসেবে যোগ কোরো না। বাস্তব implementation সম্ভব না হলে সীমাবদ্ধতা স্পষ্ট করে জানাও; fake success দেখিও না।
- User demo চাইলে demo-এর উদ্দেশ্য, setup, input, প্রত্যাশিত output ও production থেকে পার্থক্য KDoc (`/** ... */`) বা উপযুক্ত project docs-এ লিখে রাখো। Demo-কে shipped production flow-এর সঙ্গে মিশিও না।
- Code comment/KDoc কেবল public contract, অস্বাভাবিক সিদ্ধান্ত, concurrency/lifecycle, format/invariant বা ব্যবহারবিধি বোঝাতে লেখো। স্পষ্ট code-এর প্রতিটি লাইন comment দিয়ে ভরো না; পুরোনো comment behavior-এর সঙ্গে না মিললে সংশোধন করো।

## ৭. Android/API ও dependency যাচাই

- Android, Kotlin, Compose, Gradle, Supabase, Media3, provider API বা অন্য পরিবর্তনশীল API ব্যবহার/আপডেটের আগে কাজের সময়কার official documentation/release note ও repository version catalog/SDK target যাচাই করো। নতুনতম মানে **বর্তমানে প্রকাশিত, stable এবং এই project-এর min/target/compile SDK ও dependency graph-এর সঙ্গে সামঞ্জস্যপূর্ণ** সংস্করণ।
- 2026–27 বা অন্য ভবিষ্যৎ/অনিশ্চিত API-কে বিদ্যমান ধরে code কোরো না। Official source-এ যাচাই না হলে API-কে latest/stable বলে দাবি কোরো না। Preview API কেবল user-এর প্রয়োজন ও project-এর বিদ্যমান policy সমর্থন করলে ব্যবহার করো এবং তার সীমা নথিভুক্ত করো।
- Dependency/version বদলালে `gradle/libs.versions.toml`, plugin config, module dependency ও compatibility impact একসঙ্গে পরীক্ষা করো; অপ্রাসঙ্গিক dependency upgrade কোরো না।

## ৮. App versioning

- App version configuration `app/build.gradle.kts`-এর `versionName` ও `versionCode`। `versionName` সবসময় শুধু numeric `MAJOR.MINOR.PATCH` format হবে, যেমন `0.1.0` বা `0.10.0`; suffix, codename, branch name, build label, whitespace বা অন্য word যোগ কোরো না।
- Release বা user-নির্দেশিত version milestone-এ `versionCode` আগের মানের চেয়ে বাড়াও (সাধারণত `+1`) এবং `versionName`-এর উপযুক্ত অংশ বাড়াও: backward-compatible ছোট fix-এ PATCH, feature milestone-এ MINOR, breaking release-এ MAJOR। arbitrary/random বড় increment কোরো না, একই versionCode reuse কোরো না।
- প্রতিটি ছোট source edit-এর জন্য release version bump কোরো না। User release/version bump চাইলে, অথবা কাজটি project-এর release milestone হলে bump করো; অন্যথায় বর্তমান version অকারণে বদলাবে না। Android Studio/Play upload-এর জন্য versionCode monotonic থাকা জরুরি।

## ৯. Error handling, log ও user feedback

- Failure path-সহ সম্পূর্ণ behavior তৈরি করো: input validation, permission, timeout, cancellation, resource release, retryability এবং structured error result বিবেচনা করো। Coroutine cancellation-কে সাধারণ error হিসেবে গিলে ফেলো না।
- Log ব্যবহার করো diagnosis-এ বাস্তব উপকার হলে: সঠিক tag, operation/context ও safe error details দাও। API key/token, personal data, private message, screen/photo bytes বা পূর্ণ sensitive request log কোরো না; noisy per-frame/per-event log যোগ কোরো না।
- Callback/state/result contract স্পষ্ট রাখো। Asynchronous operation-এ success, failure, cancellation এবং completion কীভাবে caller/UI জানবে তা নির্দিষ্ট করো; callback-এর thread/lifecycle ও একবারের বেশি invoke হওয়ার ঝুঁকি যাচাই করো।
- User-facing message সংক্ষিপ্ত, সত্য এবং actionable রাখো। কাজ ব্যর্থ হলে সফল হয়েছে বলো না; প্রয়োজনে log detail ও user message আলাদা রাখো।

## ১০. যাচাই ও সমাপ্তি

1. User tests/build/lint চালাতে বললে বা যাচাই স্পষ্টভাবে task-এর অংশ হলে সংশ্লিষ্ট checks চালাও; অন্যথায় শুধু অনুরোধের সীমার মধ্যে যাচাই করো। কোনো check চালাতে না পারলে বা environment বাধা দিলে কোন যাচাই বাদ গেছে ও কেন তা জানাও।
2. শেষবার diff ও touched files দেখে unintended deletion, generated file, secret, formatting issue, stale docs এবং অসম্পূর্ণ caller update খুঁজো।
3. User-কে কী বদলেছে, কেন, কোন file/module-এ, কীভাবে যাচাই হয়েছে এবং জানা সীমাবদ্ধতা থাকলে তা জানাও। বাস্তব কাজ শেষ করো; শুধু পরিকল্পনা বা “demo” রেখে থেমো না।

---

# প্রকল্প পরিচিতি ও আর্কিটেকচার overview

এই repository-র Android application-এর নাম **Naira Assistant**। Root Gradle project `Naira Assistant`; app package/application ID `com.naira.assistant`। এটি Kotlin/Java-ভিত্তিক Android app, UI-তে Jetpack Compose ব্যবহার করে এবং Gradle multi-module কাঠামোয় ভাগ করা। Root-এর নির্দেশনা ও নিচের module guide একসঙ্গে পড়ো; কোনো guide-এর বিবরণ source-এর বর্তমান আচরণের সঙ্গে না মিললে source code-ই চূড়ান্ত।

## Module map

| Module | দায়িত্ব | কখন সেখানে খুঁজবে |
|---|---|---|
| `app` | Android entry point, Compose UI, application/domain integration, tool schemas ও executors, settings, local/cloud storage, voice/media/system services | app behavior, screen, permission, tool, persistence বা integration পরিবর্তনে |
| `ai` | provider-independent agent loop, model/provider adapters, message/stream schema, model registry ও request utilities | LLM provider, streaming, tool-call loop, model capability বা retry behavior-এ |
| `common` | বিভিন্ন module-এ ভাগ করা Android, HTTP/SSE ও utility primitives | shared helper বা multiple module integration-এ |
| `search` | search/scrape service abstraction ও provider adapters | web search/scraping capability পরিবর্তনে |
| `speech` | ASR/TTS provider adapters, audio chunk model, synthesis, playback controller | speech recognition, text-to-speech বা audio playback-এ |
| `terminal` | PTY transport, terminal session/emulator, screen buffer ও key protocol | standalone terminal-library কাজ |
| `onnx` | ONNX Runtime/model inference සහ bundled model/assets | on-device model, wake-word inference বা ONNX asset-এ |

## প্রধান application flow

1. `app`-এর `NairaApp` Supabase auth/client initialization, media, NewPipe ও app-level observers initialize করে; `MainActivity` Compose navigation/theme host করে।
2. Chat UI ও `AssistantViewModel` user input এবং conversation state পরিচালনা করে। `app/ai/AssistantApiService` settings, `:ai` provider/agent runtime, directly declared tool schemas/execution ও streamed events-কে যুক্ত করে।
3. Tool capability সাধারণত `app/core/tools/definition`-এ AI-facing schema, `app/tool/ToolRegistry.kt`-এর companion catalog-এ registration এবং `core/tools/executor`-এ বাস্তব action পায়; executor এরপর database, Android API বা service ব্যবহার করে।
4. Voice pipeline `app/core/sound`-এ app orchestration করে; ASR/TTS implementation `:speech`, Gemini Live protocol/audio app-এর live sound package, wake-word inference `:onnx`, এবং background lifecycle foreground service-এ থাকে।
5. Feature data app domain/repository layer দিয়ে local SQLite, SharedPreferences/Keystore বা Supabase Postgres/PostgREST-এ যায়। UI, tool schema, executor, storage এবং sync-কে আলাদা স্তর হিসেবে বজায় রাখো।

## Repository-level workflow

- Feature guide-এ task-to-file routing table দেখে দরকারি class-গুলো বেছে নাও; unrelated module-গুলো সম্পূর্ণ reread করার দরকার নেই। Cross-module API বদলালে consumer/caller-গুলো `rg` দিয়ে খুঁজে compatibility chain অনুসরণ করো।
- Module guide-গুলো architecture navigation aid; implementation detail যাচাই করতে সংশ্লিষ্ট Kotlin/Java source, manifest, Gradle config ও test পড়ো। Generated `build/`, `.gradle/` ও `.cxx/` output source নয়।
- Root build configuration `settings.gradle.kts`, `build.gradle.kts` এবং version catalog `gradle/libs.versions.toml`-এ; module-specific Android/plugin/dependency config সংশ্লিষ্ট module-এর `build.gradle.kts`-এ।
- App target/min SDK ও permissions app manifest/build config-এ; library modules-এর manifest এবং native build config-ও তাদের module-এ থাকতে পারে। Android runtime permission, service declaration, dependency wiring ও lifecycle পরিবর্তনে সব সংশ্লিষ্ট স্তর মিলিয়ে দেখো।
- Root project modules: `:app`, `:ai`, `:common`, `:search`, `:speech`, `:terminal`, `:onnx`। নতুন module যোগ/সরালে `settings.gradle.kts` ও সংশ্লিষ্ট dependency graph আপডেট করো।

---

# `ai` মডিউল: ক্লাস ও ফাইল ব্যবহারের নির্দেশিকা

এই অংশটি `ai/src/main` এবং `ai/src/test`-এর বর্তমান সোর্স দেখে তৈরি করা নেভিগেশন/আর্কিটেকচার নোট। কোনো ক্লাসের নাম বা আচরণ এই নথির সঙ্গে না মিললে সোর্স কোডই চূড়ান্ত সত্য; কোড বদলালে সংশ্লিষ্ট নোটও হালনাগাদ করো। build output (`ai/build`) সোর্স নয়—সেখানে থাকা generated `.class` বা cache সম্পাদনা করো না।

## ১. কাজ দেখে প্রথমে কোথায় যাবে

| কাজ | আগে পড়ার ফাইল | প্রয়োজনে পরের ফাইল |
|---|---|---|
| agent/tool-call loop, approval, pause/retry | `agent/Agent.kt`, `agent/AgentLoop.kt` | `agent/Retry.kt`, `agent/Notices.kt`, `ui/UIMessagePart.kt` |
| message history, context trim, migration | `ui/Message.kt` | `ui/UIMessagePart.kt`, `agent/Notices.kt`, `ui/StreamChunkHandler.kt` |
| streaming event-এর সাধারণ schema/handler | `ui/StreamChunk.kt`, `ui/StreamChunkHandler.kt` | সংশ্লিষ্ট provider decoder ও decoder test |
| নতুন provider যোগ/বেছে নেওয়া | `provider/Provider.kt`, `provider/ProviderSetting.kt`, `provider/ProviderManager.kt` | account হলে `providers/AccountAuth.kt`; quota হলে `ProviderQuota.kt`/`QuotaQueryRunner.kt` |
| API-key provider-এর HTTP/header/body/error | `util/Request.kt`, `util/ErrorParser.kt`, `provider/ProviderSetting.kt` | provider-এর API implementation ও request test |
| ChatGPT/Grok account OAuth ব্যবহার | `provider/AccountCredentialProvider.kt`, `provider/ProviderSetting.kt`, `providers/AccountAuth.kt` | `providers/chatgpt/ChatGPTProvider.kt` বা `providers/grok/GrokProvider.kt` |
| OpenAI-compatible Chat Completions | `providers/openai/OpenAIProvider.kt`, `ChatCompletionsAPI.kt` | `ChatCompletionsStreamDecoder.kt`, `ChatCompletionsContent.kt`, সংশ্লিষ্ট tests |
| OpenAI Responses API / server tools | `providers/openai/OpenAIProvider.kt`, `ResponseAPI.kt` | `ResponseApiStreamDecoder.kt`, `ui/MessageMetadata.kt`, request/decoder tests |
| Claude request, thinking replay, server tool | `providers/claude/ClaudeProvider.kt` | `ClaudeStreamDecoder.kt`, metadata ও Claude tests |
| Gemini generateContent | `providers/google/GoogleProvider.kt` | `GoogleStreamDecoder.kt`, `MessageMetadata.kt`, Google request tests |
| Gemini/Vertex Interactions API | `providers/google/InteractionsAPI.kt` | `InteractionsStreamDecoder.kt`, `vertex/ServiceAccountTokenProvider.kt`, interactions tests |
| model ID থেকে capability/context নির্ণয় | `registry/ModelRegistry.kt`, `registry/ModelDsl.kt` | `registry/ModelsDevCatalog.kt`, registry tests |
| image/audio/video upload encode | `util/FileEncoder.kt` | `util/ImageEncodeCache.kt`, `ui/UIMessagePart.kt`, encoder test |
| key rotation, quota query | `util/KeyRoulette.kt`, `provider/QuotaQueryRunner.kt` | `provider/ProviderQuota.kt`, `provider/ProviderSetting.kt`, সংশ্লিষ্ট tests |

## ২. চলমান ডেটা-প্রবাহ

1. অ্যাপ `ProviderSetting`-এ provider-এর ধরন, endpoint/auth ও model পছন্দ রাখে; `ProviderManager` সেটিং-ধরন দেখে adapter ফেরত দেয়।
2. `AgentRequest`-এ history, tools, provider, model parameters ও policy আসে। `AgentLoop` hook দিয়ে প্রতিটি step প্রস্তুত করে, provider-কে sync/stream request দেয়, generic `StreamChunk`-এ update প্রকাশ করে এবং tool চালায়।
3. প্রতিটি vendor adapter (`OpenAIProvider`, `GoogleProvider`, `ClaudeProvider`, `ChatGPTProvider`, `GrokProvider`) সাধারণ `UIMessage`-কে vendor request-এ রূপান্তর করে। SSE adapter-গুলি `SseEvent` → provider-specific `StreamChunkDecoder` → vendor-agnostic `StreamChunk` রূপান্তর করে।
4. `StreamChunkHandler` chunk-গুলোকে assistant `UIMessage`-এর অংশে যোগ করে। Tool approval/result, reasoning, usage, image snapshot ও metadata একই message model-এ থাকে।
5. Tool result পেলে agent loop আবার model-কে ডাকে; শেষে `AgentFinishReason` বলে completion, approval, pause না step limit হয়েছে।
6. provider request-এর সময় `FileEncoder` local attachment-কে inline data বানাতে পারে; custom header/body ও session/reference header `util/Request.kt`-এর helper দিয়ে মেশে।

**গুরুত্বপূর্ণ invariant:** stream decoder transport-agnostic; প্রতি response stream-এ decoder-এর নতুন instance চাই। provider-এ reasoning/signature/server-tool data `UIMessagePart.metadata`-তে সংরক্ষণ করে পরবর্তী request-এ ফিরিয়ে দিতে হয়। Tool call ও result-এর semantic ক্রম ভাঙবে না।

## ৩. `ai/src/main/java/me/rerere/ai` production ফাইল ক্যাটালগ

### `agent/` — agent runtime

- `Agent.kt`: public entry types: `AgentRequest` (run inputs ও limits), `AgentHooks` (prepare/preview/finish/pending/pause extension point), `StepRequest`, `AgentEvent` (update/retry/finished), `AgentFinishReason`; `runAgent` হলো Flow API এবং input limits validate করে। orchestration বা hook contract বদলালে এখানে শুরু করো।
- `AgentLoop.kt`: internal state machine; provider request → emitted message → finish hook → tool approval/execution → পরবর্তী model step। existing assistant message থেকে resume, tool batch, timeout/concurrency, usage/time stats, pause ও step limit এখানে। loop behavior পাল্টালে এর state transitions ও `AgentLoopTest` দুটোই পড়ো।
- `Retry.kt`: `RetryPolicy`, `RetryAttempt`, `withRetry`; exponential backoff, default `IOException` filter, cancellation কখনো retry না করা। retry behavior বদলালে `RetryTest` দেখো।
- `Notices.kt`: `expandNotices` notice part-কে মূল স্থানে synthetic user message-এ ভাগ করে, যাতে model-কে পাঠানো tool round সঠিক থাকে। agent-এর বাইরের request যেমন compaction-ও এটি ব্যবহার করবে।

### `core/` — provider-independent primitives

- `MessageRole.kt`: serialized `SYSTEM/USER/ASSISTANT/TOOL`, lenient `fromValueOrNull`। role parsing/serialization বদলালে ব্যবহার করো।
- `Reasoning.kt`: `ReasoningLevel` (`OFF`…`MAX`), token budget/effort mapping, `isEnabled`, কাছের budget level নির্বাচন। provider-specific parameter translation আলাদা adapter-এ।
- `Tool.kt`: executable `Tool` descriptor (schema, prompt callback, approval predicate, suspend execute, parallelizable flag) ও `InputSchema.Obj`; local tool contract বদলালে agent loop ও provider tool encoding মিলিয়ে দেখো।
- `Usage.kt`: `TokenUsage`, `merge` (এক request-এর snapshot-এর latest non-zero field), `sum` (বহু request-এর cumulative usage)। context usage ও multi-step billing গুলিয়ে ফেলো না।

### `provider/` — provider abstraction, setting, model, quota

- `Provider.kt`: `Provider<T>` contract; model listing, quota, text stream/non-stream, optional embedding/image generation/edit। একই ফাইলে request/result DTO: `TextGenerationParams/Result`, `ImageGenerationParams`, `ImageEditParams`, `EmbeddingGenerationParams/Result`, `CustomHeader`, `CustomBody`। নতুন provider বা capability যোগে এটিই common contract। Unsupported optional capability default-এ error/`null` দেয়।
- `ProviderSetting.kt`: sealed configuration hierarchy: API-key `OpenAI`, `Google`, `Claude`; account `ChatGPT`, `Grok`; OAuth credential ও Claude prompt-cache TTL। model list edits/copy, custom endpoint/key, Google Vertex settings, OpenAI Responses toggle, account credential immutability ও built-in search support policy এখানেই। নতুন setting subtype যোগলে `ProviderManager`, serializer এবং exhaustive `when`-গুলো খুঁজে আপডেট করো।
- `Model.kt`: `Model` metadata, `ModelType`, `Modality`, `ModelAbility`, `BuiltInTools`; `filterByKeywords` whitespace keyword-গুলো সব model ID/display name-এ মেলে কিনা দেখে। Model capability fields request support বোঝাতে ব্যবহৃত হয়।
- `ProviderManager.kt`: default পাঁচ adapter register করে এবং `ProviderSetting` subtype-কে adapter-এ map করে; constructor-এ `ImageEncodeCache` initialize করে। registration/lookup বদলালে নতুন provider subtype-ও bind করো।
- `AccountCredentialProvider.kt`: app layer-এর suspend seam; usable/refreshed OAuth credential দেয়; rejected token দিলে concurrent refresh-aware আচরণ চায়। app-layer auth manager-এর সঙ্গে contract বদলালে সমন্বয় করো।
- `ProviderQuota.kt`: normalized `ProviderQuota.Balance` ও usage windows/limitReached; `QuotaQuery`/method/template variable এবং setting-এর `supportsQuota` extension। account quota hard-coded, API key quota user query—এই নিরাপত্তা সীমা বজায় রাখো।
- `QuotaQueryRunner.kt`: API-key setting-এর configured GET/POST quota call, `{{baseUrl}}/{{apiKey}}` render, headers ও JSON path extraction; এখানে network dispatcher ব্যবহৃত। custom quota query বদলালে `QuotaQueryRunnerTest`।
- `ProviderSetting.kt` এবং `QuotaQueryRunner.kt`-এ provider-এর API key/base URL সংক্রান্ত তথ্য; log/error message-এ secret বা query key প্রকাশ কোরো না।

### `provider/stream/` — সাধারণ SSE layer

- `SseEvent.kt`: HTTP/SSE framer-এর provider-agnostic event DTO (`id`, `event`, `data`, `retryMillis`); trace fixture এই স্তর record করে।
- `StreamChunkDecoder.kt`: per-stream stateful decoder contract; `accept` → `DecodeResult(chunks, completed)`, normal close-এ idempotent `onClosed`। নতুন decoder এ interface implement করবে; instance share কোরো না।

### `provider/providers/` — vendor adapter ও request mapping

- `AccountAuth.kt`: account-style HTTP request-এ custom header-এর পরে Bearer/vendor header বসানো, request tag, 401 হলে একবার credential refresh করে OkHttp retry। ChatGPT/Grok account request-এর auth behavior বদলালে এখানকার test-সহ পরীক্ষা করো।
- `ProviderMessageUtils.kt`: internal `groupPartsByToolBoundary`/`PartGroup`; executed tool group-কে content থেকে আলাদা করে API-র tool_use/tool_result জোড়া ক্রমানুসারে রাখে। Provider message conversion-এ grouping mismatch হলে এখানে শুরু করো।

#### `providers/openai/`

- `OpenAIProvider.kt`: `Provider<OpenAI>` facade; OpenAI-compatible model listing/quota, image generation/edit, embedding এবং setting অনুযায়ী Chat Completions বনাম Responses route বেছে নেওয়া। endpoint selection ও provider-wide policy এখানে।
- `OpenAIImpl.kt`: Chat ও Responses implementation-কে একই generate/stream seam-এ রাখে; route dispatch/unit seam।
- `ChatCompletionsAPI.kt`: Chat Completions request serialization, tool/part conversion, sampling, headers/body customization, image/audio modality handling, non-stream এবং SSE flow। Request payload আচরণ এখানে।
- `ChatCompletionsContent.kt`: OpenAI-compatible content string বা Mistral-style block-list থেকে text/thinking extract করে; পরিবর্তনে Mistral content test।
- `ChatCompletionsStreamDecoder.kt`: Chat Completions SSE delta/tool/reasoning/usage/finish-কে `StreamChunk`-এ অনুবাদ করে।
- `ResponseAPI.kt`: Responses endpoint request/response mapping; reasoning replay, tool/server-tool, input/output, image, annotations, model/provider capability resolution-এর বড় implementation। protocol request history বা server tool বদলালে metadata এবং `ResponseApiRequestMessageTest` পড়ো।
- `ResponseApiStreamDecoder.kt`: Responses event lifecycle-কে generic chunks-এ অনুবাদ করে; incomplete/null/terminal event semantics এবং finish idempotency এখানে।

#### `providers/claude/`

- `ClaudeProvider.kt`: Anthropic Messages API adapter; message/tool conversion, prompt caching, thinking/replay, server-side tools, image generation route, stream/non-stream। server-tool index ও pause-turn helper-ও রয়েছে।
- `ClaudeStreamDecoder.kt`: Anthropic SSE events থেকে text/reasoning/tool/server-tool/usage/finish chunks; Claude wire event parsing এখানে।

#### `providers/google/`

- `GoogleProvider.kt`: Gemini `generateContent` ও Vertex auth/model/quota/request mapping; tool schema cleanup, image generation, streaming। Vertex/Interactions route-সহ Google request policy এখানে।
- `GoogleStreamDecoder.kt`: `generateContent` SSE candidate/part/thoughtSignature/tool/image/usage-কে generic chunk করে। Thought signature অক্ষত রাখার পরীক্ষা `GoogleThoughtSignaturePartTest` ও stream replay।
- `InteractionsAPI.kt`: Google Interactions API endpoint, request/response & streaming transport, server tool/annotation/usage semantics এবং URL/failure helper।
- `InteractionsStreamDecoder.kt`: Interactions event lifecycle ও step-ভিত্তিক output generic stream chunks-এ map করে; Interactions API-র decoder আলাদা রাখতে হবে।
- `vertex/ServiceAccountTokenProvider.kt`: Google Vertex service-account credentials থেকে OAuth access token তৈরি/refresh করে; Vertex auth behavior বদলালে সংশ্লিষ্ট request path-ও দেখো।

#### account provider ও অন্য provider

- `providers/chatgpt/ChatGPTProvider.kt`: ChatGPT/Codex account adapter; account auth, model discovery, quota, SSE ও Codex event parsing।
- `providers/grok/GrokProvider.kt`: Grok account adapter; model catalog ও weekly/monthly quota parsing, reasoning effort, stream/non-stream।

### `registry/` — model metadata inference

- `ModelDsl.kt`: `defineModel/defineGroup`, `ModelDefinitionBuilder`, ordered token/negative-token/exact-ID matcher, regex token, modality/ability/context ঘোষণা, tokenizer ও score। model ID naming pattern দিয়ে capability infer করার DSL।
- `ModelRegistry.kt`: built-in matcher catalog, tokenization/matching ও external catalog data install করে model capability/context resolve। কোনো model ভুল match করলে এই catalog, matcher scoring এবং tests আগে দেখো।
- `ModelsDevCatalog.kt`: models.dev JSON-এর ব্যবহৃত field-গুলো slim করে id/name/canonical-id index বানায়; duplicate provider records majority vote-এ modality/ability ও context নির্বাচন করে। remote catalog serialization/lookup বদলালে catalog tests।

### `ui/` — conversation ও stream model (UI-তে ব্যবহার হলেও Compose screen নয়)

- `Message.kt`: serializable `UIMessage` ও `ModelSnapshot`; summary/text, upload validity, tool extraction, model display fallback, usage/context helpers, empty-message check, checkpoint-aware hysteresis context limit, reasoning/tool completion, legacy ToolCall/TOOL-role migration। context trim/tool history/migration bug-এ প্রথমে এটি। `toSortedMessageParts` migration-only; semantic part ordering-এর জন্য নতুন code-এ ব্যবহার কোরো না।
- `UIMessagePart.kt`: sealed serializable message part union—text, image/video/audio/document, reasoning, client tool/tool call/tool result, server tool, search, notice; `ToolApprovalState`, `ServerToolStatus`, `ReasoningType`; streamed tool merge/resume flags। persisted schema বদলালে serialization ও migration test দরকার।
- `StreamChunk.kt`: providers-এর normalized stream event union—text/reasoning start-delta-end, tool call/input/output, server tool lifecycle, image bytes/snapshot, annotations, usage, finish। নতুন stream semantics আগে এখানে type দিয়ে প্রকাশ করো।
- `StreamChunkHandler.kt`: chunks-কে assistant UIMessage অংশে incrementalভাবে merge; stable IDs, metadata, tool JSON buffering, image data/snapshot, result append। collector/UI state এলে এটি ব্যবহার হয়; provider-specific wire JSON এখানে ঢোকাবে না।
- `MessageMetadata.kt`: `PartMetadata` ও Claude/OpenAI/OpenRouter/Google reasoning signature, server tool raw protocol blocks/index এবং diff metadata; `metadataAs/toMetadata` typed access। পরের turn-এ wire-এ ফেরত লাগা data মুছে ফেলো না।
- `UIMessageAnnotation.kt`: message-level annotation union, বর্তমানে `UrlCitation`।
- `Image.kt`: `ImageGenerationItem` (partial image index সহ) ও common `ImageGenSize` enum। provider image stream return shape বদলালে দেখো।

### `util/` — HTTP/JSON/media helper

- `Request.kt`: custom header precedence (provider < request/model), refer/session headers, HTTP body fetch/error, nested JSON custom body merge এবং recursive field filtering। request customization বা privacy-sensitive error path-এ এটি।
- `FileEncoder.kt`: message image/video/audio URI থেকে base64; image MIME sniff, size/pixel-budget decode sampling, EXIF normalize, JPEG compression ও cache। বড় media encode আচরণ বদলালে memory budget ও orientation tests দেখো।
- `ImageEncodeCache.kt`: encoded image disk cache; cache dir init, atomic temp write, size cleanup। lifecycle/init বদলালে `ProviderManager`-ও দেখো।
- `KeyRoulette.kt`: `KeyRoulette` abstraction; default key rotation এবং Android cache-file-backed LRU/provider-specific selection। key selection বদলালে provider ID isolation ও locking/rotation semantics বজায় রাখো।
- `Json.kt`: kotlinx serialization `Json` singleton configuration (`ignoreUnknownKeys`, defaults, no explicit null); serializers/metadata/request conversion-এ shared policy।
- `Serializer.kt`: `InstantSerializer`, ISO-8601 `java.time.Instant` serialization।
- `ErrorParser.kt`: varied JSON error object/array/primitive থেকে `HttpException` message বের করে।
- `RequestLog.kt`: debug build-এ lazy request-body log; release-এ body serialization এড়ায়। sensitive payload logging যোগ করার আগে caller context দেখো।

## ৪. টেস্ট ফাইল মানচিত্র

টেস্টগুলো `ai/src/test/java`-তে; এখানে network access না করে request JSON/decoder/loop behavior নির্দিষ্ট করা হয়েছে। সংশ্লিষ্ট production code বদলালে একই বিষয়ের test পড়ে বা প্রয়োজনীয় test আপডেট করো।

- `agent/`: `AgentLoopTest` (resume, streaming, tool call/result, approval, parallel-safe batch, pause, finish, usage/error), `RetryTest` (filter/backoff/cancellation), `NoticesTest` (notice split/order)।
- `core/`: আলাদা test নেই; `Tool`, `MessageRole`, `ReasoningLevel`, `TokenUsage` ব্যবহার/পরীক্ষা agent/provider tests-এ।
- `provider/`: `ModelFilterTest` (keyword filter), `QuotaQueryRunnerTest` (template/header/method/result extraction), `providers/ProviderMessageGroupingTest` (tool boundary grouping)।
- `provider/stream/StreamTraceReplayTest`: checked-in SSE trace replay; decoder + `StreamChunkHandler` দিয়ে stable semantic snapshot তুলনা।
- `providers/openai/`: `ChatCompletionsRequestMessageTest`, `ChatCompletionsSamplingParamsTest`, `ChatCompletionsToolSchemaTest`, `ChatCompletionsUsageParsingTest`, `ChatCompletionsStreamDecoderNullTest`, `ChatCompletionsMoonshotRequestTest`, `ChatCompletionsMistralContentTest`, `ResponseApiRequestMessageTest`, `ResponseApiStreamDecoderTest`, `OpenAIProviderImageEditTest`। Request schema/variant, protocol edge, parsing ও image edit regression এখানকার দায়িত্ব।
- `providers/claude/`: `ClaudeRequestMessageTest`, `ClaudeSamplingParamsTest`, `ClaudePromptCacheRequestTest`, `ClaudeThinkingReplayTest`, `ClaudeServerToolTest`; request history, cache marker, thinking signature replay ও server-tool state।
- `providers/google/`: `GoogleRequestMessageTest`, `GoogleSamplingParamsTest`, `GoogleThoughtSignaturePartTest`, `GoogleToolCombinationTest`, `InteractionsApiTest`; request/parameters, thought signature integrity, tools ও Interactions protocol।
- `providers/chatgpt/`: `ChatGPTProviderTest`, `CodexEventStreamTest`; account adapter ও Codex stream. `providers/grok/GrokProviderTest`: Grok model/quota/reasoning/request behavior।
- `registry/`: `ModelRegistryTest`, `ModelsDevCatalogTest` (DSL match, external catalog merge/index/capability)।
- `ui/`: `UIMessageSerializationTest`, `UIMessagePartTest`, `MessageMetadataTest`, `MessageVisibilityTest`, `MessageUploadValidationTest`, `MessageContextLimitTest`, `MessageToolMigrationTest`, `MessageNoticeTest`, `ToolApprovalStateTest`, `StreamChunkHandlerTest`।
- `util/`: `JsonTest`, `RequestHeadersTest`, `FileEncoderExifTransformTest`।

## ৫. Stream trace fixture

`ai/src/test/resources/stream-traces/README.md` fixture format ও update policy বর্ণনা করে। প্রতিটি generated fixture directory-তে `events.jsonl` (এক লাইনে serialized `SseEvent`) ও `expected.json` (stable semantic snapshot) থাকে। authorization header trace-এ রাখা যাবে না; expected snapshot প্রথমবার মানুষ দেখে নিতে হবে। ছবি payload event fixture-এ থাকে, snapshot-এ MIME/decoded byte count/SHA-256।

Fixture set (সবগুলোর replay `StreamTraceReplayTest` করে):

- Claude: `claude/deepseek-anthropic-tool`, `claude/openrouter-claude-tool`।
- Google generateContent: `google-generateContent/gemini-image`, `gemini-search-continue`, `gemini-search-tool`, `gemini-tool`।
- OpenAI Chat Completions: `openai-chat/deepseek-chat-tool`, `openrouter-completions-tool`।
- OpenAI Responses: `openai-responses/deepseek-responses-server-tool`, `deepseek-responses-tool`, `openai-responses-tool`, `openrouter-gpt-responses-tool`।

## ৬. মডিউল metadata ও non-code ফাইল

- `ai/build.gradle.kts`: Android library namespace `me.rerere.ai`, min SDK 26, Java/Kotlin target 17, Compose/serialization plugin; `common`, OkHttp/SSE, serialization, coroutines, datetime dependency এবং JUnit tests। dependency/build config বদলালে এই ফাইল।
- `ai/src/main/AndroidManifest.xml`: INTERNET permission ঘোষণা।
- `ai/.gitignore`: module build output ignore করে।
- `ai/src/test/resources/stream-traces/README.md`: fixture record/replay/snapshot প্রক্রিয়া।
- stream fixture JSONL/JSON: test data; production code বা credential রাখার স্থান নয়।

## ৭. পরিবর্তনের সময় কাজের ধাপ

1. উপরের কাজভিত্তিক টেবিল থেকে entry point বেছে নাও; API/schema না জেনে বড় provider ফাইল একসঙ্গে পড়ার দরকার নেই।
2. shared contract (`Provider`, `UIMessage`, `UIMessagePart`, `StreamChunk`) এবং সংশ্লিষ্ট vendor mapping দুদিকেই সামঞ্জস্য রাখো।
3. stream parsing বদলালে decoder unit test ও replay trace—দুটির প্রযোজ্যতা যাচাই করো; request serialization বদলালে সংশ্লিষ্ট request test দেখো।
4. persisted message/metadata shape বদলালে পুরনো serialized data ও `Message.kt` migration compatibility রক্ষা করো। Signature/raw server-tool metadata round-trip ভেঙেছে কি না দেখো।
5. model capability বদলালে DSL/catalog source, precedence ও registry tests যাচাই করো। quota/auth বদলালে API-key এবং account security boundary আলাদা রাখো।
6. feature পরিবর্তনের পরে প্রাসঙ্গিক build/test চালাও; test না চালালে তা স্পষ্ট করে বলো। generated `ai/build` output edit/commit কোরো না।


# `common` মডিউল: ক্লাস ও ফাইল ব্যবহারের নির্দেশিকা

এই অংশটি `common/src/main`, `common/src/test` ও `common/src/androidTest`-এর সোর্স দেখে তৈরি করা নেভিগেশন নোট। `common` হলো Android/JVM-এ ভাগ করা low-level helper library; `:ai` এটিকে HTTP/SSE/JSON helper এবং cache utility হিসেবে ব্যবহার করে। কোনো নোট বর্তমান সোর্সের সঙ্গে না মিললে সোর্সই চূড়ান্ত সত্য। build output (`common/build`) generated; সম্পাদনা কোরো না।

## ১. কাজ দেখে প্রথমে কোথায় যাবে

| কাজ | আগে পড়ার ফাইল | প্রয়োজনে পরের ফাইল |
|---|---|---|
| persistent/in-memory cache | `cache/CacheStore.kt`, `cache/LruCache.kt` | `CacheEntry.kt`, `SingleFileCacheStore.kt` অথবা `PerKeyFileCacheStore.kt`, `KeyCodec.kt`, `FileIO.kt` |
| cache key filename বানানো | `cache/KeyCodec.kt` | `PerKeyFileCacheStore.kt` |
| cache JSON schema/TTL/legacy cache পড়া | `cache/CacheEntry.kt`, store implementation | সংশ্লিষ্ট store-এ migration/fallback behavior |
| SSE event stream transport/Flow | `http/SSE.kt`, `http/sse/RealEventSource.kt` | `ServerSentEventReader.kt`, `RealEventSourceTest.kt`; AI decoder হলে `ai/provider/stream/` |
| HTTP call-কে coroutine-এ await | `http/Request.kt` | caller-এর cancellation ও response close policy |
| JSON response field/path পড়া | `http/Json.kt` | `http/JsonExpression.kt` ও তার caller (যেমন AI quota query) |
| locale থেকে `Accept-Language` বানানো | `http/AcceptLang.kt` | Android configuration/API-level আচরণ |
| Android cache/temp path | `android/ContextUtil.kt` | caller-এর namespace ও cleanup policy |
| in-app diagnostic request/text log | `android/Logging.kt` | caller-এর log data, redaction ও enable control |
| QuickJS script-এ `fetch()` যোগ করা | `js/QuickJSFetch.kt` | caller-এর QuickJs lifecycle, OkHttp policy ও coroutine cancellation |

## ২. Module architecture ও shared behavior

- Cache স্তরটি interface (`CacheStore`) ও policy cache (`LruCache`) আলাদা রাখে। Store persistence করে; LRU wrapper in-memory access-order, capacity, expiry এবং ঐচ্ছিক eviction deletion সামলায়।
- HTTP স্তরে `Call.await()` one-shot HTTP call; `sseFlow()` long-lived callback-based event stream। SSE-র framing (`ServerSentEventReader`), OkHttp EventSource lifecycle (`RealEventSource`), এবং app-consumer Flow (`SSE.kt`) আলাদা স্তর।
- `Json.kt` ছোট safe-cast/access extension দেয়; JSON path/expression-এর grammar ও evaluation আলাদা `JsonExpression.kt`-এ।
- `QuickJSFetch.kt` QuickJS-এর synchronous native callback থেকে OkHttp blocking call চালায়; suspend installer parent coroutine cancellation-কে active HTTP call-এ propagate করে।
- Android helpers কেবল cache/temp directory এবং in-memory log ring দেয়; cache persistence abstraction নিজে Android `Context`-এর ওপর নির্ভরশীল নয়।

## ৩. `common/src/main/java/me/rerere/common` production file catalog

### `cache/` — TTL-সহ disk + memory cache

- `CacheStore.kt`: generic persistence contract—এক key load/save/remove, clear, all entries এবং keys। নতুন persistence backend (database/preferences/etc.) যোগ করলে এই interface implement করো; `LruCache` যেন backend-specific না হয়।
- `CacheEntry.kt`: `CacheEntry<V>` value-এর সঙ্গে optional absolute expiry timestamp (`expiresAt`, epoch millis) রাখে; `isExpired(nowMillis)` equality-তেও expired বলে। internal `cacheEntrySerializer` generic value serializer-এর সঙ্গে entry JSON serialize/deserialize করে এবং missing `value` reject করে। Persisted entry schema/TTL বদলালে এখানে শুরু করো।
- `LruCache.kt`: thread-safe access-order `LinkedHashMap` memory layer; miss হলে store থেকে lazy load, `preloadFromStore`, capacity eviction, optional `deleteOnEvict`, default বা per-write TTL, expired-entry cleanup, contains/remove/clear ও in-memory key inspection। Disk I/O lock-এর বাইরে/ভিতরে কোথায় হয় তা concurrency-sensitive পরিবর্তনে লক্ষ্য করো; store read/write failure অনেক ক্ষেত্রে best-effort হিসেবে swallow করা হয়। `size()` শুধু memory map-এর size, disk-এ থাকা সব key নয়।
- `SingleFileCacheStore.kt`: সম্পূর্ণ key→entry map একটি JSON ফাইলে atomically persist করে; generic key/value serializer লাগে, structured map key সমর্থিত। bad/new-format file পড়তে না পারলে legacy key→value map পড়ে expiry=null দিয়ে migrate করে; malformed file-এ empty map ফেরায়। ছোট cache বা এক ফাইলে data রাখা উপযোগী, তবে প্রতিটি update-এ map read/write হয়।
- `PerKeyFileCacheStore.kt`: প্রতি key-র জন্য পৃথক `.json` entry file; `KeyCodec` দিয়ে file name encode/decode; all/keys listing-এ decode-অযোগ্য filename বাদ দেয়; entry-format না পড়লে legacy raw-value JSON পড়ে expiry=null করে। বেশি key/ছোট isolated writes-এর ক্ষেত্রে ব্যবহার করো।
- `KeyCodec.kt`: key↔filename contract এবং `Base64JsonKeyCodec`; key-কে JSON→UTF-8→URL-safe Base64 (padding ছাড়া) বানায়, decode error-এ null। filesystem-এ arbitrary structured key নিরাপদে নাম দিতে এটি ব্যবহার হয়।
- `FileIO.kt`: internal parent directory ensure ও temp file-এ লিখে target-এ rename করার `atomicWrite`; persistence backend-এর shared file-write behavior। rename fallback target delete করে retry করতে পারে—atomicity/replace semantics বদলালে cache corruption/race ভেবে দেখো।

### `http/` — request, JSON helper, locale ও SSE

- `Request.kt`: `Call.await()` OkHttp async callback-কে cancellable suspend-এ bridge করে; response coroutine-এ resume হওয়ার পরে cancellation হলে response close করে। এটি in-flight `Call`-কে নিজে cancel করে না—request cancellation-ও call-এ propagate করা দরকার হলে implementation-এ সেই wiring যোগ করো। One-shot request-এর response ownership/cancellation নিয়ে কাজ হলে ব্যবহার করো।
- `Json.kt`: `JsonElement.jsonObjectOrNull/jsonArrayOrNull/jsonPrimitiveOrNull` safe casts, `JsonObject.stringOrNull(key)` primitive content extraction, `JsonObject.getByKey(key)` JSON expression evaluate wrapper। JSON helper consumer/AI quota code-এ field extraction সহজ করে।
- `JsonExpression.kt`: `parseExpression`, `isJsonExprValid`, `evaluateJsonExpr`; recursive-descent lexer/parser/evaluator দিয়ে JSON path (`a.b[0]`), quoted string escape, unary +/- , arithmetic + - * / (`x` multiply alias) এবং string concatenation `++` সমর্থন করে। precedence: concat, additive, multiplicative, unary, primary। Missing/null path empty string; object/array JSON string; numeric coercion-এ non-number string 0; invalid syntax-এ `ParseException` (public parse API-তে `ParseResult` error)। User-defined JSON result path বা expression behavior বদলালে এই grammar ও caller tests পড়ো। Internal `Lexer`, `Parser`, AST `Expr`/path nodes এবং `Evaluator` ফাইল-স্থানীয় implementation; বাইরের code এগুলো সরাসরি ব্যবহার করবে না।
- `AcceptLang.kt`: `AcceptLanguageBuilder` JVM default locale, Android configuration locale list অথবা caller-এর locale list থেকে Accept-Language header value বানায়; regional locale-এর generic language ঐচ্ছিক, dedupe/order, max count এবং q-factor configurable। Header integration বা locale formatting-এ ব্যবহার করো. File-এর `main()` demo helper; production HTTP request logic নয়।
- `SSE.kt`: common `SseEvent` union (`Open`, `Event`, `Closed`, `Failure`) ও `OkHttpClient.sseFlow(request)` callbackFlow; listener event-গুলো Flow-তে পাঠায়, close/failure-এ channel শেষ করে, collector cancel হলে EventSource cancel করে। Consumer Flow API বদলালে cancellation/error propagation বজায় রাখো।
- `sse/ServerSentEventReader.kt`: internal SSE wire line parser; `data`, `id`, `event`, `retry` field, multiline data newline-join, blank-line event boundary, id persistence; callback-এ id/type/data দেয়। SSE framing bug বা nonstandard line ending এলে এখানে এবং event-source test-এ দেখো। Retry interval callback জানায়, কিন্তু নিজে reconnect করে না।
- `sse/RealEventSource.kt`: `Call.Factory.newEventSource` ও internal EventSource implementation (OkHttp 5.5.0 logic-এর adapted copy); missing `Accept`-এ `text/event-stream` যোগ, async call, cancellation, response validation, reader loop, close/failure। Missing Content-Type stream হিসেবে গ্রহণ (Codex endpoint compatibility), স্পষ্ট non-SSE Content-Type reject, unsuccessful/invalid response body callback-এর জন্য readable রাখে; successful stream response listener-কে stripped body দেয়। SSE lifecycle বা error-body availability বদলালে `RealEventSourceTest` জরুরি। এখানে retry field ignore হয়; auto-retry নেই।

### `android/` — app-scoped helper

- `ContextUtil.kt`: `Context.appTempFolder` cacheDir/temp তৈরি করে; `getCacheDirectory(namespace)` cacheDir/disk_cache/{namespace} ফেরায়/তৈরি করে। App-owned temporary বা namespaced disk cache path দরকার হলে এটি নাও; caller cleanup/namespace responsibility বজায় রাখো। mkdir failure আলাদা করে report করে না।
- `Logging.kt`: serializable sealed `LogEntry`-র `TextLog` ও `RequestLog`, এবং thread-safe in-memory `Logging` singleton। সর্বোচ্চ সাম্প্রতিক ১০০ entry রাখে, newest-first; request log default-এ disabled, text logging সবসময়; enable state, filtered lists, clear APIs। Debug/diagnostic screen বা request log integration-এ ব্যবহার করো; headers/body-তে secret/user data থাকলে caller-কে redact করতে হবে—এই class স্বয়ংক্রিয় redaction করে না এবং logs disk-এ persist করে না।

### `js/` — embedded QuickJS HTTP bridge

- `QuickJSFetch.kt`: `suspend fun QuickJs.injectFetch(httpClient)` script context-এ `fetch(url, options)` polyfill install করে। JavaScript থেকে `text()`/`json()`-সহ minimal synchronous Response object মেলে। Native `__httpRequest` OkHttp execute করে; method/header/body নেয়; object body JSON করে, default content type JSON; GET/HEAD আলাদা, POST/PUT/PATCH empty body default। Parent coroutine cancel হলে child job call cancel করে। Bridge native synchronous callback হওয়ায় network wait JS evaluation-কে block করতে পারে; script compatibility-এর জন্য `await fetch(...)`-ও কাজ করে। Browser-এর পূর্ণ Fetch API (statusText, response headers, streaming body ইত্যাদি) ধরে নিও না—এটি ছোট compatibility surface।

## ৪. Test file ও test scope

- `src/test/java/me/rerere/common/http/sse/RealEventSourceTest.kt`: fake OkHttp interceptor response দিয়ে raw SSE parse, Accept header auto-add, missing Content-Type acceptance, explicit wrong Content-Type rejection-এ readable error body, unsuccessful HTTP response body/code visibility যাচাই করে। SSE transport বদলালে প্রথমে এটি পড়ো।
- `src/test/java/me/rerere/common/ExampleUnitTest.kt`: scaffold smoke test; `2 + 2` assertion, product logic coverage নয়।
- `src/androidTest/java/me/rerere/common/ExampleInstrumentedTest.kt`: scaffold Android instrumentation test; target package/context check, feature-specific library test নয়।
- `common`-এ cache, `AcceptLanguageBuilder`, JSON expression, QuickJS fetch, logging-এর আলাদা dedicated test বর্তমানে নেই। এসব behavior বদলালে নতুন regression coverage যোগ করার স্থান `common/src/test/java` (Android-only হলে `src/androidTest/java`)।

## ৫. Module metadata ও non-code file

- `common/build.gradle.kts`: Android library namespace `me.rerere.common`, min SDK 26, Java/Kotlin JVM target 17, serialization plugin; exported API dependencies OkHttp/SSE/logging, kotlinx serialization/coroutines/datetime, Apache Commons Text (`:ai` Google provider ব্যবহার করে), QuickJS; AndroidX core implementation। Dependency/API visibility বদলালে `:ai` consumer compile-ও প্রভাবিত হতে পারে।
- `common/src/main/AndroidManifest.xml`: বর্তমানে কোনো permission/component ঘোষণা নেই। কোনো permission যুক্ত হলে তা এখানে স্পষ্ট করো।
- `common/.gitignore`: module build output ignore (`/build`) করে।
- `common/src/test` ও `common/src/androidTest`: উপরোক্ত JVM/instrumented test source; `common/build` generated outputs source tree-র বাইরে।

## ৬. পরিবর্তনের সময় কাজের ধাপ

1. task অনুযায়ী উপরের routing table থেকে entry point নাও; public contract (`CacheStore`, `SseEvent`, `Call.await`, `injectFetch`) আগে বুঝে তারপর implementation বদলাও।
2. cache পরিবর্তনে in-memory বনাম disk semantics, TTL boundary, legacy JSON fallback, locking, rename-failure ও eviction deletion—সব আলাদা করে যাচাই করো। `size()` disk count নয়।
3. SSE পরিবর্তনে framing ও HTTP lifecycle আলাদা রাখো; collector cancellation call cancel করে কি না, callback response body কার কাছে readable থাকে, normal close/error terminal behavior—সব দেখো। Provider wire chunk decoding `:ai`-এর দায়িত্ব, এই module-এর নয়।
4. JSON expression grammar বদলালে parser validation ও evaluation-এর contract/caller (quota result path) মিলিয়ে দেখো; malformed expression-কে silently অন্য অর্থ দিও না।
5. QuickJS bridge বদলালে synchronous JS API compatibility, method/body/header parsing, coroutine cancellation এবং সীমিত Response surface মনে রাখো।
6. Logging-এ sensitive header/token/body যোগ করার আগে redaction caller-এ নিশ্চিত করো; `Logging` নিজে কোনো redaction করে না।
7. সংশ্লিষ্ট regression test/build চালাও; চালানো না হলে তা জানাও। `common/build` generated file সম্পাদনা কোরো না।


# `onnx` মডিউল: ক্লাস ও ফাইল ব্যবহারের নির্দেশিকা

এই অংশটি `onnx/src/main/java`, packaged model/native assets, tests এবং অ্যাপ থেকে ব্যবহারের বর্তমান কোড দেখে তৈরি। মডিউলটি sherpa-onnx v2.0.2-এর JNI/Kotlin binding প্যাকেজ (`com.k2fsa.sherpa.onnx`); inference-এর মূল কাজ native C/C++/ONNX Runtime-এ হয়। এই নথি দ্রুত প্রাসঙ্গিক wrapper/config খুঁজতে সাহায্য করবে, কিন্তু model-specific contract বদলালে সংশ্লিষ্ট native library/API version-ও মিলিয়ে দেখো। আগের `ai` ও `common` অংশ অক্ষত রাখো।

## ১. কাজ দেখে প্রথমে কোথায় যাবে

| কাজ | আগে পড়ার ফাইল | প্রয়োজনে পরের ফাইল |
|---|---|---|
| streaming speech-to-text (ASR) | `OnlineRecognizer.kt`, `OnlineStream.kt` | `FeatureConfig.kt`, `QnnConfig.kt`, app-এর `WakeWordDetector.kt` উদাহরণ |
| offline/file speech-to-text | `OfflineRecognizer.kt`, `OfflineStream.kt` | `FeatureConfig.kt`, `HomophoneReplacerConfig.kt`, QNN config |
| wake-word/keyword detection | `KeywordSpotter.kt`, `OnlineStream.kt` | `OnlineRecognizer.kt`-এর `OnlineModelConfig`, `assets/wake-word/*`, `WakeWordDetector.kt` |
| text-to-speech | `Tts.kt` | model-specific TTS config, `GeneratedAudio`, callback/`GenerationConfig` |
| voice activity detection ও speech segmentation | `Vad.kt` | `SpeechSegment`, sample-rate/window config, online/offline recognizer flow |
| speech denoise | `OfflineSpeechDenoiser.kt` অথবা `OnlineSpeechDenoiser.kt` | `DenoisedAudio.kt`, voice sample/flush/reset behavior |
| forced alignment / transcript timing | `ForcedAligner.kt`, `ForcedAlignerConfig.kt` | `ForcedAlignmentOptions.kt`, `ForcedAlignmentResult.kt`, `AlignmentTier.kt`, `AlignmentInterval.kt` |
| audio event classification/tagging | `AudioTagging.kt` | `OfflineStream.kt`, labels asset path, config helper |
| speaker embedding / known speaker match | `Speaker.kt`, `SpeakerEmbeddingExtractorConfig.kt` | `OnlineStream.kt`, speaker model asset path |
| multi-speaker diarization | `OfflineSpeakerDiarization.kt` | `SpeakerEmbeddingExtractorConfig.kt`, segmentation/clustering configs |
| punctuation / diacritics cleanup | `OfflinePunctuation.kt`, `OnlinePunctuation.kt`, `OfflineDiacritization.kt` | corresponding model configs |
| detected language from audio | `SpokenLanguageIdentification.kt` | Whisper model config, `OfflineStream.kt` |
| WAV asset/file decode | `WaveReader.kt` | `WaveData`, required mono WAV/sample-rate assumptions |
| backend/build/ABI issue | `QnnConfig.kt`, `build.gradle.kts`, `jniLibs/` | recognizer config factories and native version info |
| packaged version diagnostics | `VersionInfo.kt` | packaged sherpa/ONNX Runtime libraries |

## ২. Native inference-এর সাধারণ lifecycle ও ডেটা-প্রবাহ

1. Wrapper config (`*Config`) model path(s), token/lexicon path, thread count, provider/backend ও feature settings নির্ধারণ করে। Wrapper-গুলো সাধারণত `AssetManager` থাকলে APK asset থেকে, না থাকলে filesystem path থেকে native object তৈরি করে।
2. Model handle-ভিত্তিক class (`OnlineRecognizer`, `OfflineRecognizer`, `KeywordSpotter` ইত্যাদি) থেকে task অনুযায়ী stream তৈরি হয়। Stream-এ mono `FloatArray` waveform এবং sample rate জমা দিয়ে decode/compute করা হয়। Model ও stream pointer native memory-তে থাকে।
3. Online/streaming কাজ: audio chunk → `OnlineStream.acceptWaveform` → recognizer/spotter `isReady`/`decode` → result পড়া; input শেষ হলে `inputFinished()`। Endpoint হলে দরকারমতো reset/reuse। Offline কাজ: পূর্ণ waveform-কে `OfflineStream`-এ পাঠিয়ে একবার `decode`/`compute`।
4. অধিকাংশ wrapper-এর `release()` native pointer delete করে; stream ও model দুটোই তাদের কাজ শেষে release করো। `use {}` কেবল `OnlineStream` ও `OfflineStream`-এ আছে। Finalizer fallback থাকলেও deterministic cleanup-এর বিকল্প হিসেবে তার ওপর নির্ভর কোরো না। Released object-এ native call করলে NPE/runtime failure হতে পারে।
5. PCM `FloatArray`-এর amplitude সাধারণত normalized `[-1, 1]`; config এবং input waveform-এর sample rate একই হওয়া চাই। Sample-rate mismatch/mono-stereo mismatch caller-এ সমাধান করো; wrapper নিজে resample করে না। Heavy native inference-কে UI thread-এ চালিও না।

**Boundary:** `onnx` হলো Kotlin API + prebuilt JNI/runtime binary + সীমিত wake-word model data। সব sherpa-onnx pretrained model এই module-এ packaged নয়; বহু `get*Config(type)` কেবল asset-এর জন্য path ফেরায়, model file যোগ করে না। Config helper-এর path ব্যবহার করার আগে model asset/download বাস্তবে আছে কি না যাচাই করো।

## ৩. `onnx/src/main/java/com/k2fsa/sherpa/onnx` source file catalog

### ASR ও shared stream types

- `OnlineRecognizer.kt`: streaming ASR public wrapper। `OnlineRecognizerConfig`-এ `FeatureConfig`, `OnlineModelConfig`, LM/FST decoder, endpoint rule, hotword/rule files ও decode options থাকে; model variants হলো transducer, paraformer, Zipformer2 CTC, NeMo CTC, Tone CTC। `OnlineRecognizerResult` text/tokens/timestamps/ys probabilities দেয়। `createStream`, `decode`, `isReady`, `isEndpoint`, `getResult`, `reset`; `getModelConfig`, `getOnlineLMConfig`, `getEndpointConfig` demo/config factories। QNN ADSP path native hook-ও এখানে। Live microphone/low-latency ASR-এ এটি নাও।
- `OfflineRecognizer.kt`: file/utterance ASR wrapper। `OfflineRecognizerConfig` decoding/hotwords/grammar/feature settings ও `OfflineModelConfig`; model families include transducer, Paraformer, Whisper, FireRed, Moonshine, NeMo, SenseVoice, Dolphin, Zipformer/Wenet/Omnilingual/MedASR/FunASR Nano/Qwen3 ASR/Canary/Cohere/TeleSpeech প্রভৃতি CTC/seq2seq variants। `OfflineRecognizerResult` text/tokens/timestamps, language/emotion/event, TDT durations এবং optional graph word IDs দেয়। `createStream` (hotword overload-সহ), `decode`, `getResult`, `setConfig`; `getOfflineModelConfig(type)` curated config mapping। Full clip/batch inference-এ ব্যবহার করো; model family অনুযায়ী সব config field একসঙ্গে ব্যবহার হয় না।
- `OnlineStream.kt`: streaming audio-এর native handle; `acceptWaveform`, `inputFinished`, option get/set, `release`, `use`. Online recognizer/keyword spotter/speaker embedding extractor-এর stream lifecycle ও chunk handoff।
- `OfflineStream.kt`: offline task-এর native handle; waveform ingest, option get/set, `release`, `use`. Offline recognizer, forced aligner, audio tagging, language identification-এর shared input।
- `FeatureConfig.kt`: feature extractor sample rate, feature dimension, dither; `getFeatureConfig` helper। Model card-এ নির্দিষ্ট feature config না থাকলে আন্দাজে বদলিও না।
- `HomophoneReplacerConfig.kt`: homophone replacement dict directory/lexicon/rule FST path; recognizer config থেকে decoding text correction চালাতে দেয়। এখানে `dictDir` comment অনুযায়ী unused, `lexicon/ruleFsts`-ই প্রাসঙ্গিক।
- `QnnConfig.kt`: Qualcomm QNN backend library, context binary, system library, HTP performance mode; QNN provider-নির্ভর model config-এ ব্যবহৃত। Matching QNN-enabled model `.so`/context files ও device backend ছাড়া শুধু config বদলে QNN চালু হয় না।

### Keyword spotting ও audio front-end

- `KeywordSpotter.kt`: low-latency streaming keyword/wake phrase recognition। `KeywordSpotterConfig` feature/model config, keyword list, score/threshold, trailing blanks নিয়ন্ত্রণ করে; stream per-keyword override নিতে পারে; `isReady/decode/getResult/reset`। `KeywordSpotterResult` keyword, tokens, timestamps ফেরায়। `getKwsModelConfig`/`getKeywordsFile` demo mappings. Background wake-word detection-এ `OnlineRecognizer`-এর বদলে এটি বেছে নাও।
- `Vad.kt`: Silero/TEN VAD backend config, `SpeechSegment(start, samples)`, stateful queue API (`acceptWaveform`, `empty/front/pop`, `flush/reset/clear`, `isSpeechDetected`) ও stateless `compute`। Silence/speech threshold/duration/window ও sample rate নিয়ন্ত্রণ। ASR-এর আগে speech region আলাদা বা endpoint preprocessing-এ ব্যবহার করো। `getVadModelConfig` path/config দেয়, asset নিজে নয়।
- `AudioTagging.kt`: offline audio scene/event tagging; Zipformer/ CED model config, label table, `topK`, `createStream` ও `compute` দিয়ে নাম/index/probability-সহ `AudioEvent[]`। Transcription না করে sound class চেনার জন্য। `getAudioTaggingConfig` sample mappings কেবল path ফেরায়।
- `SpokenLanguageIdentification.kt`: Whisper encoder/decoder config দিয়ে audio থেকে language string অনুমান; offline stream + `compute`। Transcription-এর আগে language নির্বাচন/দেখানোর কাজে, text translation নয়। `getSpokenLanguageIdentificationConfig` sample presets।
- `WaveReader.kt`: native mono WAV file বা APK asset read করে `WaveData(samples, sampleRate)`; custom `equals/hashCode` array content অনুযায়ী। Test/demo asset বা offline waveform load করতে; arbitrary compressed audio decoder নয়।

### TTS, alignment ও text post-processing

- `Tts.kt`: `OfflineTts` synthesis façade; VITS, Matcha, Kokoro, ZipVoice, Kitten, Pocket, Supertonic-এর config family; `generate` ও callback/config variants, sampleRate/speaker count/language, explicit `allocate/free/release`। `GenerationConfig` speed/speaker/reference audio-text/steps/extra এবং pre-phonemized codepoint বনাম token input দেয় (দুটো mutually exclusive); `GeneratedAudio` normalized sample + rate এবং WAV save API। `getOfflineTtsConfig` path resolve, family validation, lexicon comma paths/thread default প্রয়োগ করে। TTS model নির্বাচন/parameter mapping এখানে; নির্দিষ্ট family-র field-ই দাও।
- `ForcedAligner.kt`: পরিচিত transcript ও waveform align করে phone/word timestamp। `createStream` + `compute(text)`; failure হলে empty tier result হতে পারে। `ForcedAlignerConfig.kt`-এর MFA Kaldi model folder, `lexicon` pronunciation dictionary, OOV/silence model files লাগে; lexicon-এর বহু pronunciation parallel path হিসেবে রাখা হয়। Generated text timing/caption alignment-এ ব্যবহার করো, speech recognition-এর বিকল্প নয়।
- `ForcedAlignerConfig.kt`: modelDir + pronunciation lexicon + default options/debug; required model directory contract বিস্তারিত KDoc-এ: `meta.json`, `final.alimdl` (এটা `final.mdl` নয়), `tree`, প্রযোজ্য হলে `lda.mat`; optional `phones.txt` convention validation। Model packaging/lexicon parsing বদলালে এই ফাইল প্রথমে পড়ো।
- `ForcedAlignmentOptions.kt`: per-utterance beam/retryBeam এবং transition/self-loop/acoustic scales। Alignment search behavior tune করতে।
- `ForcedAlignmentResult.kt`: duration, phone-then-word `AlignmentTier` list এবং Praat long-format TextGrid string। Alignment output render/export-এ ব্যবহার করো; failed/empty tiers handle করো।
- `AlignmentTier.kt`: `phones` বা `words` নামের interval sequence; JNI array constructor → Kotlin `List` convenience।
- `AlignmentInterval.kt`: interval start/end seconds ও phone/word/character/silence label; ordered boundaries consume করো।
- `OfflinePunctuation.kt`: CT-Transformer offline punctuation model config/wrapper; plain transcript → punctuation-added string। পুরো text-এ batch punctuation দিতে।
- `OnlinePunctuation.kt`: CNN-BiLSTM+BPE model config/wrapper; punctuation operation API একই `addPunctuation`, তবে model streaming/online class variant। Incremental/live transcript pipeline-এ উপযুক্ত model ব্যবহার নিশ্চিত করো; wrapper-এর method input/result পুরো string।
- `OfflineDiacritization.kt`: language-specific offline diacritization model/config; `addDiacritics(text)`। Diacritic restoration text post-processing; punctuation model থেকে আলাদা model দরকার।

### Noise reduction ও speaker analysis

- `OfflineSpeechDenoiser.kt`: whole-buffer denoise; GTCRN/DPDFNet/VoxLock config, `run(samples, sampleRate)` → `DenoisedAudio`। DPDFNet attenuation control; VoxLock caller voice sample/enrollment + chunk model ব্যবহার করে অন্য speaker suppress করতে পারে। Finished clip/preprocessing-এ নাও।
- `OnlineSpeechDenoiser.kt`: streaming/chunk denoise API; একই offline model config family wrapping, `run`, `flush`, `reset`, output sample rate/frame shift। Live mic/audio pipeline-এ chunk state ধরে রাখে; clip শেষ হলে flush করো।
- `DenoisedAudio.kt`: denoise output waveform/rate value object এবং native WAV `save(filename)`। Output persistence/interchange-এর জন্য।
- `Speaker.kt`: তিনটি API: `SpeakerEmbeddingExtractor` online stream থেকে ready speaker embedding (`FloatArray`, `dim`); `SpeakerEmbeddingManager` embedding name-এ store/remove/search/verify/list করে; `SpeakerRecognition` preconfigured lazy singleton model+manager init করে। Voice identity matching-এ ব্যবহার করো; sample config একটি 16 kHz Chinese speaker model file আশা করে, সব model এই module-এ নেই। Store lifecycle, embedding dimension ও threshold caller-কে সামলাতে হবে।
- `SpeakerEmbeddingExtractorConfig.kt`: speaker model path, threads/debug/provider। Extractor construction config; diarization config-এর embedding অংশেও ব্যবহৃত।
- `OfflineSpeakerDiarization.kt`: পূর্ণ waveform থেকে speaker-turn segmentation/cluster; Pyannote segmentation + speaker embedding + fast clustering config, min on/off duration; result `OfflineSpeakerDiarizationSegment(start,end,speaker,confidence)` এবং callback progress variant। কে কখন বলেছে জানতে; named speaker identification আলাদা `SpeakerEmbeddingManager` কাজ। KDoc অনুযায়ী `setConfig`-এ শুধু clustering field কার্যকর, বাকিগুলো ignore হয়।

### Runtime/utility class ও version

- `VersionInfo.kt`: JNI-backed `version`, git SHA/date এবং ONNX Runtime version diagnostics। Packaged binary mismatch/build report-এ ব্যবহার করো।
- `DenoisedAudio.kt` ও `Tts.kt`-এর save native method audio file লিখে; filesystem permission/path caller-এর দায়িত্ব।

## ৪. Model config helper ও packaged asset-সংক্রান্ত সতর্কতা

- `getModelConfig`, `getOfflineModelConfig`, `getKwsModelConfig`, `getKeywordsFile`, `getVadModelConfig`, `getAudioTaggingConfig`, `getSpokenLanguageIdentificationConfig`, `getOfflineTtsConfig` example/preset builder। Numeric `type` mapping stable user-facing ID ধরে নিও না—সোর্সের branch-ই truth; helper `null` দিতে পারে বা unsupported id-এ default config দেয়।
- Preset-এ model filename/path থাকা মানে file APK-তে আছে এমন নয়। এই checkout-এ `assets/wake-word/`-এই encoder/decoder/joiner int8 ONNX, `tokens.txt`, `keywords.txt` আছে। `KeywordSpotter.kt` demo helper অন্য model-dir নাম দেখায়; অ্যাপের production `WakeWordDetector` নিজের `wake-word/...` path configure করে।
- `assets/wake-word/README.txt`: Hey Assistant, Hello Assistant, Wake up Assistant phrase; GigaSpeech Zipformer 3.3M runtime/model provenance ও Apache-2.0; `keywords.txt`-এ per-keyword `#threshold` না যোগানোর কারণও দেয়। `tokens.txt`, `keywords.txt`, ONNX binary পরস্পর matching model artifact—একটি বদলালে সেট পুরো বদলাও।
- `assets/third_party_licenses/sherpa-onnx-Apache-2.0.txt`: bundled Sherpa-ONNX license notice; distribution/package পরিবর্তনে preserve করো।
- `jniLibs/{armeabi-v7a,arm64-v8a,x86,x86_64}/`: প্রতিটি ABI-তে `libsherpa-onnx-jni.so`, `libsherpa-onnx-cxx-api.so`, `libsherpa-onnx-c-api.so`, `libonnxruntime.so` আছে। ABI split ও binary version সামঞ্জস্য না রেখে এক ABI-র `.so` আরেকটিতে কপি কোরো না।

## ৫. Native-backed API-র ব্যবহারিক সতর্কতা

- Wrapper constructors `System.loadLibrary("sherpa-onnx-jni")` করে এবং zero native pointer-এ fail-fast `require` দেয়। Native binary না থাকলে `NoSuchMethodError`/`UnsatisfiedLinkError` বা create failure সাধারণ Kotlin logic error নয়।
- Class-এর প্রতিটি `release()` underlying pointer delete করতে পারে; double release সাধারণত pointer zero করে কিছু wrapper-এ safe হলেও released stream/object ব্যবহার safe নয়। `OfflineTts.free()`/`allocate()` আলাদা explicit lifecycle; `SpeakerRecognition` singleton app lifetime ধরে।
- Model handle এবং তার stream-এর parent-child lifetime ক্রমানুসারে রাখো: stream ব্যবহার শেষে release, তারপর model release। Concurrently একই native stream decode না করা ও thread safety নিশ্চিত না হলে wrapper-কে share না করা উচিত।
- Config-এর সব property সব model family-তে সমানভাবে প্রযোজ্য নয়। Model architecture-specific config field/required files-এর KDoc ও helper mapping দেখে সঠিক model family configure করো।
- `AssetManager` পথ ব্যবহার করলে config-এ assets-relative path দাও (বর্তমান wake-word code-এ `wake-word/...`); filesystem path দিলে assetManager null রাখো। Path resolution নিজে model download/copy করে না।
- Microphone permission ও AudioRecord capture ONNX library-এর দায়িত্ব নয়; app-layer permission/capture/inference dispatcher/cleanup manage করে।

## ৬. App integration: বর্তমান বাস্তব ব্যবহার

`app/src/main/java/com/naira/assistant/core/sound/WakeWordDetector.kt` হলো এই repository-তে `onnx` class-এর production caller। এটি `KeywordSpotter`-কে `OnlineModelConfig` + Zipformer encoder/decoder/joiner ও `assets/wake-word` দিয়ে configure করে; 16 kHz mono mic chunk normalize করে `OnlineStream`-এ দেয়, ready হলে decode করে, keyword পেলে ফেরে। AudioRecord disconnect হলে bounded exponential restart করে; mic permission app layer-এ check করে; `finally` block-এ effects, recorder, stream ও spotter release করে। Wake-word code বদলালে `KeywordSpotter`, `OnlineStream`, bundled model files ও এই caller একসঙ্গে পড়ো। অন্য `onnx` wrapper বর্তমানে app production code-এ reference হয় না (test scaffolding ছাড়া), তাই ব্যবহার যোগ করার আগে model asset, threading, permission, lifecycle ও result handling app layer-এ বাস্তবায়ন দরকার।

## ৭. Tests, build ও অন্যান্য ফাইল

- `onnx/src/test/java/com/k2fsa/sherpa/onnx/ExampleUnitTest.kt`: scaffold host unit test, `2 + 2`; native/model behavior test করে না।
- `onnx/src/androidTest/java/com/k2fsa/sherpa/onnx/ExampleInstrumentedTest.kt`: scaffold instrumentation package/context assertion; inference test নয়।
- বর্তমানে `onnx`-এ ২টি example test-ই আছে; অধিকাংশ JNI wrapper, asset loading, model config, lifecycle/error handling-এর dedicated regression coverage নেই। Native behavior বদলালে device-compatible model fixture/ABI সহ test যোগ করতে হবে।
- `onnx/build.gradle.kts`: Android library namespace `com.k2fsa.sherpa.onnx`, min SDK 26, Java/Kotlin 17, ABI split `armeabi-v7a`, `arm64-v8a`, `x86`, `x86_64`, unit test default Android methods return default values; AndroidX/AppCompat/Material + test deps। `jniLibs` binaries build output-এ package হয়।
- `onnx/src/main/AndroidManifest.xml`: বর্তমানে permission/component নেই; mic permission app module-এর, ONNX library manifest থেকে নয়।
- `onnx/src/main/keepRules/rules.keep`: R8 custom rules যোগ করার placeholder/comment file; বর্তমান কার্যকর rules নেই। `onnx/consumer-rules.keep`: empty consumer rules file। JNI reflection/serialization class shrink issue হলে API/library version অনুযায়ী rule যোগ/যাচাই করো।
- `onnx/.gitignore`: `/build` ignore। `onnx/build/` generated output; source of truth নয়।

## ৮. পরিবর্তনের ধাপ

1. task-এর modality (streaming/offline ASR, KWS, TTS, VAD, denoise, alignment, speaker, postprocess) ঠিক করে routing table-এর wrapper ও তার config/result type পড়ো।
2. model family ও exact artifact names/path নিশ্চিত করো; sample `get*Config` থেকে অনুমান করে model asset আছে ধরে নিও না। Input sample rate/channel/float range-ও যাচাই করো।
3. JNI contract বদলালে Kotlin signature, config serialization/marshalling, bundled sherpa native binary version এবং চার ABI-র `.so` compatibility একসঙ্গে মেলাও। শুধু wrapper বদলালেই native implementation আপডেট হয়ে যায় না।
4. Pointer lifecycle (normal completion, exception, coroutine cancellation) সব path-এ explicit release করো; stream আগে, model পরে। CPU-heavy inference background dispatcher/thread-এ করো।
5. Asset বদলালে model/tokens/keywords/labels/license ও `WakeWordDetector` paths একসঙ্গে যাচাই করো; app-এর consumer settings/build variant-এ on-device assets সত্যিই package হয়েছে কি না নিশ্চিত করো।
6. সংশ্লিষ্ট JVM/device test/build চালাও; এই মডিউলের বর্তমান example test native inference validate করে না। test চালানো না হলে সেটি জানাও। Generated `onnx/build` edit কোরো না।


# `search` মডিউল: ক্লাস ও ফাইল ব্যবহারের নির্দেশিকা

এই অংশটি `search/src/main/java`, test, resource ও build config দেখে তৈরি। `search` হলো `:ai`-এর search/scrape tool adapter library: vendor-specific API/HTML থেকে common result DTO তৈরি করে। আগের `ai`, `common`, `onnx` বিশ্লেষণ অপরিবর্তিত রাখো; এই অংশটি শেষে যোগ করা হয়েছে। সোর্স ও provider contract বদলালে এই map-ও আপডেট করো।

## ১. কাজ অনুযায়ী দ্রুত পথ

| কাজ | আগে পড়ার ফাইল | প্রয়োজনে পরের ফাইল |
|---|---|---|
| নতুন provider/type যোগ বা service lookup | `SearchService.kt` (`SearchServiceOptions`, `getService`, `FACTORIES`) | নতুন `*SearchService.kt`, localized `strings.xml` |
| common search/scrape result/agent tool schema | `SearchService.kt` (`SearchResult`, `ScrapedResult`, `InputSchema`) | সংশ্লিষ্ট adapter result mapping |
| HTTP client/key rotation/network setup | `SearchService.kt` companion (`init`, `httpClient`, `keyRoulette`) | `ai/util/KeyRoulette.kt`, provider adapter |
| custom user-defined search integration | `CustomJsSearchService.kt` | `SearchService.kt` default JS snippets/options, `common/js/QuickJSFetch.kt`, tests |
| provider-এর native web search ও synthesis answer | `GrokSearchService.kt`, `PerplexitySearchService.kt`, `TavilySearchService.kt`, `LinkUpService.kt`, `RikkaHubSearchService.kt` | matching DTO/options in `SearchService.kt` |
| provider-এর search + page extraction | `ExaSearchService.kt`, `FirecrawlSearchService.kt`, `TavilySearchService.kt`, `JinaSearchService.kt`, `LinkUpService.kt`, `OllamaSearchService.kt`, `TinyfishSearchService.kt`, `DeepSeekSearchService.kt` | each service's `scrapingParameters`/`scrape` + DTO |
| local/self-hosted search | `BingSearchService.kt` (HTML scrape), `SearXNGService.kt` (configured instance) | `SearchService.kt` options, localized help text |
| search request/result parsing | provider file + its test (where present) | common JSON/HTTP helper from `:common` |
| tool discovery UI/provider help | adapter `Description()` | `search/src/main/res/values*/strings.xml` |
| build/test JVM QuickJS issue | `search/build.gradle.kts` | `CustomJsSearchServiceTest.kt` |

## ২. Common interface ও result contract

- `SearchService<T : SearchServiceOptions>` হলো প্রতিটি provider-এর typed seam: `name`, search `parameters(options)` schema, scrape `scrapingParameters(options)` schema, Compose `Description()`, suspend `search(...)` এবং suspend `scrape(...)`। `null` schema অর্থ ওই operation tool হিসেবে প্রকাশ না করা। Adapter-এর endpoint, auth, DTO ও parsing vendor-specific; callers common DTO ব্যবহার করে।
- `SearchService.getService(options)` sealed options subtype দেখে service singleton resolve করে। নতুন options subtype যোগ করলে `getService`, `TYPES`, `FACTORIES`, serializer discriminator ও service implementation—সব আপডেট করো। `FACTORIES` reflection ছাড়া provider default config বানায়।
- `SearchService.init(client, context)` app থেকে shared OkHttp client set করে; `context != null` হলে `KeyRoulette.lru(context)`, নইলে default rotation strategy। Default client retry-on-connection-failure, redirect-follow এবং 30s read timeout দেয়। কিছু service API-key-গুলো `keyRoulette.next(keys, options.id)` দিয়ে rotate করে; অন্যগুলো সরাসরি `apiKey` পাঠায়।
- Shared JSON config unknown key ignore করে, explicit null বাদ দেয়। Adapter DTO-তে `@SerialName` provider snake/camel/Pascal field map করে। API response parsing বদলালে common schema normalize করে রাখো।
- `SearchCommonOptions.resultSize` default 10; providerভেদে clamp/take/শুধু request-এ পাঠানো হয়। Common options provider-specific limit অতিক্রম করতে পারে; প্রত্যেক adapter-এর actual max নিয়ম দেখো।
- `SEARCH_QUERY_DESCRIPTION` agent-কে concise search keyword, source-language selection এবং proper noun verbatim রাখার নির্দেশ দেয়। Grok query-র জন্য পৃথক natural-language question schema ব্যবহার করে।
- `SearchResult`: nullable synthesized `answer`, ordered `items`, `images`, retrieval time (`retrievedAt`, local retrieval time; publication date নয়)। `SearchResultItem`: title/url/text/provider `publishedDate` এবং `highlights`। `ScrapedResult` একাধিক URL content ও metadata দেয়; `ScrapedResultMetadata.publishedDate` provider-supplied date। Provider date না দিলে null রাখো; retrieval time-কে publication date হিসেবে বসিও না। বর্তমান adapter-গুলোর অধিকাংশ `retrievedAt` populate করে না।
- Adapter-এর public return `Result<SearchResult/ScrapedResult>`; unsupported scrape-এ সাধারণত `Result.failure`, কিন্তু RikkaHub-এ scrape path সরাসরি `error(...)` throw করে। Error/cancellation behavior বদলালে callers কীভাবে failure পায় যাচাই করো।

## ৩. Provider option → service mapping

`SearchServiceOptions`-এর সব serialized config `SearchService.kt`-এ। `id` provider config identity, key rotation-এ namespace; credential-সহ config-এর data class `toString` বা logs ব্যবহার কোরো না। `displayName`, `TYPES`, `DEFAULT` ও `FACTORIES` UI/default config-এ ব্যবহৃত।

| Options type / serialized type | Service | Configuration-এর উদ্দেশ্য ও উল্লেখযোগ্য ক্ষেত্র |
|---|---|---|
| `BingLocalOptions` / `bing_local` | `BingSearchService` | API key লাগে না; locale-aware Bing HTML query |
| `ZhipuOptions` / `zhipu` | `ZhipuSearchService` | API key |
| `DoubaoOptions` / `doubao` | `DoubaoSearchService` | API key + `DoubaoSearchMode.GLOBAL` বা `CUSTOM`; result shape ও count rules আলাদা |
| `TavilyOptions` / `tavily` | `TavilySearchService` | API key, depth, generated answer on/off |
| `ExaOptions` / `exa` | `ExaSearchService` | API key; request-এর type/date/domain/freshness tool arguments |
| `SearXNGOptions` / `searxng` | `SearXNGService` | self-hosted base URL, engines, language, optional basic-auth username/password |
| `LinkUpOptions` / `linkup` | `LinkUpService` | API key, search depth |
| `BraveOptions` / `brave` | `BraveSearchService` | API key |
| `MetasoOptions` / `metaso` | `MetasoSearchService` | API key |
| `OllamaOptions` / `ollama` | `OllamaSearchService` | Ollama web API key |
| `PerplexityOptions` / `perplexity` | `PerplexitySearchService` | API key, optional `maxTokens`, `maxTokensPerPage` |
| `FirecrawlOptions` / `firecrawl` | `FirecrawlSearchService` | API key (implementation header blank হলে omit করে) |
| `JinaOptions` / `jina` | `JinaSearchService` | API key, configurable search ও reader/scrape URL |
| `BochaOptions` / `bocha` | `BochaSearchService` | API key, `summary` option |
| `RikkaHubOptions` / `rikkahub` | `RikkaHubSearchService` | API key, depth |
| `GrokOptions` / `grok` | `GrokSearchService` | API key, Responses model, custom endpoint, search system prompt |
| `TinyfishOptions` / `tinyfish` | `TinyfishSearchService` | API key; optional query purpose |
| `SerperOptions` / `serper` | `SerperSearchService` | API key |
| `DeepSeekOptions` / `deepseek` | `DeepSeekSearchService` | API key |
| `CustomJsOptions` / `custom_js` | `CustomJsSearchService` | user label, search script, optional scrape script; blank label falls back to Custom JS |

## ৪. Provider implementation catalog (`search/src/main/java/me/rerere/search`)

প্রতিটি `*Service` object `SearchService` singleton adapter। এই তালিকায় কোন operation সমর্থিত তা স্পষ্ট; API shape, request fields ও response DTO-র মূল implementation ওই ফাইলেই।

| ফাইল / class | search কাজ ও বিশেষ mapping | scrape |
|---|---|---|
| `BingSearchService.kt` / `BingSearchService` | Bing HTML page Jsoup দিয়ে parse (`li.b_algo`, `h2`, `.b_caption p`); locale ও browser-like headers/cookie; API/official JSON contract নয়, brittle scraper—resource description-এ অস্থিতিশীল/না-প্রস্তাবিত বলা আছে। | না |
| `BochaSearchService.kt` / `BochaSearchService` | Bocha JSON web search; API key; `summary` option অনুসারে answer/summary mapping। | না |
| `BraveSearchService.kt` / `BraveSearchService` | Brave web search API; key header `X-Subscription-Token`; web results title/url/description normalize। | না |
| `CustomJsSearchService.kt` / `CustomJsSearchService` | User JavaScript-এ `search(query,resultSize)` চালায়, JSON→`SearchResult`; script per call নতুন QuickJS runtime, 64 MiB heap/256 KiB stack/30s timeout; `common.js.injectFetch(httpClient)` দিয়ে synchronous + await-compatible minimal fetch। Cancellation rethrow করে। | `scrape(urls)` কেবল script nonblank হলে schema প্রকাশ; input একাধিক URL, output `ScrapedResult`; async supported। |
| `DeepSeekSearchService.kt` / `DeepSeekSearchService` | `/v1/tools/search`, query operators সহ, count 1..50 clamp; summary থাকলে snippet-এর বদলে text; date যায় `publishedDate`। Error JSON থেকে readable message। | `/v1/tools/fetch`, content/title normalize। |
| `DoubaoSearchService.kt` / `DoubaoSearchService` | GLOBAL `/global_search`-এ DocCount 1..20, text/image snippet merge ও images সংগ্রহ; CUSTOM `/web_search`-এ Count 1..50, summary থাকলে summary আগে। `parseResponse` pure internal parsing seam; error code/message normalize। | না |
| `ExaSearchService.kt` / `ExaSearchService` | `/search`; fast/auto/deep type, date range, domain include/exclude, content `maxAgeHours` (−1..720); optional filters evidence request-এ bounded text 8000 char/highlights 1200 char; answer, citations-derived result structure, publication date/highlights/images map; provider order preserve। `buildSearchRequestBody`, `mapSearchResult` internal pure seams। | `/contents`; URL, freshness, bounded content; `buildScrapeRequestBody`, `mapScrapedResult` seams। Exa tests সবচেয়ে বিস্তৃত। |
| `FirecrawlSearchService.kt` / `FirecrawlSearchService` | `/v2/search`; optional sources/categories; web + news results common items-এ, news date text-এ যোগ হয়; response `data` union parse। `FirecrawlSearchResultData/WebItem/NewsItem` DTO এই file-এ। | `/v2/scrape`; onlyMainContent default true, markdown, fixed maxAge/parser config; success flag ও data markdown পরীক্ষা। |
| `GrokSearchService.kt` / `GrokSearchService` | Responses endpoint; natural-language question; `web_search` ও `x_search` tools, `store=false`; assistant output text answer, `url_citation` annotation unique URL-এ result item। | না |
| `JinaSearchService.kt` / `JinaSearchService` | Jina search URL configurable/fallback `https://s.jina.ai/`; API key; provider result limit common resultSize দিয়ে local take; description snippet। | configurable reader URL fallback `https://r.jina.ai/`; markdown header, content + title/description metadata।
| `LinkUpService.kt` / `LinkUpService` | sourcedAnswer depth request; answer + source(name,url,snippet) items; per-config API key rotation। | `/v1/fetch`, markdown content। |
| `MetasoSearchService.kt` / `MetasoSearchService` | Metaso `/api/v1/search`; webpage scope, size; pages title/link/snippet map; summary false। | না |
| `OllamaSearchService.kt` / `OllamaSearchService` | Ollama `/api/web_search`; max_results 5..10 clamp; result title/url/content। | `/api/web_fetch`; content + title metadata। |
| `PerplexitySearchService.kt` / `PerplexitySearchService` | `/search`; key required; optional positive max token caps; answer + valid title/url results, snippet fallback to text, take resultSize। | না |
| `RikkaHubSearchService.kt` / `RikkaHubSearchService` | hosted RikkaHub sourcedAnswer; depth, answer + source items; options API key সরাসরি। | না; unsupported branch `Result.failure` নয়, `error` throw করে—call site-এ failure normalize করতে হলে সতর্ক হও। |
| `SearXNGService.kt` / `SearXNGService` | configured `/search?...&format=json`; optional engines/language/basic auth; JSON results take resultSize। Instance-এর `settings.yml`-এ JSON format enable দরকার; Description ও localized strings সেটি বলে। | না |
| `SerperSearchService.kt` / `SerperSearchService` | Google Serper `/search`; key rotation + `X-API-KEY`; answerBox answer/snippet fallback, তারপর knowledge graph description; organic items। | না |
| `TavilySearchService.kt` / `TavilySearchService` | `/search`; general/news/finance topic validate; depth, include answer/images, result count; answer/items/images normalize। | `/extract`; URLs list পাঠায়, raw content-কে scrape content হিসেবে map।
| `TinyfishSearchService.kt` / `TinyfishSearchService` | query + optional purpose URL-encoded; X-API-Key; result title/url/snippet। বর্তমান request-এ resultSize server-এ পাঠায় না। | `https://api.fetch.tinyfish.ai` endpoint-এ URL list + markdown format; result metadata title/description/language map। |
| `ZhipuSearchService.kt` / `ZhipuSearchService` | Zhipu web_search endpoint; search_std engine, count; content/title/link normalize। | না |
| `SearchService.kt` | interface, shared DTO/config/factory/network infrastructure; কোনো নির্দিষ্ট vendor JSON mapping নয়। | — |

## ৫. Helper/model classes `SearchService.kt`-এ

- `SearchCommonOptions`: common result count (default 10)।
- `SearchResult`, nested `SearchResultItem`: provider-independent answer, result snippets, citations/highlights, images, retrieval timestamp/publication timestamp পৃথকভাবে বহন।
- `ScrapedResult`, `ScrapedResultUrl`, `ScrapedResultMetadata`: একাধিক fetched page-এর content ও optional metadata। Search result URL-কে scrape input হিসেবে আলাদা operation-এ পাঠানো হয়।
- `SearchServiceOptions`: serializable sealed union; ২০টি provider-specific data class উপরের mapping-এ। `DEFAULT` Bing config। `displayName` class map থেকে আসে, CustomJs নিজের name override করতে পারে। `TYPES`/`FACTORIES` UI-তে provider তালিকা ও default instance তৈরিতে লাগে।
- `DoubaoSearchMode`: `GLOBAL/CUSTOM` serialized enum; request endpoint/shape/result parsing সম্পূর্ণ আলাদা।
- Internal `Call.await()`: OkHttp async callback থেকে suspend response; resumed response cancel হলে close করে, কিন্তু in-flight call cancellation সরাসরি cancel করে না। Code নতুন async call যোগ করলে cancellation propagation ও response close ব্যবহার যাচাই করো।
- `SEARCH_QUERY_DESCRIPTION`: LLM tool schema-র shared search wording; change করলে query synthesis behavior সব adapter-এ প্রভাবিত হয়।

## ৬. Tests ও test seam

- `ExaSearchServiceTest.kt`: result mapping/date/highlights/order; normal query legacy payload compatibility; optional date/domain/maxAge filters ও evidence payload; empty/null/invalid/out-of-range option omit; scrape payload; schema min/max। Exa payload shape বা freshness logic-এ এটি আগে পড়ো।
- `DoubaoSearchServiceTest.kt`: GLOBAL mixed text/image snippet merge, image extraction; CUSTOM summary-over-snippet priority। Parser mapping বদলালে update করো।
- `CustomJsSearchServiceTest.kt`: synchronous JS + `fetch(options)` header/body/status/json; unicode/control chars serialization; async scrape/fetch/text; in-flight fetch cancellation; script error পরবর্তী call-এর runtime poison না করা। QuickJS/`:common` bridge বদলালে এগুলো জরুরি।
- `ExampleUnitTest.kt`: scaffold addition assertion, product behavior নয়।
- `ExampleInstrumentedTest.kt`: scaffold target package/context assertion, provider integration নয়।
- `search`-এর অন্য provider-গুলোর dedicated unit test বর্তমানে নেই; endpoint/JSON mapping-এ নতুন regression risk হলে internal pure mapper/testable request builder বের করে test যোগ করার স্থান `search/src/test/java/me/rerere/search`।

## ৭. UI strings, build ও non-code files

- `search/build.gradle.kts`: Android library `me.rerere.search`, min SDK 23, Java/Kotlin 17, Compose + kotlinx serialization; `:ai`, `:common`, OkHttp, coroutines, Compose, Jsoup, QuickJS deps। JVM unit test runtime-এ Android QuickJS artifact-কে JVM-native artifact দিয়ে substitute করা হয়। `CustomJsSearchService` test চালাতে এই substitution গুরুত্বপূর্ণ।
- `search/src/main/AndroidManifest.xml`: INTERNET permission।
- `search/src/main/res/values/strings.xml` এবং locale variants `values-ar`, `values-de`, `values-ja`, `values-ko-rKR`, `values-ru`, `values-zh`, `values-zh-rTW`: provider descriptions/help, API-key link caption, SearXNG JSON setup, Custom JS instructions। নতুন user-visible help key সব locale resource-এ যোগ/translation fallback যাচাই করো।
- `search/.gitignore`: `/build`; `search/build` generated output।

## ৮. পরিবর্তনের ধাপ ও সতর্কতা

1. প্রথমে operation ঠিক করো (search নাকি scrape), তারপর service option→adapter map দেখে নির্দিষ্ট implementation পড়ো; সব ২০ vendor file পড়ার দরকার নেই।
2. Tool schema (`parameters`/`scrapingParameters`) request parser-এ যা পড়ে তার সঙ্গে মিলাও। `null` schema ও unsupported scrape-কে call site কীভাবে সামলায় তা যাচাই করো।
3. Provider DTO → common result mapping-এ source URL/title, provider-supplied publication date, retrievedAt ও summary answer আলাদা রাখো; date বা answer কৃত্রিমভাবে বানিও না। Provider order/limits প্রয়োজন হলে preserve করো।
4. Key rotation কেবল যেসব adapter-এ আছে, সেগুলোর behavior অনিচ্ছায় সরিও না; provider `options.id` দিয়ে key pool isolate হয়। Logs-এ query body বা API key/tokens প্রকাশ কোরো না। বর্তমান কিছু adapter query log করে—নতুন log যোগের আগে privacy/sensitivity দেখো।
5. `withContext(IO) + runCatching` pattern CancellationException-ও catch করতে পারে; `CustomJsSearchService` তা explicit rethrow করে। Cancellation behavior বদলালে সব service-এর call lifecycle/failure semantics পর্যালোচনা করো; response body `use` দিয়ে close করা উপযুক্ত।
6. Search HTTP authentication, endpoint, optional fields বা parser বদলালে service test না থাকলে regression test যোগ করো। Custom JS-এ `common`-এর minimal fetch response contract ব্যবহার হয়; full browser Fetch API ধরে নিও না।
7. সংশ্লিষ্ট test/build চালাও; না চালালে তা জানাও। `search/build` generated file সম্পাদনা কোরো না।

### বর্তমান integration অবস্থা

রিপোজিটরির `app`, `ai`, `terminal` ও `speech` production Kotlin source-এ `SearchService`, `SearchResult` বা `SearchServiceOptions`-এর সরাসরি ব্যবহার খুঁজে পাইনি। অর্থাৎ এই মডিউলে provider layer প্রস্তুত আছে, কিন্তু এই source tree-তে এর production caller/agent tool wiring দৃশ্যমান নয়। Search-কে app/AI tool-এ যুক্ত করার কাজ হলে options persistence/UI, `SearchService.init(...)`, `getService(options)`, schema exposure, returned `Result` handling ও scrape input selection-এর caller flow তৈরি/পর্যালোচনা করো।

---

# `speech` মডিউল: ASR ও TTS class guide

## ১. উদ্দেশ্য ও দ্রুত বাছাই

`speech` Android library-র package `me.rerere.asr` ও `me.rerere.tts`। এটি microphone PCM capture থেকে transcript (ASR) অথবা লেখা থেকে audio ও playback (TTS) দেয়। Provider-নির্দিষ্ট কাজ হলে নিচের map থেকে সংশ্লিষ্ট class-গুলো পড়ো:

| দরকার | শুরু করবে | ব্যবহারের কারণ |
|---|---|---|
| Live dictation, server VAD | `ASRProviderSetting.OpenAIRealtime`, `DashScope`, `Volcengine` + matching controller | WebSocket PCM streaming ও partial/final transcript |
| HTTP segment-ভিত্তিক recognition | `MiMoASRController`, `StepASRController`, `DeepSeekASRController` | websocket ছাড়া buffered segment upload |
| একবার synthesize করে সম্পূর্ণ audio | `TtsSynthesizer` + `TTSManager` | Flow chunks এক response-এ সংগ্রহ |
| লেখা পড়তে queue, prefetch ও playback control | `TtsController`, `TextChunker`, `AudioPlayer` | incremental chunk sequencing, pause/seek/speed |
| format/state/lifecycle | `TTSRequest`, `TTSResponse`, `PlaybackState`, `ASRState`, `ASRVoiceTurn` | API/model contract বা UI status পরিবর্তন |

ASR-এর setting→controller factory app-এর `ModuleSpeechToText.kt`-তে; TTS-এর setting→provider dispatch `TTSManager`-এ। নতুন provider যোগ করতে setting subtype/`Types`, factory/manager, adapter, serialization এবং test—সব মিলিয়ে দেখো।

## ২. ASR class ও data flow

- `asr/ASRController.kt`: সাধারণ interface—`state`, `start(callback)`, `stop()`, `dispose()`; `pauseCapture()` default no-op। UI concrete provider-এর বদলে এই interface ব্যবহার করবে। Pause capture মানে connection teardown নয়, এবং interface-এ resume নেই।
- `asr/ASRState.kt`: `ASRStatus`-এর Idle/Connecting/Listening/Stopping/Error এবং transcript, availability, error, amplitude ও voice turn। `isRecording` Connecting/Listening/Stopping-এ true।
- `asr/ASRVoiceTurn.kt`: item ID মিলিয়ে speech start/stop/final text যুক্ত করে; speech-ended এবং nonblank final text—দুটো হলেই complete। Server VAD voice mode-এ কাজে লাগে।
- `asr/AudioAmplitude.kt`: little-endian PCM16-এর RMS amplitude-কে 0..1-এ map করে; rolling list 32টি মানে সীমিত। waveform UI-র জন্য।
- `asr/Wav.kt`: PCM16 LE-এর সামনে 44-byte WAV header যোগ করে; WAV চায় এমন HTTP upload-এ ব্যবহার, raw PCM realtime frame-এ নয়।
- `asr/ASRProviderSetting.kt`: ছয়টি sealed provider config; OpenAIRealtime, DashScope ও Volcengine `supportsServerVadVoiceMode`; MiMo/Step/DeepSeek segment-ভিত্তিক HTTP। URL, API key, model, language, sample rate, VAD ও segment duration-সহ config এখানে।
- `asr/providers/OpenAIRealtimeASRController.kt`: permission যাচাই করে OpenAI realtime WebSocket স্থাপন, session update, mono PCM16 capture ও base64 append event পাঠায়; server VAD, delta/final transcript ও voice turn পরিচালনা করে। socket queue 100KB ছাড়ালে frame drop হয়; stop-এ capture বন্ধ করে socket close করে।
- `asr/providers/DashScopeASRController.kt`: DashScope realtime WebSocket protocol ও transcription events; stop recorder join করে `session.finish` পাঠায়, `session.finished`-এর জন্য সর্বোচ্চ 10 সেকেন্ড অপেক্ষা করে। Queue limit 100KB।
- `asr/providers/VolcengineASRController.kt`: Volcengine V3 binary WebSocket, 16kHz mono PCM frame, transcript ও final result; পুরোনো endpoint প্রত্যাখ্যান করে। Wire framing `VolcengineASRProtocol`-এ।
- `asr/providers/VolcengineASRProtocol.kt`: internal gzip request, binary frame encode/decode, error/JSON result এবং full-result utterance থেকে voice-turn mapping। Protocol বদলালে matching unit test-ও দেখো।
- `asr/providers/MiMoASRController.kt`: WebSocket নয়; PCM buffer সময়সীমা বা 6MiB হলে WAV/base64 করে chat-completions HTTP-তে দেয়। এক সময়ে এক flush রেখে result order বজায় রাখে; stop-এ pending ও final segment পাঠায়।
- `asr/providers/StepASRController.kt`: Step HTTP SSE ASR; segment-এ raw PCM/base64, delta/done transcript event। 6MiB max, 3,200 byte minimum, সর্বোচ্চ 3 request attempt-সংক্রান্ত logic।
- `asr/providers/DeepSeekASRController.kt`: PCM-কে WAV করে multipart `/v1/tools/asr`-এ upload, returned text জমায়; stop recorder join ও শেষ flush complete করে।

ASR flow: app provider setting-কে `ModuleSpeechToText.kt`-এর factory দিয়ে controller-তে map করে → caller `start(callback)` ও `state` collect করে → realtime-এ PCM socket-এ যায়, HTTP provider-এ PCM segment হয় → `stop()` শেষ protocol event/flush নিশ্চিত করে → lifecycle শেষে `dispose()`। Runtime RECORD_AUDIO permission caller-এও নিশ্চিত করো; controller permission না থাকলে Error state দেয়।

## ৩. TTS model ও abstraction

- `tts/model/TTSRequest.kt`: text request এবং MP3/WAV/OGG/AAC/OPUS/PCM `AudioFormat` enum।
- `tts/model/TTSResponse.kt`: সংগৃহীত audio bytes, format, sampleRate/duration/metadata; `AudioChunk` হলো Flow unit—data, format, optional sample rate, `isLast`, metadata। Byte array comparison content-ভিত্তিক।
- `tts/model/PlaybackState.kt`: Idle/Buffering/Playing/Paused/Ended/Error, position, duration, speed, current/total chunk ও error snapshot।
- `tts/provider/TTSProvider.kt`: generic provider contract `generateSpeech(Context, setting, TTSRequest): Flow<AudioChunk>`; optional `promptGuidance` tone instruction দেয়। Chunking বা markdown processing-এ inline tag নষ্ট না হয় দেখো।
- `tts/provider/TTSProviderException.kt`: HTTP status/cause; 408, 429 ও 5xx retryable হিসেবে চিহ্নিত।
- `tts/provider/TTSProviderSetting.kt`: ১৩ config subtype—OpenAI, Gemini, SystemTTS, MiniMax, Qwen, Groq, XAI, MiMo, ElevenLabs, Step, FishAudio, Volcengine, DeepSeek। Provider-specific model/voice/format/style/rate সেটিং এখানেই।
- `tts/provider/TTSManager.kt`: ১৩ adapter instantiate করে sealed setting subtype dispatch; provider prompt guidance-ও দেয়। নতুন provider-র exhaustive mapping-এর স্থান।

### TTS provider adapters

| Class | Endpoint/বিশেষত্ব | Audio |
|---|---|---|
| `providers/OpenAITTSProvider.kt` | OpenAI-compatible `/audio/speech`, Bearer auth, model/voice | সম্পূর্ণ MP3 chunk |
| `providers/GeminiTTSProvider.kt` | `generateContent`, AUDIO modality ও prebuilt voice, response Base64 decode | PCM 24kHz mono 16-bit |
| `providers/SystemTTSProvider.kt` | Android `TextToSpeech`, locale default, rate/pitch; temp WAV file synthesize, পড়ে delete ও engine shutdown | WAV এক chunk, API key লাগে না |
| `providers/MiniMaxTTSProvider.kt` | `/t2a_v2` SSE, hex decode, stream close-এ empty final chunk | MP3 streaming, 32kHz |
| `providers/QwenTTSProvider.kt` | DashScope SpeechSynthesizer SSE, Base64 event; পুরোনো `qwen3-tts*` ও `{WorkspaceId}` reject | setting format/sample rate অনুযায়ী streaming chunks |
| `providers/GroqTTSProvider.kt` | OpenAI-compatible `/audio/speech`, WAV চায় | WAV এক chunk |
| `providers/XAITTSProvider.kt` | xAI `/tts`, text/voice/language | MP3 এক chunk |
| `providers/MiMoTTSProvider.kt` | chat-completions SSE-তে `delta.audio.data`, `common.http.sseFlow`, Base64 decode | PCM 24kHz chunks |
| `providers/ElevenLabsTTSProvider.kt` | `/v1/text-to-speech/{voiceId}`, stability/similarity, `xi-api-key` | MP3 44.1kHz/128kbps |
| `providers/FishAudioTTSProvider.kt` | `/v1/tts`, optional reference ID ও temperature/top-p/speed/chunk/normalize/latency | configured format এক chunk |
| `providers/StepTTSProvider.kt` | `/v1/audio/speech`, Step camelCase fields ও optional instruction; binary body | mp3/wav/pcm/ogg/opus/aac mapping, এক chunk |
| `providers/VolcengineTTSProvider.kt` | V3 unidirectional SSE, resource/request/key headers ও Base64 events; terminal status আবশ্যক | MP3 chunks, শেষ chunk-এ `isLast` |
| `providers/DeepSeekTTSProvider.kt` | `/v1/tools/tts`, PCM চায় ও সম্পূর্ণ body পড়ে | PCM 24kHz; playback-এ WAV header লাগে |

সব adapter `Flow<AudioChunk>` দেয়, কিন্তু সবগুলো network-streaming নয়। অনেক adapter response পুরো পড়ে এক chunk emit করে; MiniMax/Qwen/MiMo/Volcengine SSE-তে একাধিক chunk দেয়। SSE/terminal behavior বদলালে `isLast`, order, cancellation ও buffer/backpressure যাচাই করো।

## ৪. TTS controller ও playback

- `tts/controller/TtsSynthesizer.kt`: provider Flow IO-তে collect করে bytes join করে `TTSResponse`; প্রথম chunk format/sample rate ধরে, empty flow-তে MP3 default। এতে chunk boundaries হারায়।
- `tts/controller/TextChunker.kt`: paragraph ও punctuation boundary-তে text ভেঙে সীমিত দৈর্ঘ্যের `TtsChunk(UUID,index,text)` তৈরি; spoken stream দ্রুত শুরু করতে কাজে লাগে।
- `tts/controller/TtsController.kt`: provider নির্বাচন, max 160 character chunking, queue, পরের দুই chunk prefetch, Deferred cache; retryable IO/provider failure-এ সর্বোচ্চ 3 retry ও exponential delay; speaking/error/current/total/playback state এবং pause/resume/seek/speed/skipNext/stop/dispose পরিচালনা করে। Queue/cache cancellation ও stale chunk handling বদলালে এই class-ই প্রধান।
- `tts/controller/AudioPlayer.kt`: Media3 ExoPlayer facade; playback state flow, pause/resume/stop/clear/release/seek/speed; `play()` শেষ হওয়া পর্যন্ত suspend করে। PCM-কে mono PCM16 WAV-এ wrap করে (sample rate অনুপস্থিত হলে 24kHz); position প্রায় 100ms অন্তর update। Cancellation-এ listener/player cleanup করে।

স্বাভাবিক flow: text → `TextChunker` → `TtsController` queue/prefetch → provider Flow → `AudioPlayer` → `PlaybackState`। শুধু synthesized bytes চাইলে `TtsSynthesizer` ব্যবহার করো। PCM sample rate ও encoding ভুল হলে playback বিকৃত হবে; PCM bytes-কে MP3 হিসেবে ধরো না।

## ৫. Tests, build ও অন্যান্য file

- ASR config tests: `ASRProviderSettingDeepSeekTest.kt`, `ASRProviderSettingMiMoTest.kt`, `ASRProviderSettingStepTest.kt`, `ASRProviderSettingVolcengineTest.kt`; `ASRVoiceTurnTest.kt` lifecycle; `providers/VolcengineASRProtocolTest.kt` framing/decode/turn mapping।
- TTS setting tests: `TTSProviderSettingDeepSeekTest.kt`, `TTSProviderSettingElevenLabsTest.kt`, `TTSProviderSettingFishAudioTest.kt`, `TTSProviderSettingMiMoTest.kt`, `TTSProviderSettingStepTest.kt`। Adapter tests: `providers/MiMoTTSProviderTest.kt`, `VolcengineTTSProviderTest.kt`। `ExampleUnitTest.kt` ও `ExampleInstrumentedTest.kt` scaffold, provider integration coverage নয়।
- `speech/build.gradle.kts`: Android library `me.rerere.speech`, minSdk 26, Java/JVM 17; Compose/serialization, `:common`, OkHttp, coroutines, Media3 ExoPlayer/UI/common ও AndroidX dependencies।
- `speech/src/main/AndroidManifest.xml`: খালি manifest। RECORD_AUDIO permission app manifest ও runtime request-এ আছে কি না পরীক্ষা করো।
- Main source inventory-তে speech-specific strings/resources নেই। Generated `speech/build` output সম্পাদনা কোরো না।

## ৬. পরিবর্তনের কাজের ধাপ

1. ASR/TTS ও realtime/HTTP/one-shot/streaming requirement স্থির করে routing table থেকে নির্দিষ্ট class বেছে পড়ো।
2. ASR-এ setting → `ModuleSpeechToText` factory → controller → helper/protocol → test অনুসরণ করো। Permission, `AudioRecord` release, final flush/frame ও callback/state contract বজায় রাখো।
3. TTS-এ setting → `TTSManager` → adapter payload/response → `AudioChunk` format/sample rate/final marker → consumer যাচাই করো। Response body close, HTTP error, cancellation ও SSE terminal event আলাদা করে দেখো।
4. Settings serialization বদলালে stored config compatibility ও সংশ্লিষ্ট config test আপডেট করো; request/protocol বদলালে pure mapper/processor regression test যোগ করো।
5. Secret/API key, audio bytes বা user text log কোরো না; provider source-এ request JSON logging থাকলে sensitive data exposure বিবেচনা করো। Prompt tone tag markdown strip ও punctuation chunking-এ টিকে কি না যাচাই করো।

### বর্তমান app integration

`app/src/main/java/com/naira/assistant/core/sound/ModuleSpeechToText.kt` ছয় ASR setting-কে ছয় controller-তে map করে। `core/sound/TextToSpeech.kt` `AudioPlayer` ব্যবহার করে। `AssistantApiService.kt`-এ `TTSManager` ও Gemini TTS setting-এর সরাসরি ব্যবহার আছে। App flow বদলালে state collection, caller lifecycle এবং dispose ownership-ও পর্যালোচনা করো।

---

# `terminal` মডিউল: PTY ও terminal emulator guide

## ১. উদ্দেশ্য ও দ্রুত class বাছাই

`terminal` হলো `com.termux.terminal` package-এর standalone Android library। এটি pseudoterminal-এ চলা process-এর input/output নিয়ে VT/xterm-ধাঁচের terminal state, screen, scrollback, escape sequence, color ও Unicode cell layout পরিচালনা করে। বর্তমানে app-এর AI tool system এই module ব্যবহার করে না। কাজের ধরন অনুযায়ী পড়ো:

| দরকার | শুরু করবে | ভূমিকা |
|---|---|---|
| Process/session lifecycle, input/output, resize | `TerminalSession`, `TerminalTransport`, `TerminalSessionClient` | process adapter abstraction ও terminal callback glue |
| Android local shell + PTY | `LocalPtyTransport`, `JNI`, `termux_pty.cpp` | native fork/exec, PTY fd/resize/wait/kill |
| ANSI/VT output parse, cursor/mode/escape sequence | `TerminalEmulator` | terminal protocol state machine |
| screen/scrollback, selection/transcript | `TerminalBuffer`, `TerminalRow` | cell storage, reflow, text extraction ও wide-char handling |
| key event-কে terminal bytes-এ রূপান্তর | `KeyHandler` | cursor/keypad mode ও modifier অনুযায়ী escape code |
| style/color/Unicode width | `TextStyle`, `TerminalColorScheme`, `TerminalColors`, `WcWidth` | cell attributes, palette override ও column calculation |
| emulator-to-UI effects | `TerminalOutput`, `TerminalSessionClient` | redraw/title/clipboard/bell/color/client events |

## ২. Session, transport ও threading

- `TerminalTransport.java`: process backend-এর interface: `start(columns, rows)`, input/output stream, resize, blocking `waitFor`, non-blocking `kill/close`, optional start/exit description। Local PTY বা remote shell adapter-কে এই contract implement করতে হবে। `start()`/`waitFor()` background thread-এ চলে; resize/kill/close main thread-এও আসতে পারে এবং block করা যাবে না।
- `TerminalSession.java`: transport-কে terminal emulator-এর সঙ্গে যুক্ত করে। প্রথম `updateSize()`-এ emulator initialize ও background runner চালু হয়; reader thread process output `ByteQueue`-তে লেখে, main-thread Handler emulator-এ append করে; writer thread terminal input process-এ পাঠায়। `writeCodePoint()` Unicode code point UTF-8-এ encode করে; session resize, reset, title, exit status, finish/cleanup ও callback dispatch পরিচালনা করে। UI rotate/recreate হলে `updateTerminalSessionClient()` দিয়ে client বদলাও—session view-এর চেয়ে দীর্ঘস্থায়ী হতে পারে।
- Session-এ process-start-এর আগে সর্বোচ্চ 4KiB pending input buffer আছে; অতিরিক্ত early input drop হয় যাতে main thread block না হয়। Exit-এ output reader-কে 1 সেকেন্ড drain time দিয়ে queue/transport বন্ধ করে, exit message emulator-এ append করে এবং `onSessionFinished` দেয়।
- `TerminalSessionClient.java`: app/UI callback interface—text/title/session finish, clipboard copy/paste, bell, colors, cursor state/style এবং log methods। নতুন client implement করলে সব callback দিতে হবে।
- `TerminalOutput.java`: `TerminalEmulator`-এর event sink; UTF-8 string/byte output process-এ লেখে এবং title/clipboard/bell/color notification তোলে। `TerminalSession` এটি subclass করে।
- `ByteQueue.java`: synchronized bounded circular byte queue, এক producer/এক consumer, blocking বা nonblocking read; full হলে writer অপেক্ষা করে, close হলে blocked reader/writer জাগে। Session-এ দুই দিকের I/O-র জন্য 4096-byte queue। Close semantics ও main-thread blocking ঝুঁকি মাথায় রেখে capacity/queue ব্যবহার বদলাও।

### Local process implementation

- `LocalPtyTransport.java`: `TerminalTransport`-এর local implementation। `JNI.createSubprocess` থেকে PTY master fd ও PID নিয়ে `ParcelFileDescriptor`/stream বানায়; window resize, process wait, kill এবং fd/stream cleanup করে। Kill-এর সময় process session-এর member child-দেরও কয়েক দফা terminate করার logic আছে; shell process tree cleanup বদলালে এই class-এর `/proc` parsing/helper পরীক্ষা করো।
- `JNI.java`: package-private native boundary; `System.loadLibrary("termux")` করে এবং subprocess create, PTY window size, wait ও fd close expose করে। Native symbol ও library name অবশ্যই CMake target/JNI export-এর সঙ্গে মেলাতে হবে।
- `src/main/cpp/termux_pty.cpp`: JNI C++ implementation। PTY master খোলে, `fork()` করে child-এ `setsid`, slave-কে controlling terminal বানায়, stdio dup করে, cwd বদলে `execve`; parent-কে fd/PID দেয়। Native resize `TIOCSWINSZ`; waitpid exit/signal status দেয়; close fd বন্ধ করে। Fork/exec/credential/environment behavior বদলালে resource cleanup ও error path উভয় পাশে মিলাও।
- `src/main/cpp/CMakeLists.txt`: `termux_pty.cpp` থেকে `termux` shared library তৈরি করে এবং Android `log` link করে; `JNI`-র library name এ target name নির্ভরশীল।

## ৩. Emulator, screen model ও rendering data

- `TerminalEmulator.java`: terminal protocol/state-এর মূল class; xterm-এর subset (VT100-ধাঁচ) emulates। Process bytes incremental parse করে printable code point, C0 control, ESC/CSI/OSC/DCS/device-control sequence চালায়। Cursor/scroll region, tabs, autowrap, alternate screen, saved cursor/state, mouse tracking, keypad/cursor application mode, SGR attributes, title, clipboard, bell, dynamic colors, resize, reset, scroll counter ও selected text পরিচালনা করে। কোনো escape sequence যোগ/সংশোধনে state machine branch এবং সংশ্লিষ্ট protocol test-গুলোই প্রধান। এটি সব terminal standard-এর পূর্ণ implementation ধরে নেওয়া যাবে না।
- `TerminalBuffer.java`: circular row buffer—visible screen ও bounded transcript/scrollback একসঙ্গে রাখে। Logical external row থেকে internal index map, resize/reflow, wrapped-line bookkeeping, scroll, block copy/set/erase, cell style update, transcript/selection/word extraction এবং transcript clear করে। Screen history, selection বা reflow পরিবর্তনে এটি মূল storage class।
- `TerminalRow.java`: এক row-এর char array ও প্রতিটি display column-এর packed style। Cell update, clear, interval copy, occupied-space হিসাব এবং Java UTF-16 index ↔ terminal display column map করে। Combining character একই cell-এর শেষে যুক্ত হয়; wide glyph একাধিক display column দখল করে—row edit-এ boundary বজায় রাখতে হবে।
- `WcWidth.java`: Unicode code point-এর terminal column width (0/1/2) নির্ধারণের interval-table lookup। Combining/control=0, East Asian/emoji ranges সাধারণত 2। `char[]` surrogate pair-ও decode করে। Cursor, wrapping, row alignment বদলালে width behavior ও সংশ্লিষ্ট Unicode tests একসঙ্গে দেখো।
- `TextStyle.java`: foreground/background indexed বা 24-bit color এবং bold/italic/underline/blink/inverse/invisible/strike/protected/dim effect 64-bit `long`-এ encode/decode করে। Row cell-এ style storage layout-এর canonical স্থান; bit layout বদলালে encode/decode ও style test দুটোই আপডেট করো।

## ৪. Keyboard, colors ও callback utilities

- `KeyHandler.java`: Android `KeyEvent`/terminfo key names-কে terminal escape sequence বা control character-এ রূপান্তর করে। Arrow/home/end/function/navigation/numpad/tab/enter/backspace, modifier combination, application cursor ও keypad modes সমর্থন করে। `TerminalEmulator` থেকে mode নিয়ে `getCode(...)` বেছে নেওয়ার integration-এর জন্য; নতুন key mapping-এ `KeyHandlerTest` ও termcap mapping পরীক্ষা করো।
- `TerminalColorScheme.java`: 259 indexed color-এর default xterm palette (16 base, 216 cube, grayscale, foreground/background/cursor) রাখে। `Properties` দিয়ে `colorN`, `foreground`, `background`, `cursor` override করে; invalid key/color-এ exception দেয়। Theme/palette defaults পরিবর্তনে এখানে শুরু করো।
- `TerminalColors.java`: current palette instance—theme default copy/reset এবং OSC control sequence থেকে runtime indexed color override। `parse()` `#RGB/#RRGGBB/#RRRGGGBBB/#RRRRGGGGBBBB` ও `rgb:r/g/b` format parse করে; invalid input sentinel 0। Default scheme class-wide shared; multi-theme isolation দরকার হলে static scheme ownership খেয়াল করো।

## ৫. ব্যবহার প্রবাহ

1. কোনো consumer concrete `TerminalTransport` (এই module-এ `LocalPtyTransport`) এবং `TerminalSessionClient` দিয়ে `TerminalSession` তৈরি করে। Local constructor shell path/cwd/args/env নেয়; remote transport একই interface implement করতে পারে।
2. `updateSize(columns, rows)` আগে ডাকো—এতেই emulator তৈরি ও process start হয়। এরপর stream I/O background thread-এ চলে; screen/state mutation ও callbacks main thread-এ প্রত্যাশিত।
3. Process output → `TerminalSession` reader/queue → `TerminalEmulator.append()` → `TerminalBuffer/TerminalRow` update → client text-changed callback। User/key input → `write()`/`writeCodePoint()` → output queue → transport stream → process।
4. Session শেষ/বন্ধ হলে `finishIfRunning()` force kill করে; session callback-এ finish event আসে এবং cleanup transport/queue close করে। UI client reference stale হলে `updateTerminalSessionClient()` ব্যবহার করো।
5. App-এ আর AI-facing shell বা terminal tool নেই; `:terminal` স্বাধীন library module হিসেবে রাখা হয়েছে।

## ৬. Test ও build file map

- `terminal/build.gradle.kts`: Android library namespace `me.rerere.terminal`, minSdk 26, compileSdk 37.1, Java/Kotlin 17, CMake 3.22.1; native external build ও JUnit। Android utility class-নির্ভর JVM test-এর জন্য `unitTests.isReturnDefaultValues = true`।
- `terminal/src/main/AndroidManifest.xml`: বর্তমানে খালি manifest।
- `terminal/.gitignore`: build/generated output ignore policy। `terminal/LICENSE` ও root `terminal/LICENSE`: upstream license notice; implementation re-use/distribution হলে license terms পড়ো।
- Unit tests `terminal/src/test/java/com/termux/terminal`: `TerminalTestCase` common harness; `TerminalTest` parser integration; `TerminalRowTest`, `ScreenBufferTest`, `TerminalBufferTest`, `HistoryTest`, `ResizeTest`, `ScrollRegionTest`, `CursorAndScreenTest`, `RectangularAreasTest` storage/cursor/scroll/reflow; `TextStyleTest`, `WcWidthTest`, `UnicodeInputTest` style/Unicode; `KeyHandlerTest`; `ByteQueueTest`, `TerminalSessionTest`, `LocalPtyTransportTest` I/O/lifecycle; `ControlSequenceIntroducerTest`, `DeviceControlStringTest`, `OperatingSystemControlTest`, `DecSetTest` escape protocol behavior। সংশ্লিষ্ট behavior বদলালে এই cluster থেকে regression coverage বেছে নাও।

## ৭. নিরাপদ পরিবর্তনের ধাপ

1. পরিবর্তনের স্তর চিহ্নিত করো—process/PTY, session concurrency, protocol parser, screen storage, key encoding, style বা Unicode width—তারপর সংশ্লিষ্ট class ও test cluster পড়ো।
2. PTY/native পরিবর্তনে `TerminalTransport` contract, Java `JNI` declaration, C++ JNI symbol, CMake target/library name, fd/PID lifetime, process exit ও child cleanup একসঙ্গে যাচাই করো।
3. Session callback/queue পরিবর্তনে thread ownership, bounded-queue backpressure, startup pending input, shutdown wake-up, output drain এবং main-thread nonblocking নিয়ম বজায় রাখো।
4. Parser/storage পরিবর্তনে partial escape sequence-এর মাঝখানে chunk boundary, main/alternate screen, scrollback, resize/reflow, wide/combining glyph, protected cell এবং OSC color/reset behavior বিবেচনা করো।
5. সংশ্লিষ্ট JVM test চালাও বা স্পষ্টভাবে না চালানোর কথা জানাও; native C++/JNI পরিবর্তনে Android ABI build/load পথও যাচাই করতে হবে। Generated `terminal/build` ও `.cxx` সম্পাদনা কোরো না।

---

# `app` মডিউল: application architecture ও class lookup

## ১. Scope ও কোথা থেকে শুরু করবে

`app` হলো Android application module `com.naira.assistant`; এটি `:ai`, `:common`, `:speech`, `:onnx` এবং Supabase, NewPipe, Ktor, Media3, Compose dependencies একত্র করে। `app/src/main/java`-তে 211টি Kotlin source file আছে। দ্রুত routing:

| কাজ | প্রথমে পড়বে |
|---|---|
| app startup, Activity, app-wide dependency | `NairaApp.kt`, `MainActivity.kt`, `di/AppModule.kt` |
| chat, AI stream, tool call, continuation | `presentation/main/AssistantViewModel.kt` → `ai/AssistantApiService.kt` → `core/tools/ToolCallDispatcher.kt`, `tool/ToolRegistry.kt` |
| কোন tool/skill উপযুক্ত খুঁজে বের করা | `core/tools/ToolSearchEngine.kt`, `Bm25Index.kt`, `tool/ToolRegistry.kt`, `core/tools/skill/SkillCatalog.kt`, `ai/SkillTools.kt` |
| নির্দিষ্ট device/calendar/task/note/etc action | grouped feature হলে `tool/builtin/<Feature>Management.kt`, অন্যথায় `core/tools/definition/<feature>ToolDefinition.kt` → `core/tools/ToolCallDispatcher.kt`/matching executor → repository/service |
| voice conversation বা Gemini Live | `core/sound/VoiceConversation.kt`, `VoiceSessionFactory.kt`, `VoiceSessionController.kt`, `sound/live/*` |
| ASR/TTS settings বা engine | `domain/settings/AsrProviderSettingsStorage.kt`, `core/sound/ModuleSpeechToText.kt`, `SpeechToText.kt`, `TextToSpeech.kt` |
| database model/query | `core/database/<feature>/{...Item, ...Repository, Sqlite...Database}.kt` |
| Supabase auth/database/realtime/storage/functions | `core/service/SupabaseClientProvider.kt`, `SupabaseAuthService.kt`, `SupabaseRestClient.kt`, `core/sync/*`, `core/service/CloudSettingsRepository.kt` |
| screen UI/navigation/theme | `presentation/**`, `core/navigation/*`, `core/theme/*` |

Feature work-এ entry point → `ToolSpec` schema → dispatcher/executor → storage/service → UI/tests chain অনুসরণ করো। `ToolSpec` হলো AI-কে দেওয়া capability contract; executor হলো বাস্তব কাজ, দুটো গুলিয়ে ফেলো না। Legacy-named `*ToolDefinition.kt` feature files now return `ToolSpec`.

## ২. Application entry ও app-wide state

- `NairaApp.kt`: `Application`, app-level `ViewModelStoreOwner`; Supabase auth initialization, `AppVisibilityTracker`, `AppMediaPlayer`, legacy settings cleanup, NewPipe setup ও playback notification observer শুরু করে। process lifetime coroutine scope এখানেই। Startup initialization যোগ করলে order/IO/main-thread এবং application-lifetime cleanup দেখো।
- `MainActivity.kt`: edge-to-edge Compose host এবং `naira://auth-callback` Supabase email-confirmation/password-recovery handler; `UserSettingsStorage`-এর theme preference পড়ে `NairaTheme` ও `NairaNavScaffold` render করে। Activity-level UI/system bar ও auth deeplink পরিবর্তনে এখানে শুরু করো।
- `di/AppModule.kt`: speech-to-text ও text-to-speech factory; selected language-কে STT language tag-এ রূপ দিয়ে `SpeechToTextFactory`/`TextToSpeech`-এ দেয়। এখানে সরল factory pattern আছে, পূর্ণ DI container নয়।
- `domain/FunctionCall.kt`: model/tool call-এর নাম ও JSON arguments বহনকারী domain object; AI output থেকে app dispatcher পর্যন্ত boundary।
- `domain/NavDestination.kt`, `core/navigation/Routes.kt`, `NairaNavScaffold.kt`: app destination enum, route constants এবং navigation host/scaffold। নতুন screen-এর route ও destination উভয় ব্যবহার খুঁজে আপডেট করো।
- `presentation/main/AssistantViewModel.kt`: chat state ও orchestration facade; message/history, streaming agent event, tool execution, specialist delegation, voice, cancellation ও UI state একত্র করে। Chat behavior পরিবর্তনে এই class ও `AssistantApiService` দুটোই দেখো; composable-এ network/tool business logic রাখার বদলে ViewModel flow বজায় রাখো। `UiMessage`, `UiToolCall`, run context একই ফাইলে UI/model boundary data।
- `presentation/main/AssistantMood.kt`: streamed/finished assistant response থেকে mood/response display data তৈরি; mood/error presentation mapping এখানে।
- `orb/Assistant.kt`: animated assistant orb-এর state (`Idle/Listening/Thinking/Speaking`), palette ও Compose visual; conversation state machine নয়।

## ৩. AI request, agent, history ও prompt

- `ai/AssistantApiService.kt`: provider/model setting তৈরি, `ProviderManager` ও TTS manager ব্যবহার, `streamChat()`-এ system/user messages + registered tool schemas দিয়ে `runAgent` stream করে। Concrete tools সরাসরি model-কে দেওয়া হয়; skill lookup cache, inferred request interpretation, batched independent tool calls, retry/step continuation এবং specialist delegation-এর central API। Provider/model/tool behavior বদলালে এখানে orchestration এবং `AssistantViewModel` event handling একসঙ্গে অনুসরণ করো। `AssistantToolResult` text JSON-এর সঙ্গে optional image bytes/MIME বহন করে। `close()`/request cancel lifecycle-ও এখানকার।
- `ai/AgentOrchestrator.kt`: specialist role/task/delegation model, সীমা এবং progress/result orchestration; parallel specialist work বা progress UI-র জন্য।
- `ai/IntentResolution.kt`: user-এর সরাসরি/সংক্ষিপ্ত/বাংলা request normalize করে `ResolvedRequest` (interpretation, contextual skill-search query, inferred capability hints) দেয়; prompt interpretation ও skill lookup-এ সহায়তা করে, actual tool execution নয়।
- `ai/ConversationHistory.kt`: AI message-কে app-এর persisted chat history/UI message representation-এ রূপান্তর ও trimming/selection policy; history prompt construction বদলালে এখানেও দেখো।
- `ai/AssistantSampling.kt`: model, reasoning level ও thinking mode অনুযায়ী sampling/generation params নির্বাচন; provider support logic বদলালে test রাখো।
- `ai/SkillTools.kt`: `find_skills` ও `get_skill` tool result বানায়, catalog skill schema/tool availability দিয়ে filtering করে।
- `core/prompt/Instructions.kt`: assistant character, user facts, language/relationship, tool capability ও runtime notices মিশিয়ে system instruction তৈরি করে। User instruction/prompt format change এখানে এবং `AssistantSettingsStorage`-এ দেখো।
- `core/prompt/character/AssistantRegistry.kt`: Naira/Venom/Jervis character registry ও prompt lookup; `NairaPrompt.kt`, `VenomPrompt.kt`, `JervisPrompt.kt` তাদের persona text।
- `core/prompt/character/util/Character.kt`, `CharacterGender.kt`, `core/prompt/user/User.kt`: prompt persona/user profile-এর ছোট model।
- `core/prompt/character/{naira,venom,jervis}`-এর prompt file-এ শুধু সংশ্লিষ্ট persona update করো; shared instruction rule `Instructions`-এ।

## ৪. Tool schemas, direct dispatch ও skills

- `tool/domain/Tool.kt`: canonical `ToolSpec` declaration (`name`, `description`, `parameters`) plus the reusable `Tool` interface and JSON Schema builders. Keep the provider declaration shape unchanged.
- `tool/domain/ToolSpecCompat.kt`: converts existing Kotlinx JSON parameter schemas to/from the app's custom JSON representation and creates `ToolSpec` declarations from feature factories.
- `tool/builtin/MemoryManagement.kt` and `tool/domain/callback/MemoryStore.kt`: one `memory_management` tool groups `read_memories`, `insert_memories`, `list_memories`, `search_memories`, `update_memories`, `remove_memories`, and `merge_memories` actions behind a storage callback. `tool/builtin/SupabaseMemoryStore.kt` adapts that callback to `MemoryRepository`; preserve numeric IDs, category/importance/tags and atomic merge behavior.
- `core/tools/definition/*.kt`: feature-specific schema factories; despite legacy file names, these return `ToolSpec` via `toolSpec(...)`.
- `tool/ToolRegistry.kt`: owns the built-in `ToolSpec` catalog, checks unique names/required permission-tool invariants, filters plugin tools and records parallelizable tool names outside the schema. It also retains the instance-based custom registry API. New app tools must be wired into this catalog, the `core/tools` dispatcher/executor path and tests.
- `core/tools/ToolSearchEngine.kt`: BM25 search over tool names, descriptions and parameter names. This compatibility/search helper is not part of the chat model's direct tool declarations; search results are not execution.
- `core/tools/Bm25Index.kt`: shared tokenization/BM25 score implementation—tool search ও skills search উভয় ব্যবহার করে। Token/ranking change দুই feature-এর behavior বদলায়।
- `core/tools/ToolExecutor.kt`: schema subset validation—required field, primitive/object/array type ও enum check; tool handler নিজস্ব semantic validation-এর বিকল্প নয়।
- `core/tools/ToolCallDispatcher.kt`: plugin availability, registered name, schema validation, permission-gated screen/random-photo execution, IO dispatch এবং error/cancellation normalization; `FunctionCall`-কে registered executor-এ পাঠায়। Policy/timeout/permission/cancellation behavior বদলালে এখানেই শুরু করো।
- `tool/ToolRegistry`-এর `definitions` তালিকাই available tool inventory; `settingsPermissionRequiredNames`-এ থাকা tool missing হলে registry invariant fail করে। `customPluginTools` বর্তমানে weather/cricket tools-এর availability gate।
- `core/tools/skill/SkillDefinition.kt`: skill origin, when-to-use/avoid, ordered `SkillStep`, pitfalls ও success criteria model; tool call নিজে করে না।
- `core/tools/skill/SkillCatalog.kt`: built-in skill library, BM25-based search, skill tools/steps filter ও state; 21টি playbook আছে। Skill instruction বদলালে যখন ব্যবহার/না-ব্যবহার/step order প্রভাবিত হয় তখন catalog-এর entry বদলাও।
- `core/tools/skill/SkillStore.kt`: user-created/stored skill persistence ও model `StoredSkill`; skill save/update/delete/storage rules-এ ব্যবহার।
- `core/tools/skill/Skills.kt`: app-এর skill catalog + stored skill একত্র করার facade/eligibility behavior।
- `core/tools/executor/ToolArgumentParsing.kt`: shared JSON tag/list argument parsing ও normalization; executor-এ একই parsing semantics দরকার হলে ব্যবহার করো।

### Tool declaration → implementation map

Definition file AI-facing schema/description তৈরি করে; একই feature executor file external side effect/query চালায়। নিচের map থেকে প্রয়োজনীয় feature-এ নামো:

| Feature/capability | Definition | Executor/service/storage |
|---|---|---|
| alarm, timer | `tool/builtin/AlarmManagement.kt` (`alarm_management` actions) | `tool/domain/callback/AlarmStore.kt`, `tool/database/AndroidAlarmStore.kt`, `executor/AlarmToolExecutor.kt`, `core/database/alarm/*`, Android Alarm APIs |
| calendar events | `tool/builtin/CalendarManagement.kt` (`calendar_management`: `create_calendar_events`, `read_calendar_events`, `list_calendar_events`, `update_calendar_events`, `delete_calendar_events`) | `tool/domain/callback/CalendarStore.kt`, `tool/database/AndroidCalendarStore.kt`, Android Calendar Provider |
| todos | `tool/builtin/TodoManagement.kt` (`todo_management`: `create_todos`, `read_todos`, `update_todos`, `delete_todos`, `list_todos`, `search_todos`, `mark_todos_done`, `mark_todos_undone`) | `tool/domain/callback/TodoStore.kt`, `tool/database/SqliteTodoStore.kt`, `core/database/todo/*` |
| reminders | `tool/builtin/ReminderManagement.kt` (`reminder_management` actions) | `tool/domain/callback/ReminderStore.kt`, `tool/database/RepositoryReminderStore.kt`, `executor/ReminderToolExecutor.kt`, `core/database/reminder/*`, Supabase reminder sync |
| notes | `tool/builtin/NotesManagement.kt` (`notes_management` actions: `create_notes`, `read_notes`, `update_notes`, `delete_notes`, `list_notes`, `search_notes`) | `tool/domain/callback/NotesStore.kt`, `tool/database/SqliteNotesStore.kt`, `core/database/note/*` |
| long-term memory | `tool/builtin/MemoryManagement.kt` (`memory_management` actions: `read_memories`, `insert_memories`, `list_memories`, `search_memories`, `update_memories`, `remove_memories`, `merge_memories`) | `tool/builtin/SupabaseMemoryStore.kt`, `tool/domain/callback/MemoryStore.kt`, `core/tools/ToolCallDispatcher.kt`, `core/database/memory/*`, Supabase memory repository |
| device info/toggles/current time/app installation checks | `tool/builtin/DeviceManagement.kt` (`device_management` actions) | `ToolCallDispatcher.kt`, `AppToolExecutor.kt`, `DeviceToolExecutor.kt`, `DeviceToggleToolExecutor.kt`, `TimeToolExecutor.kt` |
| phone screen/app/alert/notification control | `tool/builtin/PhoneControl.kt` (`phone_control` actions) | `ToolCallDispatcher.kt`, `ScreenToolExecutor.kt`, `AppToolExecutor.kt`, `MediaToolExecutor.kt`, `NotificationToolExecutor.kt`, `core/service/screen/NairaAccessibilityService.kt` |
| media status/playback/volume | `tool/builtin/MultimediaManagement.kt` (`multimedia_management` actions) | `ToolCallDispatcher.kt`, `MediaToolExecutor.kt`, `core/sound/AppMediaPlayer.kt`, `MediaSessionController.kt` |
| YouTube lookup/playback | `NewPipeToolDefinition.kt` (`search_stream` and playback tools) | `NewPipeToolExecutor.kt`, NewPipe utilities, `VideoPlaybackController.kt` |
| Wikipedia search/read | `WikipediaToolDefinition.kt` | `WikipediaToolExecutor.kt`, `WikipediaApiService.kt` |
| weather | `tool/builtin/LiveWeatherReport.kt` (`live_weather_report`) | `ToolCallDispatcher.kt`, `WeatherToolExecutor.kt`, `WeatherService.kt` (weather plugin gate) |
| cricket scores/fixtures/scorecard | `tool/builtin/LiveCricketReport.kt` (`live_cricket_report` actions) | `ToolCallDispatcher.kt`, `CricketToolExecutor.kt`, `CricApiService.kt` (cricket plugin gate; no news-feed API) |
| email/contact/SMS/share | `tool/builtin/CommunicateManagement.kt` (`communicate_management`: `compose_email`, `compose_message`, `share_text`, `find_email_contact`) | `ToolCallDispatcher.kt`, `CommunicationToolExecutor.kt`, `EmailContactStorage.kt`, Android intents/permissions |
| notification/toast | `NotificationToolDefinition.kt` | `NotificationToolExecutor.kt`, `AssistantNotifier.kt` |
| random number/boolean/photo | `tool/builtin/RandomManagement.kt` (`random_management` actions) | `ToolCallDispatcher.kt`, `RandomToolExecutor.kt` |
| assistant info | `NairaDeveloperInfoToolDefinition.kt` | `NairaDeveloperInfoToolExecutor.kt` |
| tool name/description helper | `UniversalToolDescription.kt` | shared helper for tool schema descriptions |

The tool families are broken into individual definitions/executors, rather than one file per action. For a requested tool, use the mapping above and search that file for its exact `execute...`/`...Tool()` function. `ToolCallDispatcher` owns common validation and policy; executor owns provider/platform interaction and domain result mapping.

## ৫. Storage, local database ও cloud sync

### SQLite/domain repositories

- `core/database/chat/ChatMessage.kt`: chat author/message/session persistence models; `ChatRepository.kt` is repository contract; `SqliteChatDatabase.kt` keeps local Recent history, while `core/sync/SupabaseChatHistoryStore.kt` mirrors new signed-in turns and deletes sessions in Supabase. Chat persistence/ordering/schema change হলে এগুলো একসঙ্গে দেখো।
- `core/database/note/NoteItem.kt`, `NoteRepository.kt`, `SqliteNoteDatabase.kt`: note model, storage contract ও local SQLite implementation; search/update/delete executor repository path দিয়ে করে।
- `core/database/todo/TodoItem.kt`, `TodoRepository.kt`, `SqliteTodoDatabase.kt`: priority/status সহ todo model, repository contract ও SQLite CRUD/search।
- `core/database/alarm/AlarmItem.kt`, `AlarmRepository.kt`, `SqliteAlarmDatabase.kt`: app's alarm model/contract/SQLite metadata; actual OS alarm scheduling executor-এ, DB-তে নয়।
- `core/database/reminder/ReminderItem.kt`, `ReminderRepository.kt`: recurrence/status/priority-সহ reminder model ও `StateFlow` repository contract; active production provider `SupabaseReminderRepository`।
- `core/database/memory/MemoryItem.kt`, `MemoryCategory.kt`, `MemoryRepository.kt`, `MemoryTagging.kt`: categorized memory model, repository contract, tagging/token normalization; local/Supabase implementation ও memory executor এগুলো ব্যবহার করে।
- `core/database/LegacyDatabaseFiles.kt`: legacy database file/name cleanup helper; destructive migration/cleanup change করলে migration test ও backup policy পড়ো।
- Repository interface আগে দেখো, implementation পরে; tool executor-কে DB implementation-এ জুড়ে দিলে testability/ownership নষ্ট হতে পারে।

### User settings, key ও contact storage

- `domain/settings/AssistantSettingsStorage.kt`: assistant name/character, language, relationship ও thinking mode; `AssistantCharacter` prompt background/voice mapping তৈরি করে। Character names/old aliases migration-safe রাখতে `fromName()` দেখো।
- `domain/settings/ApiKeyStorage.kt`: provider selection, Gemini/OpenRouter/Tokens BD/custom model/base URL, API keys, TTS/cricket/weather plugin keys ও uninstalled flags SharedPreferences-এ রাখে। Source contract key access; logging/serialization-এ secret expose কোরো না।
- `domain/settings/AsrProviderSettingsStorage.kt`: ASR provider enum/settings এবং Android Keystore-backed encrypted API-key preferences; key rotation/crypto compatibility পরিবর্তনে encrypted payload migration ভাবো।
- `domain/settings/SpeechSettingsStorage.kt`: speech engine/voice and speech output settings SharedPreferences।
- `domain/settings/AccountSettingsStorage.kt`: user profile fields, gender/language enums ও locale metadata; account/profile UI use করে।
- `domain/settings/AdditionalSettingsStorage.kt`: background wake-word, interface/theme/network preferences; `InterfaceSettingsStorage`-এ assistant avatar type (`orb`/`female_1`) ও persistable face-image URI থাকে।
- `domain/settings/EmailContactStorage.kt`: per-user contact persistence, email validation, duplicate prevention, sorted lookup/save/replace/remove; email composition executor-এ recipient resolve করতে পারে।
- `domain/settings/SensitiveContentSettings.kt`: user/device-scoped sensitive-content preference।
- `domain/settings/UserSettingsStorage.kt`: Supabase-synced non-secret theme/font/history/memory/voice flags-এর in-memory cache; process-local state—durable persistence একে ধরে নিও না।
- `domain/settings/LoginStateStorage.kt`: login/account-related local state. (Fileটি `domain/` root-এ, `domain/settings/` নয়।)
- `domain/settings/AssistantProviderInfo.kt`: provider metadata—API type, base URL policy, default/fallback model, custom-model/key normalization rules। Provider addition এ enum `AssistantProvider` (`ApiKeyStorage.kt`) ও metadata match করাও।
- `domain/settings/RelationType.kt`: assistant-user relationship enum/ID conversion; prompt formality এ ব্যবহার।
- `domain/settings/LegacySettingsCleanup.kt`: unsupported old preferences/API key entries সরায়; launch path `NairaApp` থেকে fire-and-forget। Supported key allowlist বদলালে legit saved values যেন না মোছে যাচাই করো।

### Supabase/cloud sync

- `core/service/CloudSettingsRepository.kt`: local/remote store abstraction, `CloudSettings`/partial patch, pending intent persistence, serialized synchronize, server verification ও retryable failure result। Cloud settings sync semantics এখানে; patch failure-এ pending patch থাকে।
- একই file-এ `SharedCloudSettingsLocalStore` local SharedPreferences ও storage wrappers-এ non-secret settings apply করে; `SupabaseCloudSettingsRemoteStore` PostgREST client দিয়ে cloud settings পড়ে/লেখে। Public API বাড়ানোর আগে এই file-এর interface, merge/null semantics ও per-user key policy বোঝো।
- `core/sync/SupabaseReminderRepository.kt`, `SupabaseMemoryRepository.kt`: backward-compatible class names সহ Supabase/PostgREST-backed `StateFlow` repository; refresh ও CRUD। User switch/logout হলে stale data leakage না হয় নিশ্চিত করো।
- `core/sync/SupabaseApiKeyStore.kt`: backward-compatible name সহ account-scoped provider/service key record sync/CRUD, Supabase auth boundary।
- `core/service/SupabaseClientProvider.kt`: process-wide Kotlin Supabase SDK client; installs Auth, Postgrest, Realtime, Storage and Functions, configures the `naira://auth-callback` URI, uses Ktor CIO for WebSocket support, and mirrors auth status. New Supabase service calls should use this client rather than constructing raw HTTP clients.
- `core/service/SupabaseAuthService.kt`: app-facing email auth API backed by the SDK Auth plugin. SDK-managed sessions are canonical; `SupabaseSession.kt` reads and migrates legacy SharedPreferences sessions during auth initialization. It also parses Android auth callback payloads and exposes safe user-facing auth error messages.
- `core/service/SupabaseRestClient.kt`: small compatibility adapter for existing JSON-map callers; query, upsert, filtered update and delete operations use the SDK Postgrest plugin. Add realtime subscriptions through the shared client’s Realtime plugin; Storage and Functions are installed for feature use but have no current app caller.
- `core/sync/SupabaseChatHistoryStore.kt`: creates/updates the authenticated user's conversation row and idempotently upserts message rows after a turn is locally persisted; deleting a Recent session also deletes its cloud parent row, cascading to messages. Existing conversations are not backfilled automatically.
- `gradle/libs.versions.toml` and `app/build.gradle.kts`: Supabase SDK BOM/modules and Ktor CIO engine dependency. Supabase URL/key are read from Gradle properties, environment variables, or local `local.properties` and emitted to `BuildConfig`; never commit the local config or log key values.
- `docs/supabase-schema.sql`: profile, settings, memory, reminder ও provider-key tables/RLS policies; schema/field/enum mapping বদলালে SQL ও app mapping একসঙ্গে আপডেট করো।
- `docs/chat_history.sql`: per-message history table, grouped by `conversation_id`, linked to `conversations`, and protected by user-scoped RLS.
- `docs/conversation.sql`: per-user conversation/session table referenced by `chat_history`; run it before `docs/chat_history.sql`.
- `core/service/NetworkConnectivity.kt`: network reachability observer/state; network-aware UI/sync behavior এখানে।

## ৬. Voice/audio, media, notifications ও device service

- `core/sound/SpeechToText.kt`: app abstraction `SpeechToText`, Partial/Final event, `SttException`, Android system recognizer factory/implementation। User language tag, recognizer availability/error mapping change হলে এখানে।
- `core/sound/ModuleSpeechToText.kt`: persisted `AsrProviderSettings` থেকে `:speech` module controller নির্বাচন, provider credentials mapping ও lifecycle wrapper; আগে পড়া speech module class guide-এর app bridge।
- `core/sound/TextToSpeech.kt`: app-level speech engine enum ও playback orchestration; system/custom TTS, chunk queue, prefetch, spoken tracking and `AudioPlayer` integration। User-facing read-aloud behavior এখানকার; provider wire protocol `:speech`-এ।
- `core/sound/VoiceConversation.kt`: user-turn state machine, mic/input, assistant generation, tool-call/event response ও voice output coordination; voice interaction behavior change করলে প্রধান controller।
- `core/sound/VoiceSessionController.kt`, `VoiceSessionFactory.kt`, `VoiceChatController.kt`, `VoiceSession.kt`: voice-pipeline contract/types, selected engine অনুযায়ী controller factory, chat callback/reply model, UI session binding। Engine/pipeline dispatch ও lifecycle এদের মধ্যে বিভক্ত।
- `core/sound/WakeWordDetector.kt`: ONNX `:onnx` asset/model থেকে wake phrase detect, audio capture/state; keyword and token vocabulary contract `WakeWordKeywordsTest`-এর সঙ্গে বজায় রাখো।
- `presentation/main/WakeWordForegroundService.kt`: foreground microphone/media playback service; wake-word lifecycle ও background voice session চালায়। Manifest service type/notification/permission বদলালে service এবং manifest উভয় দেখো।
- `core/sound/live/GeminiLiveProtocol.kt`: Gemini Live model config, function declaration/call/response, server event parse/serialize protocol data; wire format tests এখানকার।
- `core/sound/live/GeminiLiveSession.kt`: Gemini Live WebSocket session, setup, audio input/event dispatch, tool call/reconnect/go-away/error lifecycle।
- `core/sound/GeminiLiveConversation.kt`: live session-কে app conversation, transcript, tool, spoken audio ও voice-turn behavior-এ যুক্ত করে।
- `core/sound/live/GeminiLiveAudioInput.kt`, `GeminiLiveAudioOutput.kt`: microphone PCM capture/encoding ও streamed PCM playback/audio focus/interruption queue; barge-in/latency/audio resource কাজ এখানে।
- `core/sound/GeminiSchemaSanitizer.kt`: tool JSON schema-কে Gemini-supported schema subset-এ রূপ দেয়; provider-specific schema incompatibility এলে raw tool definition না বদলে sanitizer দেখো।
- `core/sound/SpokenSpeechTracker.kt`: source text ranges ও ইতিমধ্যে উচ্চারিত text spans মিলিয়ে duplicate/overlap speech আটকায়/track করে; streamed response TTS chunk boundary behavior এখানে।
- `core/sound/AppMediaPlayer.kt`: app-wide Media3 player singleton/state, queue/playback/volume/media callbacks; lifecycle owner application-level।
- `core/sound/MediaSessionController.kt`, `core/notify/MediaNotificationController.kt`: system media session/transport controls ও Media3 notification; background playback integration।
- `core/sound/VideoPlaybackController.kt`: app video playback request/target handoff; `VideoPlaybackDialog` UI-র সঙ্গে সংযোগ।
- `core/notify/AssistantNotifier.kt`: toast vs notification delivery policy, visibility/state, Android notification permission/result model; tool/user-facing notification path।
- `core/notify/AppVisibilityTracker.kt`: Application activity lifecycle থেকে foreground/visible state; toast/notification choice-এ ব্যবহৃত।
- `core/service/screen/NairaAccessibilityService.kt`: Android AccessibilityService—screen tree/read, gesture action ও screenshot result। `ScreenAccessEnablement.kt` settings access check/launch flow দেয়; screen tool definitions/executor ওই service-এর ওপর নির্ভর করে। Permission off থাকলে action success দাবি কোরো না।
- `core/service/image/InlineImage.kt`: inline image URI/bytes load ও MIME mapping; `GeminiImageGenerationService.kt` Gemini image generation; `ImgbbStorage.kt` image hosting upload/response DTO। Image size, network, MIME/private user photo handling তিন পথেই বিচার করো।
- `core/service/wikipedia/WikipediaApiService.kt`, `weather/WeatherService.kt`, `cricket/CricApiService.kt`: external service API client/response models; executor শুধু tool arguments ও user-facing result map করে।

## ৭. UI, settings, utility ও resource file groups

UI files সাধারণত Compose presentation; state/domain logic বদলালে ViewModel/service/repository-তে কাজ করো, screen composable-তে কেবল presentation রাখো।

- Root screens: `presentation/splash/SplashScreen.kt`; auth-এর `presentation/auth/pages/{LoginScreen,RegisterScreen,ResetPasswordScreen}.kt` ও `auth/components/AuthComponents.kt`।
- Main experience: `presentation/main/MainScreen.kt`, `pages/{ChatPage,CustomizePage,HomePage,ProfilePage,RecentPage}.kt`, `VoiceSession.kt`; components `{AssistantNavigation,AssistantHero,Header,AppDrawer,HomeCards,NavIcons,ImageViewerDialog,MusicPlayerDialog,VideoPlayerDialog,MediaScrubber,ReminderInboxDialog}.kt`। Chat rendering/stream UI ChatPage; app shell/tab/drawer MainScreen/components; drawer Customize route/state MainScreen-এ, avatar preference ও persisted image URI `InterfaceSettingsStorage`-এ, আর home face/orb rendering `AssistantHero`-তে। `images/character/CharacterNaira.kt` passes drawable resource IDs to Coil `AsyncImage`; its mouth assets are complete portrait frames, so speaking swaps the full face frame, with a 260 ms level-driven hold and 220–360 ms synthetic frame interval, while blinking overlays the eye region. Modal player/viewer state সংশ্লিষ্ট controller থেকে।
- Settings framework: `presentation/settings/screen/{SettingsScreen,SettingsTree,SettingsState}.kt`; `model/SettingsModels.kt`; `page/{SettingsPageContext,CategoryNameUi}.kt`; `permission/SettingsPermissions.kt`; `component/{SettingsComponents,SettingsDialogs,SettingsStyle}.kt`; category pages `page/category/{AboutSettingsPage,AiProvidersSettingsPage,AssistantSettingsPage,DataManagementSettingsPage,EmailSettingsPage,PermissionsSettingsPage,PreferencesSettingsPage,ProfileSettingsPage,SpeechVoiceSettingsPage,WhatsAppSettingsPage}.kt`। নতুন setting-এ model/schema, storage, cloud sync (যদি synced), category page ও permission flows একত্রে দেখো।
- Other feature screens: `presentation/extensions/{ExtensionsScreen,DiscoverExtensionsScreen}.kt`, `presentation/plugins/{PluginsScreen,DescriptionScreen}.kt`, `presentation/schedule/ScheduleScreen.kt`, `presentation/memories/MemoriesScreen.kt`। Plugin installation/availability app tool plugin gate-এ প্রতিফলিত কি না যাচাই করো।
- Navigation/design: `core/navigation/{Routes,NairaNavScaffold}.kt`; `core/theme/{Color,Dim,Theme,Type}.kt`; `domain/{NavDestination,HeroCopy,Inspiration}.kt`। Theme token বদলালে Compose component hard-coded color এড়াও।
- Shared device/time/media helpers: `core/util/{DateUtils,GreetingProvider,NewPipeExtractorInstance,NewPipeDownloaderImpl,YouTubeLinkFormat}.kt`; date/time zone parsing-এর জন্য DateUtils, app greeting schedule-এর জন্য GreetingProvider, NewPipe init/downloader extractor ও YouTube URL helper-এর জন্য matching file।
- `core/config/Enviroment.kt`: BuildConfig/environment/provider configuration bridge; spellingসহ filename এভাবেই আছে।
- `domain/settings/`-এর storage ও enum/model উপরের settings section-এ বর্ণিত; `domain/` root-এ `FunctionCall.kt`, `HeroCopy.kt`, `Inspiration.kt`, `LoginStateStorage.kt`, `NavDestination.kt`।
- Compose model/inner helper-ও feature file-এ nested থাকতে পারে; বিশেষ করে `AssistantViewModel`, `ToolCallDispatcher`, `AssistantApiService`, tool definitions/executors ও settings model-এ nested type পরিবর্তনে caller/test খুঁজো।

## ৮. Permissions, manifest, build, assets ও tests

- `app/build.gradle.kts`: application id `com.naira.assistant`, minSdk 26, targetSdk 37, compileSdk 37.1, version metadata, ABI split (armeabi-v7a/arm64-v8a/x86/x86_64), Compose/serialization, Supabase, Ktor, Media3, `:ai/:common/:speech/:onnx` dependencies। Wake-word tests onnx assets path input হিসেবে নিবন্ধিত।
- `app/src/main/AndroidManifest.xml`: internet/network, RECORD_AUDIO/audio settings/foreground service, media, calendar, alarm/notification, wake lock, settings, boot, Bluetooth/Wi-Fi/app discovery permissions ও speech/TTS/package queries; launcher/ASSIST `MainActivity`, microphone+media `WakeWordForegroundService`, exported AccessibilityService declaration। Permission/API-level behavior বদলালে manifest, `SettingsPermissions`, runtime caller, service declaration ও tests সব দেখো।
- Resources: `res/values/{strings.xml,colors.xml,themes.xml}`, `values-night/themes.xml`, `xml/{backup_rules.xml,data_extraction_rules.xml,accessibility_service_config.xml}`, launcher/stat drawable ও mipmap density variants, Google sign-in icon, login/app artwork, Inter variable font/raw OFL license, `keepRules/rules.keep`; user-facing string/resource/theme, backup/privacy, accessibility config ও release shrinking নিজ নিজ ফাইলে।
- `google-services.json` app module-এ আছে—Supabase configuration secret/identifier log বা প্রকাশ কোরো না।
- Unit tests `app/src/test/java`: AI/agent (`AssistantApiServiceTest`, `AgentOrchestratorTest`, `AgentContinuationPolicyTest`, `AssistantSamplingTest`, `ConversationHistoryTest`, `IntentResolverTest`, `SkillToolsTest`); tool schema/dispatch/search (`ToolRegistrySchemaTest`, `ToolExecutorTest`, `ToolSearchEngineTest`, `DeviceManagementToolSchemaTest`, `ToolArgumentParsingTest`); executor tests currently cover app, calendar, communication, media, notification, random, reminder, todo, Wikipedia and cricket; alarm/screen/device executor end-to-end tests নেই। Domain/settings (`ApiKeyStorageTest`, `AssistantVoiceTest`, `LanguageManagerTest`, `EmailContactTest`, `LegacySettingsCleanupTest`, `PermissionRequestOutcomeTest`); sound/live (`VoiceSessionFactoryTest`, `SpokenSpeechTrackerTest`, `SpeechRecognizerErrorTest`, `WakeWordKeywordsTest`, `AsrProviderSettingsTest`, `GeminiLiveProtocolTest`, `GeminiLiveServerMessageTest`, `GeminiSchemaSanitizerTest`, `AppMediaPlayerStateTest`); persistence/sync (`SupabaseRecordMappingTest`, `SupabaseChatHistoryStoreTest`, `ChatLabelTest`); service (`WikipediaApiServiceTest`, `ScreenAccessEnablementTest`); `SkillCatalogTest`, `SkillStoreRulesTest`, `InstructionsTest`, `YouTubeLinkFormatTest`, `AssistantTurnDecodingTest`, `AssistantToolMappingTest`, `AssistantMoodTest`, `AssistantModelSelectionTest`, `AssistantErrorMappingTest`, `ExampleUnitTest`-ও আছে। Behavior বদলালে closest test বেছে নাও এবং এই coverage boundary মনে রাখো।
- `core/service/AuthErrorMessagesTest.kt`: auth validation/error mapping, including missing Supabase configuration, email confirmation, and expired callback links.
- `app/src/androidTest/.../ExampleInstrumentedTest.kt` instrumentation scaffold। `app/.gitignore` build output ignore করে; generated `app/build` edit কোরো না।

## ৯. App feature-এ পরিবর্তনের ধাপ

1. Request-কে feature অনুযায়ী classify করো: UI, prompt/model, tool, storage/sync, voice/media, Android system integration। Routing table থেকে entry class নাও; সব 211 file পুনরায় পড়ার দরকার নেই।
2. Tool capability হলে exact tool name → `ToolSpec` factory/schema → `ToolRegistry` registration → `ToolCallDispatcher` policy → `*ToolExecutor` → repository/service chain যাচাই করো। New tool-এর names, schema, execution, permissions/plugin gate এবং tests একই contract-এ রাখো।
3. User setting হলে domain enum/model/storage → settings UI → `CloudSettingsPatch`/sync (শুধু cloud-synced field হলে) → assistant/prompt/runtime consumer অনুসরণ করো। Local secret key কখনো cloud non-secret patch বা prompt/log-এ ঢোকাবে না।
4. Persistence change-এ repository interface, SQLite/Supabase implementation, DTO mapping, user-ID listener scoping, migrations/legacy cleanup ও backup rules পরীক্ষা করো। Callerকে implementation details থেকে আলাদা রাখো।
5. Voice/audio-তে `SpeechToText`/`:speech` ASR, Gemini Live protocol/session, `VoiceConversation` state flow, TTS engine, player/foreground service এবং runtime permission/lifecycle আলাদা স্তর। Audio focus, interruption, cancellation, app background এবং resource release-ও ধরো।
6. Android capability (screen, calendar, alarm, media, Bluetooth/Wi-Fi, installed apps, notifications) বদলালে schema argument validation, runtime permission/API-level limitation, manifest declaration, actual result verification ও user-facing success wording মিলাও। Tool invocation intent-কে OS action succeeded বলে ধরে নিও না।
7. Existing error contracts structured JSON/result-এ বজায় রাখো; `CancellationException` rethrow, IO dispatch, timeout ও partial batch failure handling না বুঝে catch/wrap কোরো না। Secrets/private screen/photo/calendar/message data-এর log ও backup exposure এড়াও।
8. সংশ্লিষ্ট tests/build verify করো; asset, manifest, Gradle বা native dependency বদলালে তার build path-ও যাচাই করো।
