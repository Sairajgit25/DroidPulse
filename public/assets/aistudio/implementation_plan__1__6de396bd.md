# DroidPulse AI Health Advisor: Hybrid Gemini Nano 4 & Firebase AI Logic

Integrate **Gemini Nano 4** (on-device via Android AICore) paired with **Gemini 3.8 Flash** cloud fallback through **Firebase AI Logic** and **Firebase App Check**, turning DroidPulse's live hardware telemetry, permission audits, and malware scans into actionable, privacy-sanitized health diagnoses, interactive coaching, and cloud-synced AI history—plus a curated blueprint of MCP servers, skills, and Android engineering tools to keep the app sustainable and bug-free.

---

## User Review & Critical Decisions

> [!IMPORTANT]
> All core product preferences were confirmed during discovery and are locked into this plan. One non-destructive backend provisioning step will run automatically when you approve this plan—no API keys or manual Firebase Console setup are required.

- **Confirmed Decision 1 — Hybrid On-Device First (`PREFER_ON_DEVICE`) with Cloud Fallback**: Prefer on-device **Gemini Nano 4** (`OnDeviceModelOption.PREVIEW` / `STABLE` via Android AICore) for fast, private single-turn insights and risk explanations, seamlessly falling back to **Gemini 3.8 Flash** (`gemini-3.8-flash`) via Firebase AI Logic on devices without AICore support or when multi-turn reasoning / rich structured JSON schemas are needed.
- **Confirmed Decision 2 — Full AI Advisor Suite + Cloud History**: Deliver all four capabilities—(1) Structured Health & Performance Diagnosis cards, (2) Interactive Streaming AI System Coach chat, (3) On-demand AI explanations for Permission Audit and Malware alerts, and (4) Persisted AI diagnosis history in Cloud Firestore under the signed-in user's private workspace.
- **Confirmed Decision 3 — Privacy-First Telemetry Sanitization**: Send only sanitized hardware metrics (CPU, RAM, storage, battery thermal, network link quality) and summarized risk counts/categories—never raw emails, UIDs, Wi-Fi SSIDs, IP addresses, or full unrelated package inventories.
- **Confirmed Decision 4 — Dedicated AI Advisor Hub + Home Insight Card**: Add a dedicated **AI Health Advisor** screen reachable from a prominent Home screen insight card, Settings, and contextual **"Ask AI to Explain"** triggers inside Permission Audit and Security Alerts.

> [!NOTE]
> **Automatic Backend & Security Setup During Execution**:
> 1. **Additive Firebase AI Logic Provisioning**: Runs `ProvisionFirebase` with `["firestore", "ai_logic"]` on your existing project so Firebase AI Logic and App Check debug tokens are registered without affecting your existing Firestore database or rules.
> 2. **Zero API Keys Required**: All Gemini calls authenticate exclusively through **Firebase App Check** (`configureAppCheck(this, intent)` in `MainActivity.onCreate()`), never using `GEMINI_API_KEY` or hardcoded client secrets.
> 3. **Gemini Nano 4 Device Prerequisite**: On physical flagship devices enrolled in the AICore Developer Preview (e.g., Pixel 9/10 series), Firebase AI Logic routes eligible prompts locally to Gemini Nano 4 (`nano-v4-full` / `nano-v4-fast`). On emulators or non-AICore devices, hybrid mode falls back cleanly to `gemini-3.8-flash` and labels each card with its true inference source (**On-Device Nano** vs. **Cloud Gemini**).

---

## 1. Overview & Core Concept

- **What It Does**: Transforms DroidPulse from a passive diagnostic dashboard into an intelligent, safety-guarded Android health advisor. Users can run a one-tap **AI System Health Diagnosis** that inspects live CPU/thermal pressure, RAM saturation, storage headroom, network stability, and security/permission exposure to produce prioritized, step-by-step optimization actions; ask follow-up questions in a streaming **AI Performance Coach** chat grounded in their sanitized live telemetry; tap **"Explain Risk with AI"** on flagged apps or security alerts; and revisit past AI diagnoses synced across devices in Cloud Firestore.
- **Target Audience / Persona**: Android power users, developers, and privacy-conscious multi-device owners who want concrete, plain-English remedies for overheating, battery drain, memory bottlenecks, and dangerous app permissions without leaking personal data.
- **Key Value**:
  - **Private & Resilient Hybrid AI**: Executes locally on Gemini Nano 4 whenever supported by AICore, and never breaks on unsupported hardware thanks to transparent Firebase AI Logic cloud fallback.
  - **Zero-Trust Security & Safety**: Protected by Firebase App Check attestation, strict telemetry sanitization, owner-isolated Firestore Security Rules, and read-only Android guidance (no unsafe system tampering or Play-policy-violating background kills).
  - **Actionable Remedies, Not Vague Advice**: Every AI recommendation pairs a plain-language root cause with an estimated impact rating and direct Android system shortcuts (Battery Optimization, Storage Manager, App Info, or DroidPulse's Smart Cache Sweep).

---

## 2. User Experience & Visual Design

### Key User Flows

1. **Home Screen AI Health Insight Card**:
   - Positioned prominently in the Home feed alongside Security Status and Cloud Sync.
   - Displays the latest AI health verdict summary (or a fresh prompt to run the first diagnosis), an inference mode pill (**Hybrid: Nano 4 Ready** / **Cloud Fallback Active**), and a tactile **"Run AI Diagnosis"** primary button that opens the AI Advisor Hub.
2. **AI Advisor Hub — Tab 1: Health Diagnosis (Structured Cards)**:
   - Displays a **Sanitized Telemetry Context Preview** pill strip (expandable so users can verify the exact anonymized metrics being sent—building complete transparency and trust).
   - Tapping **"Analyze Device Health"** triggers a structured diagnosis returning:
     - **Overall Health Grade & Verdict** (e.g., *Optimal*, *Needs Tuning*, *Thermal/Memory Stress*) + an honest **Inference Source Badge** (*On-Device Gemini Nano* vs. *Cloud Gemini 3.8 Flash*).
     - **Prioritized Bottleneck & Solution Cards** (Severity badge: *High / Medium / Low*, category icon for CPU/Thermal, RAM, Storage, Battery, Network, or Security, concise root cause, numbered fix steps, and one-tap deep-link action such as *Open Battery Settings*, *Open Storage*, *Run Memory Sweep*, or *Open Permission Audit*).
   - Automatically saves each completed diagnosis summary to Cloud Firestore (toggleable via a "Save to Cloud History" switch).
3. **AI Advisor Hub — Tab 2: Performance Coach (Streaming Chat)**:
   - Real-time streaming conversational assistant (`generateContentStream()`) seeded with the device's current sanitized telemetry snapshot.
   - Includes one-tap starter prompt chips (*"Why is my phone warming up?"*, *"How do I free RAM safely?"*, *"Audit my top battery & privacy risks"*, *"Explain my network speed"*).
   - Streams tokens incrementally with a clean typing indicator, copy/clear conversation controls, and honest error/timeout retry cards.
4. **AI Advisor Hub — Tab 3: Saved AI History (Cloud Firestore)**:
   - Displays timestamped, cross-device AI diagnosis reports synced from `/users/{uid}/aiDiagnoses`, showing device model, health verdict, inference source, top recommendations, and swipe/tap delete controls.
5. **Contextual "Explain with AI" in Permission Audit & Security Alerts**:
   - Inside **Permission Audit** (expanded app cards) and **Security Alerts** (flagged packages), a compact **"Explain Risk with AI"** button opens a sleek bottom sheet powered by hybrid `PREFER_ON_DEVICE` inference (preferring Gemini Nano 4 locally) explaining *why* that specific combination of dangerous permissions (e.g., `READ_SMS` + `ACCESS_BACKGROUND_LOCATION` on a sideloaded app) matters and which exact Android permission toggles to review.

### Visual Identity & Theme

- **Aesthetic Direction**: Strictly extends DroidPulse's **Botanical Sage Precision** console design—crisp organic warmth paired with technical telemetry precision, avoiding generic purple AI gradients or flat chat clones.
- **Color Palette & Mood**:
  - *Botanical Sage Light*: Soft sage canvas (`#F5FCEF`), elevated crisp white cards (`#FFFFFF`), tinted sage inner tiles (`#EFF6EA`), deep olive primary (`#3D6700`) with luminous lime highlight (`#B6F56D`) for healthy/on-device Nano pills, cobalt (`#395CA7`) for Cloud Gemini 3.8 Flash & network insights, warm ochre (`#815200`) for medium optimization tips, and crimson (`#BA1A1A`) for urgent thermal/security warnings.
  - *Botanical Forest Dark*: Deep moss canvas (`#0F150E`), layered moss containers (`#161E14` / `#1C261A`), radiant lime (`#9BD854`), sky cobalt (`#B0C6FF`), amber (`#FFB95A`), and coral error (`#FFB4AB`).
- **Typography & Hierarchy**:
  - **Headlines & Verdict Grades**: *Bricolage Grotesque* (Bold/ExtraBold, tight tracking).
  - **Solutions, Coaching & Controls**: *Plus Jakarta Sans* (Regular/SemiBold/Bold).
  - **Telemetry Metrics, Token/Source Badges & Timestamps**: *JetBrains Mono* (tabular numerals).
- **Component Styling & Layout**:
  - 24–26dp `BotanicalCard` containers, 18dp `BotanicalInnerTile` sub-panels, 3D-lip `TactilePillButton` actions, `StatusPillBadge` for On-Device vs. Cloud indicators, `SingleChoiceSegmentedButtonRow` for the 3 Advisor tabs (*Diagnosis*, *Coach*, *History*), and full `enableEdgeToEdge()` + `WindowInsets.safeDrawing` + `imePadding()` for smooth keyboard handling in chat.
  - All interactive controls meet the 48dp touch target minimum with TalkBack content descriptions and Compose `testTag`s.

### Interactive Feedback & Motion

- Animated streaming text reveal for Coach responses and smooth `AnimatedVisibility` expansions for sanitized payload inspection and recommendation steps.
- Realistic 60-second coroutine timeout guard (`withTimeout(60_000L)`), explicit cancellation preservation (`CancellationException`), and transparent `UiState.Error(message)` recovery cards (never fake/mock fallback text).
- Controlled by a new Firebase Remote Config feature flag (`feature_ai_advisor_enabled`, default `true`) and configurable inference preference (`ai_prefer_on_device_enabled`, default `true`) so you can dynamically toggle or tune AI behavior without shipping an APK update.

---

## 3. Key Product Decisions & Trade-Offs

- **Decision 1 — Dual-Pipeline Hybrid Routing (On-Device Nano 4 First + Cloud Gemini 3.8 Flash)**:
  - *Chosen Approach*: Configure **Hybrid On-Device First** (`InferenceMode.PREFER_ON_DEVICE` with `OnDeviceModelOption.PREVIEW` / `STABLE` and cloud fallback `gemini-3.8-flash`) for concise single-turn health summaries and contextual permission/malware risk explanations, while routing multi-turn streaming **Coach Chat** and rich multi-card **Structured JSON Diagnosis (`Schema.obj`)** through `gemini-3.8-flash` via `Firebase.ai`.
  - *Why*: Official Firebase AI Logic hybrid documentation explicitly specifies that on-device Gemini Nano excels at concise single-turn tasks (< 4000 tokens input, ~256 tokens output, foreground only), whereas multi-turn role-aware chat and manual `Schema.obj` structured JSON schemas deliver significantly higher reliability on cloud `gemini-3.8-flash`. This hybrid design gives users real Gemini Nano 4 local speed/privacy where Nano shines, and guaranteed accuracy everywhere else.
  - *Alternatives Considered*: `ONLY_ON_DEVICE` everywhere — rejected because it fails completely on Android emulators, mid-range phones without AICore, and multi-turn chat sessions.
- **Decision 2 — Strict Telemetry Sanitization Gate Before Any Prompt Construction**:
  - *Chosen Approach*: Route all hardware, permission, and security data through a pure-Kotlin sanitizer that removes user identifiers, email addresses, Wi-Fi SSIDs, IP/gateway addresses, and benign installed app lists before assembling prompts—and let the user preview the exact sanitized payload in the UI.
  - *Why*: Ensures privacy-by-design even when requests fall back to cloud inference, prevents prompt injection from untrusted app names (sanitizing & truncating strings), and makes prompt construction 100% unit-testable.
  - *Alternatives Considered*: Serializing raw Android `PackageInfo` and network objects directly into prompts — rejected due to unnecessary PII exposure and token bloat.
- **Decision 3 — Firebase App Check Attestation (No API Keys) + Strict Error Transparency**:
  - *Chosen Approach*: Wire `configureAppCheck(this, intent)` as the very first step in `MainActivity.onCreate()` (synchronous `.commit()` in debug mode, safe `recaptcha_site_key` lookup in release mode) and initialize all `Firebase.ai` models lazily (`by lazy`). Surface real failures in `UiState.Error`.
  - *Why*: Eliminates client-side API key leakage, prevents startup crashes in Robolectric/offline environments, and ensures App Check attestation issues are immediately diagnosable rather than hidden behind fake responses.
  - *Alternatives Considered*: Direct REST calls with `GEMINI_API_KEY` — explicitly inferior for security and unnecessary with Firebase AI Logic.
- **Decision 4 — Firestore Subcollection for Saved AI Diagnoses**:
  - *Chosen Approach*: Persist saved diagnosis summaries to `/users/{userId}/aiDiagnoses/{diagnosisId}` using hardened, emulator-tested Firestore Security Rules with strict `hasOnly()` allowlists, bounded recommendation arrays (`<= 8` items), and owner-only CRUD.
  - *Why*: Delivers seamless multi-device AI history matching the user's confirmed preference while upholding the same zero-trust security posture established in DroidPulse's existing Firestore rules.

---

## 4. Technical Architecture & Data Strategy *(Technical Reference)*

### Architecture & Component Diagram

```text
┌────────────────────────────────────────────────────────────────────────────────┐
│                      DroidPulse Presentation Layer (Compose)                   │
│                                                                                │
│  ┌──────────────────────┐   ┌───────────────────────────────────────────────┐  │
│  │ Home Insight Card &  │──▶│            AI Advisor Hub Screen              │  │
│  │ Audit/Security "Why" │   │  [Diagnosis Cards]  [Coach Chat]  [History]   │  │
│  └──────────────────────┘   │  • Sanitized telemetry preview toggle         │  │
│                             │  • On-Device Nano vs Cloud Gemini badge       │  │
│                             │  • Deep-link Android settings & cache actions │  │
│                             └───────────────────────┬───────────────────────┘  │
└─────────────────────────────────────────────────────┼──────────────────────────┘
                                                      │ UDF / MVI (StateFlow + Effects)
                                                      ▼
┌────────────────────────────────────────────────────────────────────────────────┐
│                      Domain & Privacy Sanitization Layer                       │
│                                                                                │
│  • SanitizeTelemetryForAiUseCase  (strips SSID, IP, UID, email, benign apps)   │
│  • RunAiHealthDiagnosisUseCase    (structured JSON + optional Firestore save)  │
│  • ExplainSecurityRiskUseCase     (hybrid Nano-first single-turn explanation)  │
│  • StreamAiCoachUseCase           (telemetry-grounded streaming multi-turn)    │
└───────────────────┬───────────────────────────────────────┬────────────────────┘
                    │                                       │
                    ▼                                       ▼
┌─────────────────────────────────────────┐   ┌──────────────────────────────────┐
│     Firebase AI Logic Repository        │   │   Cloud Firestore + RemoteCfg    │
│  Protected by Firebase App Check        │   │                                  │
│  ┌───────────────────────────────────┐  │   │  • /users/{uid}/aiDiagnoses/*    │
│  │ Hybrid Model (PREFER_ON_DEVICE)   │  │   │    (hardened rules + emulator    │
│  │ • Gemini Nano 4 Preview/Stable    │  │   │     tests + DeployRules)         │
│  │   via Android AICore (local)      │  │   │  • Remote Config flags:          │
│  │ • Fallback: gemini-3.8-flash      │  │   │    feature_ai_advisor_enabled    │
│  │ • Tracks response.inferenceSource │  │   │    ai_prefer_on_device_enabled   │
│  └───────────────────────────────────┘  │   └──────────────────────────────────┘
│  ┌───────────────────────────────────┐  │
│  │ Cloud Model (gemini-3.8-flash)    │  │
│  │ • Schema.obj structured diagnosis │  │
│  │ • generateContentStream() chat    │  │
│  │ • 60s timeout + lazy init         │  │
│  └───────────────────────────────────┘  │
└─────────────────────────────────────────┘
```

### Data Model & Firestore Extension

- **Sanitized AI Telemetry Input**: `deviceModel`, `androidVersion`, `cpuLoadPercent`, `peakCoreGhz`, `ramUsedPercent`, `storageFreePercent`, `batteryPercent`, `batteryTempCelsius`, `thermalHealthStatus`, `networkTransport`, `signalPercent`, `criticalPermissionAppsCount`, `highPermissionAppsCount`, `topRiskCategories`, and `latestSecurityVerdict`.
- **Structured AI Health Diagnosis**: `overallGrade` (*OPTIMAL / GOOD / ATTENTION / CRITICAL*), `summary`, `inferenceSource` (*ON_DEVICE_NANO / CLOUD_GEMINI*), `recommendations` (list of typed items: `title`, `category`, `priority`, `cause`, `actionSteps`, `quickActionType`), `createdAtMillis`.
- **New Firestore Subcollection**: `/users/{userId}/aiDiagnoses/{diagnosisId}` — strict owner-only read/list/create/delete, append-only (`allow update: if false`), `hasOnly()` allowlist, bounded `topRecommendations` (`size() <= 8`), and `FieldValue.serverTimestamp()`.

### Interactive Component & State Mapping

- **App Check Bootstrap (`MainActivity.onCreate`)**: Calls `configureAppCheck(this, intent)` strictly before `setContent` and ViewModels, persisting `FIREBASE_APPCHECK_DEBUG_TOKEN` synchronously via `.commit()` in debug builds and loading `recaptcha_site_key` safely in release builds.
- **Diagnosis Flow**: Tapping **"Analyze Device Health"** collects fresh telemetry + latest audit/security summaries -> runs `SanitizeTelemetryForAiUseCase` -> calls `Firebase.ai` with `withTimeout(60_000L)` -> parses raw JSON directly into immutable `AiHealthDiagnosis` cards -> displays inference source pill -> optionally saves to Firestore via `Result<Unit>`.
- **Streaming Coach Flow**: Sending a prompt or tapping a starter chip appends the user message to `StateFlow`, streams chunks via `generateContentStream()` into a live `Streaming` bubble, handles cancellation/timeout gracefully, and allows clearing or starting a fresh telemetry-grounded session.
- **Contextual Risk Explanation**: Tapping **"Explain Risk with AI"** on a Permission Audit app or Security Alert launches a bottom sheet calling the hybrid `PREFER_ON_DEVICE` pipeline with only the app's sanitized risk tier, category list, sideload flag, and granted dangerous permission names (no personal user data).

---

## 5. Recommended MCPs, Skills & Engineering Tools for a Sustainable, Bug-Free App

To keep DroidPulse maintainable, secure, and regression-free as it scales across hardware telemetry, Firebase cloud sync, and Hybrid AI:

### A. Recommended MCP Servers (Model Context Protocol)

| MCP Server | How It Keeps DroidPulse Sustainable & Bug-Free |
| :--- | :--- |
| **Firebase MCP Server** (`@firebase/mcp` / `firebase-tools`) | Lets your coding agent inspect live Firestore schemas, validate/deploy `firestore.rules`, manage Remote Config parameter templates, and inspect App Check & Auth configuration directly without manual copy-paste errors. |
| **Android Developer Docs / Android CLI MCP** (`android docs`) | Grounds every Jetpack, AICore, Gemini Nano, Material 3, and Android 16 (API 36) migration decision against official up-to-date Google documentation instead of stale training memory. |
| **GitHub MCP Server** | Automates PR reviews, issue triage, CI build failure inspection, and release changelog generation so architecture regressions are caught before merge. |
| **Playwright / Emulator Automation MCP** | Enables repeatable end-to-end UI smoke testing across compact phones, foldables, and tablets (Light/Dark + large-font accessibility sweeps). |

### B. Recommended Agent Skills (AI Studio / Coding Workflow)

| Skill | Role in Ongoing Development |
| :--- | :--- |
| **`firebase-ai-logic-android` + `firebase-integration-android-rpc`** | Enforces App Check wiring, zero hardcoded API keys, supported Gemini 3.x/4.x models, realistic 60s timeouts, and clean structured JSON schemas. |
| **`firebase-firestore-android`** | Enforces zero-trust Firestore Security Rules, local emulator rule tests (`firestore.test.js`), named database ID binding, and two-tier Flow error handling. |
| **`robolectric-testing`** | Keeps fast JVM Critical User Journey (CUJ) tests running in seconds without needing a physical emulator for every PR. |
| **`play-policy` + `securecoder-persona`** | Guards every new feature against Google Play policy rejections (no abusive background kills, no broad storage permissions, zero-permission SAF/Photo Picker, sanitized intents). |
| **`design-guidelines`** | Maintains Botanical Sage visual cohesion, Material 3 dynamic tokens, 48dp touch targets, and edge-to-edge inset compliance across new screens. |

### C. Recommended Android Sustainability & Bug-Prevention Tooling

1. **Static Analysis & Code Hygiene**:
   - **Detekt + ktlint** (Gradle plugins): Automatically catches coroutine antipatterns (`GlobalScope`, swallowed `CancellationException`), overly complex Composables, and formatting drift in CI.
   - **Compose Compiler Metrics & Stability Reports**: Verifies `@Immutable` / `@Stable` annotations across `UiState` classes to prevent unnecessary recomposition storms during 2-second live telemetry updates.
2. **Automated Testing Pyramid**:
   - **Pure JUnit + `kotlinx-coroutines-test` + Turbine**: Deterministic tests for `SanitizeTelemetryForAiUseCase`, `ClassifyPermissionRiskUseCase`, Remote Config overrides, and ViewModel state transitions.
   - **Robolectric + Compose UI Tests**: Fast JVM verification of Auth gating, navigation flows, AI Advisor error/loading/success rendering, and edge-case `NaN`/empty telemetry charts.
   - **Firebase Local Emulator Suite + Node Rules Tests**: Automated adversarial testing of every Firestore rule change before deployment.
3. **Runtime Observability & Reliability**:
   - **LeakCanary (debugImplementation)**: Catches memory leaks from long-lived telemetry Flows, BroadcastReceivers, or Compose Lifecycle observers during development.
   - **StrictMode (debug builds)**: Flags accidental disk/network I/O on the main thread early (especially important when reading `/proc` files and `PackageManager`).
   - **Firebase Crashlytics & AI Monitoring**: Tracks real-world cloud Gemini latency, App Check attestation health, and non-fatal exceptions across Android OEM devices in production.
   - **Macrobenchmark + Baseline Profiles**: Measures cold startup latency and scrolling frame timing (`LazyColumn` jank) as DroidPulse adds more diagnostic modules.
