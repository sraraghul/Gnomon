<div align="center">

# Gnomon
### Privacy First On-Device Personal Agent

![Kotlin Multiplatform](https://img.shields.io/badge/Kotlin_Multiplatform-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)
![100% Shared UI](https://img.shields.io/badge/100%25_Shared_UI-Compose_Multiplatform-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)
![Android](https://img.shields.io/badge/Android-3DDC84?style=for-the-badge&logo=android&logoColor=black)
![iOS](https://img.shields.io/badge/iOS-000000?style=for-the-badge&logo=apple&logoColor=white)
![Desktop JVM](https://img.shields.io/badge/Desktop_JVM-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)

*This project is made for the [Kotlin Multiplatform Contest](https://kotlinconf.com/contest/).*

</div>

---


**Gnomon** is an offline-first personal AI agent built with **Kotlin Multiplatform (KMP)** and **Compose Multiplatform** targeting **macOS/JVM Desktop, Android, and iOS**.

Named after the central pointer of a sundial, Gnomon pairs a custom radial orbital UI with **native on-device quantized LLM inference (`llama.cpp`)**, a persistent **Room 3 KMP SQLite Context Vault**, and a **Human-in-the-Loop approval gate** so sensitive personal data stays strictly on your device.

---

## Core Value Proposition

1. **100% On-Device Inference (`llama.cpp` GGUF):** Downloads and runs quantized 4-bit GGUF models (Llama 3.2 1B) directly in device RAM across Android, iOS, and Desktop without external servers. Also supports an OpenAI-compatible Cloud API fallback.
2. **Local Context Vault (Room 3 KMP SQLite):** Stores trusted contacts and personal project notes locally. Gnomon grounds outgoing email drafts strictly against verified local vault records to prevent hallucinated recipients.
3. **Human-in-the-Loop Execution Gate:** High-stakes OS actions (`mailto:` email handoff and native Calendar or EventKit event creation) always present an editable approval card before invoking platform intents via KMP `expect/actual`.

---

## Architecture

```mermaid
flowchart TB
    subgraph UI["Compose Multiplatform UI (commonMain)"]
        direction TB
        Home["GnomonHome<br/>(Radial Sundial Orbital UI & Mascot)"]
        Workspaces["Action Workspaces<br/>(Smart Mail • Clipboard Brief • Quick Reminder)"]
        Game["Play with Gnomon<br/>(Secret Word Duel + Confetti)"]
        VaultUI["Context Vault & Engine Settings"]
    end

    subgraph Core["Shared Agent & Persistence Layer (commonMain)"]
        Runner["GnomonActionRunner<br/>(Prompt Grounding, JSON Extraction, Game Logic)"]
        Gate["Human-in-the-Loop Gate<br/>(Editable Approval Cards)"]
        Room["Room 3 KMP SQLite<br/>(ContextVaultDao: Contacts & Notes)"]
        GGUF["EmbeddedGgufEngine<br/>(llama.cpp / LlamaBridge • Offline 1B)"]
        Cloud["OpenAiCompatibleEngine<br/>(Ktor Client • Optional Cloud API)"]
    end

    subgraph Platform["Platform Expect / Actual Bridges"]
        Android["androidMain<br/>(Intent.ACTION_SENDTO, CalendarContract, ClipboardManager)"]
        iOS["iosMain<br/>(UIApplication, EventKit EKEventStore, UIPasteboard)"]
        Desktop["jvmMain<br/>(AWT Desktop.mail, .ics Calendar Export, SystemClipboard)"]
    end

    Home --> Workspaces
    Home --> Game
    Workspaces --> Runner
    Game --> Runner
    VaultUI <--> Room
    Runner <--> Room
    Runner --> GGUF
    Runner --> Cloud
    Workspaces --> Gate
    Gate --> Android
    Gate --> iOS
    Gate --> Desktop
```

---

## Features

* **Radial Sundial Orbital UI (`GnomonHome`):** Custom animated Compose stage where orbital capability nodes arrange around the central Gnomon mascot and dock into a top header arc when opened.
* **Smart Mail:** Drafts context-aware emails grounded in your Room SQLite contacts and notes, then hands off to the native OS mail client upon user approval.
* **Clipboard Brief:** Reads the native system clipboard (`ClipboardManager`, `UIPasteboard`, or AWT) and extracts an offline summary and actionable bullet points.
* **Quick Reminder:** Converts natural-language schedule requests into structured timestamps and writes events directly to Android `CalendarContract`, iOS `EventKit`, or Desktop `.ics` files.
* **Play with Gnomon (Offline Secret Word Duel):** An interactive guessing game powered by the on-device 1B model, featuring sequential mascot eye-tracking animations and a particle confetti celebration.

---

## Project Structure

```text
├── composeApp/
│   ├── src/commonMain/kotlin/...
│   │   ├── agent/          # GnomonActionRunner, LlmEngine, EmbeddedGgufEngine, OpenAiCompatibleEngine
│   │   ├── data/local/     # Room 3 KMP GnomonDatabase, ContextVaultDao, Entities
│   │   ├── platform/       # expect PlatformActionBridge (Mail, Clipboard, Calendar, Storage)
│   │   └── ui/             # Compose Multiplatform Sundial UI, Workspaces, Vault & Engine screens
│   ├── src/androidMain/    # Android Context, Intent handoffs, CalendarContract, SQLite builder
│   ├── src/iosMain/        # UIKit UIApplication, UIPasteboard, EventKit (EKEventStore), NSDocumentDirectory
│   └── src/jvmMain/        # Desktop AWT Desktop.mail(), SystemClipboard, .ics generator
└── iosApp/                 # Xcode SwiftUI wrapper entry point
```

---
## Dependencies

| Library / Technology | Purpose in Gnomon |
| :--- | :--- |
| **Compose Multiplatform** | Shared declarative UI across macOS/JVM Desktop, Android, and iOS |
| **Llamatik (`llama.cpp` KMP)** | Native on-device quantized GGUF model inference across mobile and desktop |
| **Room 3 KMP & Bundled SQLite** | Local persistent storage for the Context Vault (contacts and notes) |
| **Ktor Client** | Cross-platform HTTP networking for GGUF model downloads and OpenAI-compatible Cloud API calls |
| **Kotlinx Serialization** | JSON parsing and structured schema extraction for agent tool calls |
| **Kotlinx Coroutines** | Asynchronous inference execution and non-blocking UI state management |
| **Kotlinx DateTime** | Cross-platform timestamp resolution for natural-language reminders |

---

## Building & Running

### Prerequisites
* **JDK 17+** and **Android Studio** (Ladybug or newer) with the Kotlin Multiplatform plugin
* **Xcode 15+** on macOS (required for compiling and running the iOS target)

### 1. macOS / JVM Desktop
```bash
./gradlew :composeApp:run
```
*(If your Desktop module is named `:desktopApp`, run `./gradlew :desktopApp:run` instead.)*

### 2. Android
1. Open the repository in Android Studio.
2. Select the **`composeApp`** (or **`androidApp`**) run configuration.
3. Launch on an Android Emulator or physical device (**API 26+**).

### 3. iOS
1. Ensure Xcode is installed and command-line tools are configured (`xcode-select --install`).
2. Open `iosApp/iosApp.xcodeproj` in Xcode (or select the **`iosApp`** configuration in Android Studio).
3. Choose an iPhone Simulator and click **Run**.

---
### Screenshots
<img width="240" alt="image" src="https://github.com/user-attachments/assets/054076ca-06bd-4040-a18d-b37962c9e48d" />
<img width="240" alt="image" src="https://github.com/user-attachments/assets/ac2f0260-972d-4836-abb4-84c063a22f43" />

<img width="260" alt="Screenshot 2026-12-07 at 3 31 44 PM" src="https://github.com/user-attachments/assets/0d18f187-6798-4832-b653-395e8cf7ed80" />

---

## Quick Demo for Judges

### Two Paths to Test Inference
Before running actions, choose either inference path in the **Engine** tab:

* **Path A: On-Device GGUF (100% Offline)**
  1. In the **Engine** tab (or via the top banner on the home screen), tap **Download & Load Model** to fetch the quantized 1B GGUF weights.
  2. Wait until the status confirms the model weights are loaded into RAM before running prompts.
* **Path B: Cloud API (Fastest Setup, Zero Model Download)**
  1. Generate a free API key from [Groq Console](https://console.groq.com/keys).
  2. In Gnomon, switch to the **Engine** tab and select **Cloud API**.
  3. Keep the default Base URL (`https://api.groq.com/openai/v1`) and Model Name (`openai/gpt-oss-120b`), paste your API key, and return to the **Agent** tab.

### Testing the Capabilities
1. **Populate Context Vault:** Open **Context Vault** and add a local contact (for example, `Prof. Sharma` with `sharma@university.edu`) and a project note.
2. **Run Action Workspaces:** Return to **Agent** and tap **Smart Mail**, **Clipboard Brief**, or **Quick Reminder**.
   > **Note:** The input text fields come prefilled with sample prompts so you can test each capability in one tap, or edit them freely to test custom inputs.
3. **Approve Execution:** Review or edit the generated draft inside the approval card and tap **Approve** to trigger the native OS handoff.
4. **Play with Gnomon:** Tap **✦ Play with Gnomon** below the sundial ring to play a round of Secret Word Duel.

---

## Known Limitations & Troubleshooting

* **iOS Simulator Clipboard Behavior:** Due to iOS Simulator sandboxing and pasteboard sync quirks between macOS and the simulated device, reading clipboard contents on the iOS Simulator may occasionally appear empty unless copied directly inside a Simulator app (such as Safari or Notes) first.
* **Small Model JSON Formatting:** Because the embedded 1B GGUF model runs with a compact context window on-device, it can occasionally produce malformed JSON or minor hallucinations on complex prompts. If a draft falls back to raw output, you can edit the fields directly in the approval card or retry the prompt.
* **Model Weights in RAM:** If an on-device prompt fails immediately after restarting the app, open the **Engine** tab to verify that the GGUF model weights are loaded into RAM (not just downloaded to disk).
