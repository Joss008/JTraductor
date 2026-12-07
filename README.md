# 🎙️ JTraductor

**Speak naturally. Understand instantly.**  
A real-time AI voice interpreter and live subtitle translator built with **Kotlin Multiplatform** and **Compose Multiplatform**.

🌐 [Repository](https://github.com/Joss008/JTraductor)

---

## 🚀 Overview

**JTraductor** is a real-time bilingual voice interpreter and live meeting subtitler designed for Android and Windows Desktop, with an optional Ktor backend relay.

Most application behavior lives in the shared `:shared` module: Compose UI, adaptive light dashboard theme, `InterpreterViewModel` state machine, parallel audio-fragmentation/translation/TTS pipeline, adaptive noise-floor voice segmentation, Gemini multimodal integration, and local settings persistence. Platform-specific `expect/actual` code is intentionally kept minimal and focused on native microphone/system-audio capture and text-to-speech synthesis.

---

## ✨ Key Features

- ⚡ **Single Fluid Conversation Mode:** Tap once to start; after the first translation, both languages stay open so either speaker can talk freely without switching buttons.
- 🧠 **Adaptive Noise-Floor Segmentation:** Continuously calibrates ambient background noise (`AdaptiveSpeechSegmenter`) to detect natural speech pauses even in noisy environments.
- 🔀 **Parallel Polymorphic Pipeline:** Captures audio, translates speech fragments (`thinkingBudget = 0` for low latency), and speaks translated output concurrently in strict FIFO order.
- 🔄 **Face-to-Face Mirror Mode (180°):** Splits the screen with the partner card rotated 180° for across-the-table conversations.
- 💻 **Live Meeting / Call Subtitles (`Modo Reunión`):**
  - Captures **Windows PC internal audio (WASAPI Loopback)** directly from Zoom, Google Meet, Teams, or YouTube even when wearing headphones, or switches to the physical microphone on the fly.
  - Smart clause/word-gap slicing with overlap tail so words are never cut in half.
  - Compact **Always-on-Top Floating Window** mode on Desktop.
- 🗣️ **Low-Latency Native Voice Output:** Android `TextToSpeech` (with `<queries>` support for Android 11+) and a pre-warmed persistent Windows `System.Speech` daemon.
- 🔁 **Resilient Model Failover:** Prioritizes fast Gemini Flash-Lite / Flash models with automatic rotation on `404`/`429`/`503` and dynamic `/v1beta/models` discovery.
- 🛡️ **Optional Ktor Backend Relay (`:server`):** Supports `Bearer` token authentication, `localFallbackApiKey` in local dev, and Docker deployment.
- ⚙️ **In-App Connection Settings:** Switch seamlessly between direct `GEMINI_API_KEY` and a custom `:server` Endpoint + Token.

---

## 📱 Platforms and Project Modules

| Platform | Gradle module | Implementation | Build environment |
| :--- | :--- | :--- | :--- |
| 🤖 **Android** | `:androidApp` + `:shared` | Android application with shared Compose UI, `AudioRecord`, and `TextToSpeech` | Windows, macOS, or Linux with Android SDK |
| 🖥️ **Desktop (Windows / JVM)** | `:desktopApp` + `:shared` | JVM Compose Desktop app with floating overlay, `TargetDataLine`, WASAPI Loopback, and `System.Speech` | Windows, macOS, or Linux; native installers built on target OS |
| 🌐 **Backend Server** | `:server` | Ktor Netty relay (`GET /health`, `POST /api/interpret`) + Dockerfile | JVM 21 or Docker |
| 🍎 **iOS (Targets Configured)** | `:shared` | `iosArm64` and `iosSimulatorArm64` targets configured in Gradle | macOS with Xcode |

> **iOS status:** The iOS framework targets (`iosArm64` and `iosSimulatorArm64`) are configured in `shared/build.gradle.kts` (`AudioRecorder.ios.kt` and `SpeechSynthesizer.ios.kt` stubs are present). A full iOS audio implementation and release build still need to be completed and verified on macOS with Xcode.

---

## 🧰 Technology Stack

Versions are centrally declared in [`gradle/libs.versions.toml`](gradle/libs.versions.toml) and [`gradle/wrapper/gradle-wrapper.properties`](gradle/wrapper/gradle-wrapper.properties).

| Area | Technology | Version in this repository |
| :--- | :--- | :--- |
| **Language** | Kotlin | `2.4.21` |
| **Multiplatform plugin** | Kotlin Multiplatform | `2.4.21` |
| **UI** | Compose Multiplatform | `1.12.2` |
| **UI components** | Material 3 | `1.12.0-alpha03` |
| **Android build** | Android Gradle Plugin | `9.1.1` |
| **Build system** | Gradle Wrapper | `9.5.1` |
| **HTTP Client & Server** | Ktor (`OkHttp` client + `Netty` server) | `3.6.2` |
| **Asynchronous work** | Kotlin Coroutines, `StateFlow`, `Channel` | `1.11.0` |
| **JSON** | `kotlinx.serialization` | `1.13.0` |
| **Dependency Injection** | Koin (`koin-core`, `koin-compose`, `koin-compose-viewmodel`) | `4.2.2` |
| **Local Preferences** | `multiplatform-settings` | `1.3.0` |
| **Android Audio & TTS** | `AudioRecord` + `android.speech.tts.TextToSpeech` | Android SDK (`minSdk 24`, `targetSdk 37`) |
| **Desktop Audio & TTS** | Java Sound (`TargetDataLine`), WASAPI Loopback helper, `System.Speech` daemon | JDK / Windows Core Audio |

---

## 🏗️ Architecture

The project follows Clean Architecture inside `:shared`, keeping UI, state management, domain contracts, networking, and audio segmentation in `commonMain`, with Koin handling dependency injection across platforms.

### 🗂️ Shared Source Layout

```text
JTraductor/
├── androidApp/                                  # Android entry point, Manifest, network security & ProGuard rules
├── desktopApp/                                  # Compose Desktop JVM entry point & MSI/DMG/DEB packaging
├── server/                                      # Ktor Netty backend relay & Dockerfile
├── shared/
│   └── src/
│       ├── commonMain/kotlin/org/example/project/
│       │   ├── App.kt                           # Shared Compose composition root
│       │   ├── Platform.kt                      # expect/actual platform & emulator detection
│       │   ├── di/                              # Koin module & initialization
│       │   ├── domain/
│       │   │   ├── audio/                       # WavEncoder, AdaptiveSpeechSegmenter & expect AudioRecorder/SpeechSynthesizer
│       │   │   ├── model/                       # ConversationTurn, LanguageOption, InterpretationResult, SpeakerSide
│       │   │   └── repository/                  # InterpreterRepository & ApiKeyRepository contracts
│       │   ├── data/
│       │   │   ├── remote/                      # GeminiApiService, BackendEndpointService, HybridInterpretationDataSource, DTOs
│       │   │   └── repository/                  # GeminiInterpreterRepository & SettingsApiKeyRepository
│       │   └── presentation/
│       │       ├── InterpreterViewModel.kt      # Unified parallel pipeline & polymorphic RealtimePipelineStrategy
│       │       ├── InterpreterUiState.kt        # Idle, Recording, Processing, Speaking, Error
│       │       ├── InterpreterControlsState.kt  # Languages, meeting source, floating mode & settings state
│       │       ├── theme/                       # Cobalt-blue light dashboard Material 3 theme
│       │       └── ui/                          # InterpreterScreen, Dashboard, FaceToFace, MeetingLive, History & components
│       ├── androidMain/                         # AudioRecord, TextToSpeech, AndroidPlatformBridge
│       ├── jvmMain/                             # TargetDataLine, WasapiLoopbackHelper, persistent System.Speech TTS
│       ├── iosMain/                             # iOS platform stubs
│       └── commonTest/                          # Unit & integration tests (MockEngine, MapSettings, VAD)
├── gradle/                                      # Gradle wrapper & version catalog
├── local.properties.example                     # Safe template for local SDK / API configuration
└── README.md
```

### 🧩 Layer Responsibilities

- **Presentation (`presentation/`):** Compose screens (`InterpreterDashboardScreen`, `FaceToFaceScreen`, `MeetingLiveScreen`, `HistoryScreen`) render `InterpreterUiState` and `InterpreterControlsState` with zero platform-specific UI duplication.
- **ViewModel & Pipeline (`InterpreterViewModel.kt`):** Uses `RealtimePipelineStrategy` (`FaceToFacePipelineStrategy` and `MeetingPipelineStrategy`) to orchestrate concurrent audio segmentation, ordered FIFO Gemini translation, and parallel TTS playback with echo suppression.
- **Domain (`domain/`):** Holds `AdaptiveSpeechSegmenter`, `WavEncoder`, domain models, and repository interfaces independent of Ktor or Android APIs.
- **Data (`data/`):** `HybridInterpretationDataSource` routes between `BackendEndpointService` and `GeminiApiService` (with automatic direct fallback if a local server is offline and a valid `AIza...` key is present). `SettingsApiKeyRepository` manages runtime overrides via `multiplatform-settings`.
- **DI (`di/AppModule.kt`):** Provides `Json`, `HttpClient`, `Settings`, repositories, audio drivers, and `InterpreterViewModel`.

---

## 🌐 Backend Relay (`:server`)

### 🔌 Endpoints

| Method & Path | Purpose | Auth |
| :--- | :--- | :--- |
| `GET /health` | Health check & Gemini configuration status | Public |
| `POST /api/interpret` | Receives Base64 WAV + language metadata + recent turns and relays to Gemini | Optional `Authorization: Bearer <JTRADUCTOR_APP_TOKEN>` |

### ⚙️ Server Environment & `local.properties`

Configuration values can be supplied via environment variables (recommended in production/Docker) or `local.properties` (for local development; excluded from Git via `.gitignore`):

| Key | Description |
| :--- | :--- |
| `GEMINI_API_KEY` | Google AI Studio API key (`AIza...`) |
| `JTRADUCTOR_ENDPOINT_URL` | Optional backend URL (e.g. `http://localhost:8080` or your HTTPS cloud URL) |
| `JTRADUCTOR_APP_TOKEN` | Optional Bearer token required by `:server` |
| `PORT` | Server listening port (defaults to `8080`) |

---

## 🎵 Audio & Speech System

All audio is normalized to **RIFF/WAVE PCM 16 kHz, 16-bit, Mono** in `WavEncoder` before transmission, with live RMS amplitude feeding `AdaptiveSpeechSegmenter`.

| Platform | Capture implementation | Speech synthesis (TTS) |
| :--- | :--- | :--- |
| **Android** | `android.media.AudioRecord` (`RECORD_AUDIO`) | `android.speech.tts.TextToSpeech` |
| **Desktop (Windows)** | `TargetDataLine` (mic) + `WasapiLoopbackHelper` (PC output audio) | Persistent `System.Speech` C# / PowerShell daemon |

---

## 📋 Requirements

- **JDK 21** (required by Gradle toolchain & `:server`).
- **Git**.
- **Android Studio** and **Android SDK Platform 37** for Android builds.
- A **Google AI Studio `GEMINI_API_KEY`** (`AIza...`) or a running `:server` instance.
- **Internet access** for Gradle dependencies and Gemini API calls.

---

## 🚀 Getting Started

Clone the repository:

```bash
git clone https://github.com/Joss008/JTraductor.git
cd JTraductor
```

*(Optional)* Copy `local.properties.example` to `local.properties` if you want to prefill keys locally, or configure your `GEMINI_API_KEY` / Endpoint directly inside the app's **Settings (⚙️)** dialog. **Never commit `local.properties` or API keys to Git.**

### 🤖 Run on Android

Windows (CMD / PowerShell):

```powershell
.\gradlew.bat :androidApp:assembleDebug
.\gradlew.bat :androidApp:installDebug
```

macOS / Linux:

```bash
./gradlew :androidApp:assembleDebug
./gradlew :androidApp:installDebug
```

The debug APK is generated at `androidApp/build/outputs/apk/debug/androidApp-debug.apk`.  
For release builds, use `:androidApp:assembleRelease` or `:androidApp:bundleRelease` with a local signing configuration (do not commit keystores or passwords).

### 🖥️ Run on Desktop

Windows PowerShell / CMD:

```powershell
.\gradlew.bat :desktopApp:run
```

macOS / Linux:

```bash
./gradlew :desktopApp:run
```

### 🌐 Run Backend Server (`:server`)

Locally via Gradle:

```powershell
.\gradlew.bat :server:run
```

Or using Docker (from repository root):

```bash
docker build -f server/Dockerfile -t jtraductor-server .
docker run -p 8080:8080 -e GEMINI_API_KEY=AIza... -e JTRADUCTOR_APP_TOKEN=your-secret-token jtraductor-server
```

### 🧳 Package Desktop Installers

Native installers must be built on their target operating system:

```powershell
# Windows
.\gradlew.bat :desktopApp:packageMsi
```

```bash
# macOS / Linux
./gradlew :desktopApp:packageDmg
./gradlew :desktopApp:packageDeb
```

Outputs are placed under `desktopApp/build/compose/binaries/`.

---

## 🧪 Tests

The repository includes focused unit and integration tests in `shared/src/commonTest/`:

- `AdaptiveSpeechSegmenterTest` — adaptive noise-floor calibration and incremental segmentation overlap.
- `WavEncoderTest` — PCM-to-WAV RIFF header encoding, duration estimation, and RMS amplitude math.
- `GeminiSerializationTest` — request/response schema serialization, `thought` part filtering, and `/models` parsing.
- `GeminiApiServiceTest` — automatic model rotation on `404`/`503`, caching, and fast-fail on invalid keys.
- `GeminiInterpreterRepositoryTest` — short-clip rejection, 6-turn & custom context windowing, and session reset.
- `BackendEndpointServiceTest` — Bearer token headers and bilingual auto-detection routing.
- `SettingsApiKeyRepositoryTest` — API key and custom endpoint override persistence.

Run the full validation suite (tests + Android APK + Desktop JAR + Server distribution):

```powershell
.\gradlew.bat :shared:jvmTest :androidApp:assembleDebug :desktopApp:jar :server:installDist
```

---

## ⚠️ Known Limitations & Operational Notes

- **WASAPI Loopback (`Audio del PC`):** System output audio capture in Meeting Mode is implemented for Windows (`WasapiLoopbackHelper.kt`). On Android, Meeting Mode captures from the device microphone.
- **iOS Target:** Configured in Gradle (`iosArm64`, `iosSimulatorArm64`), but native iOS audio recording/TTS and Xcode verification have not been completed on macOS yet.
- **API Keys & Security:** Never hardcode `GEMINI_API_KEY` or `JTRADUCTOR_APP_TOKEN` into committed source files; `.gitignore` and `.dockerignore` exclude `local.properties` by default.

---

Built with Kotlin Multiplatform 💜
