# 08 — Developer Setup, Emulation, Build & Iteration Guide

> **Purpose:** Step-by-step onboarding for a solo developer building **Project Monolith** (`shared/` KMP + `clients/android-app/` Kotlin/Compose + `laboratory/` Python + `verifier/` QA).

---

## 1. Recommended IDEs & Core Tools

Because Project Monolith splits **native Kotlin/Android** from **offline Python data curation**, use the right tool for each job instead of forcing one IDE to do everything:

| Workspace | Recommended Tool | Why Use It |
| :--- | :--- | :--- |
| **Android & KMP (`shared/`, `clients/android-app/`)** | **Android Studio** *(Ladybug or newer)* | Built-in **Jetpack Compose Live Preview**, **Android Virtual Device (AVD) Manager**, **SQLite App Inspection**, **Kotlin Multiplatform** support, and **Layout/Memory Profilers**. |
| **Data Pipeline (`laboratory/`, `verifier/`)** | **Google Colab** *(cloud)* or **VS Code** *(local)* | Google Colab gives you zero-setup Python notebooks for heavy XML/SVG parsing (`JMdict`, `KANJIDIC2`, `KanjiVG`). VS Code (with the Python + SQLite Viewer extensions) is ideal for editing `.py` scripts, `specs/*.md`, and JSON grammar rules locally. |
| **Database Inspection** | **DB Browser for SQLite** *(or Android Studio Database Inspector)* | Visually inspect `verifier/release_db/japanese_news.db` tables, foreign keys, and `player_srs_state` rows without writing CLI queries. |
| **AI Coding Assistant** | **DeepSeek** *(via VS Code extension like Cline/Continue, or web)* | Feed `specs/00` through `specs/07` as context so generated Kotlin and Python code adheres strictly to KMP, SQLDelight, and `MonolithTheme` rules. |

---

## 2. Prerequisites & Environment Setup

Install these once on your development machine (Windows, macOS, or Linux):

1. **JDK 17:** Android Studio bundles a JetBrains Runtime (JBR 17/21), or install **Eclipse Temurin JDK 17** and set `JAVA_HOME`.
2. **Android SDK (via Android Studio SDK Manager):**
   * **SDK Platform:** Android 15 (API 35)
   * **Build Tools:** 35.0.0+
   * **Command-line Tools** & **Android Emulator**
3. **Git:** For version control across the monorepo.
4. **Python 3.10+ (if running `laboratory/` locally):**
   ```bash
   cd laboratory
   python -m venv .venv
   # Windows: .venv\Scripts\activate  |  macOS/Linux: source .venv/bin/activate
   pip install -r requirements.txt
   ```

---

## 3. Emulating & Testing on an Android Phone

Because Project Monolith relies heavily on **finger drag gestures** (*Circle-Drag Stroke Engine* in **THE RIP** and *Word Tile Dragging* in **Headline Press**), you should combine an emulator for fast coding with a real phone for touch feel.

### Option A: Android Studio Built-In Emulator (AVD) — *Best for Daily Coding*
1. Open **Android Studio** $\rightarrow$ **Tools** $\rightarrow$ **Device Manager** $\rightarrow$ **Create Virtual Device**.
2. Choose **Pixel 7** or **Pixel 8** (standard 6-inch screen ratio).
3. Select **API 35 (Android 15)** with **Google Play** system image (required if you want to test downloading the Google Japanese Offline TTS voice pack).
4. **Performance Tip:** Ensure hardware acceleration is enabled (**WHPX / Hyper-V** on Windows, **Apple Silicon Hypervisor** on Mac, **KVM** on Linux).

### Option B: Physical Android Phone + `scrcpy` — *Best for Testing Drag & Stroke Feel*
Testing KanjiVG circle-drag hitboxes with a mouse is misleading; always verify touch tolerances on a real touchscreen:
1. On your Android phone: **Settings** $\rightarrow$ **About Phone** $\rightarrow$ tap **Build Number** 7 times to unlock **Developer Options**.
2. Enable **USB Debugging** (or **Wireless Debugging** on Android 11+).
3. Plug your phone in via USB—it will appear automatically in Android Studio's device dropdown.
4. *(Optional)* Install **[scrcpy](https://github.com/Genymobile/scrcpy)** to mirror and control your physical phone screen directly on your PC monitor with near-zero latency.

### Testing Offline Mode & Japanese TTS
* **True Offline Test:** Toggle **Airplane Mode ON** on the emulator or phone before launching the app to confirm 0 network crashes.
* **TTS Voice Check:** On the emulator/phone, go to **Settings $\rightarrow$ System $\rightarrow$ Languages & input $\rightarrow$ Text-to-speech output $\rightarrow$ Speech Recognition & Synthesis from Google $\rightarrow$ Install voice data $\rightarrow$ Japanese** to test both the "voice installed" and "voice missing / opt-out" flows.

---

## 4. Build & Run Instructions

### Step 1: Build & Verify the Database (`laboratory/` $\rightarrow$ `verifier/`)
```bash
# 1. Run Python parsers & curation gates (or run notebooks 01-03 in Google Colab)
python laboratory/src/build_seed_db.py

# 2. Run Verifier CI gate (blocks unapproved rows & generates licenses.json)
python verifier/scripts/verify_integrity.py

# 3. Copy verified assets into the Android client
cp verifier/release_db/japanese_news.db clients/android-app/src/main/assets/japanese_news.db
cp verifier/release_db/licenses.json clients/android-app/src/main/assets/licenses.json
```

### Step 2: Run Unit Tests on Shared KMP Engine (`shared/`)
Always verify your SM-2 math, morphophonemic validator, and SVG stroke math before launching the UI:
```bash
./gradlew :shared:testDebugUnitTest
```

### Step 3: Build & Install the Android App (`clients/android-app/`)
* **From Android Studio:** Select `:clients:android-app` in the top run bar, pick your AVD or physical phone, and click **Run (`Shift + F10`)**.
* **From Terminal (Debug APK):**
  ```bash
  ./gradlew :clients:android-app:installDebug
  ```
* **From Terminal (Shrunk Release APK — ~35–55 MB target):**
  ```bash
  ./gradlew :clients:android-app:assembleRelease
  ```

---

## 5. Solo-Developer Iteration Model

To avoid burnout and architectural drift, follow a **5-step vertical-slice iteration loop** (adapted from the ADDIE iterative model used in *Kanji Journey*):

```text
  [1. Data & Rules] ──▶ [2. Verify Gate] ──▶ [3. Shared KMP Tests] ──▶ [4. Compose UI] ──▶ [5. Device Playtest]
          ▲                                                                                         │
          └────────────────────── Refine tolerances, hints, or tokens ──────────────────────────────┘
```

1. **Data & Rules (`laboratory/`):** Add or tweak a small batch of kanji, grammar rules, or 1–2 newspaper blocks.
2. **Verify Gate (`verifier/`):** Run `verify_integrity.py` (and native-tutor spreadsheet review for new Japanese text) to compile `japanese_news.db`.
3. **Shared KMP Tests (`shared/`):** Write or update unit tests in `shared/src/commonTest/` for any new SM-2, grammar, or stroke logic.
4. **Compose UI (`clients/android-app/`):** Use Android Studio's `@Preview` annotations to iterate on `MonolithTheme` styles, `MonolithMotion` springs, and layouts in seconds without full emulator rebuilds.
5. **Device Playtest:** Install on a real phone in **Airplane Mode**, play through the loop with your thumb, and inspect `player_mistake_logs` in Android Studio's **App Inspection $\rightarrow$ Database Inspector**.

---

## 6. Quick Onboarding Checklist (First 30 Minutes)

- [ ] Install **Android Studio** (API 35 SDK + Pixel AVD) and **Git**.
- [ ] Clone/initialize the repository and place `ProjectMonolith.md` + `specs/00`–`08` in `specs/`.
- [ ] Prompt DeepSeek with `specs/00_AGENT_INIT.md` and `specs/05_DEPENDENCIES_AND_BUILD_SPEC.md` to scaffold **Milestone 0** (`settings.gradle.kts`, `libs.versions.toml`, `:shared`, `:clients:android-app`).
- [ ] Run `./gradlew :clients:android-app:assembleDebug` to confirm your toolchain builds cleanly.
- [ ] Enable USB Debugging on your Android phone (or boot your Pixel AVD) and launch the blank app.