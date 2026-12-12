# 05 — Dependencies, Version Catalog & Build Specification

> **Instructions for AI Coding Agent (DeepSeek):**
> Use this specification to generate `gradle/libs.versions.toml`, root and module `build.gradle.kts` files, and `laboratory/requirements.txt`.
> **HARD RULE:** Do **not** introduce Android-only libraries into `shared/src/commonMain/`, and do **not** add any library listed in Section 4 (Forbidden Dependencies).

---

## 1. Gradle Version Catalog (`gradle/libs.versions.toml`)

Use a centralized Gradle Version Catalog so Android, `shared/` (KMP), and future iOS/Web targets stay synchronized.

```toml
[versions]
kotlin = "2.1.0"
agp = "8.7.3"
compose-bom = "2024.12.01"
androidx-activity = "1.9.3"
androidx-lifecycle = "2.8.7"
androidx-navigation = "2.8.5"
sqldelight = "2.0.2"
coroutines = "1.9.0"
serialization = "1.7.3"
datetime = "0.6.1"
koin = "4.0.0"
multiplatform-settings = "1.2.0"

[libraries]
# --- Shared KMP (commonMain) ---
kotlinx-coroutines-core = { module = "org.jetbrains.kotlinx:kotlinx-coroutines-core", version.ref = "coroutines" }
kotlinx-serialization-json = { module = "org.jetbrains.kotlinx:kotlinx-serialization-json", version.ref = "serialization" }
kotlinx-datetime = { module = "org.jetbrains.kotlinx:kotlinx-datetime", version.ref = "datetime" }
sqldelight-runtime = { module = "app.cash.sqldelight:runtime", version.ref = "sqldelight" }
sqldelight-coroutines = { module = "app.cash.sqldelight:coroutines-extensions", version.ref = "sqldelight" }
koin-core = { module = "io.insert-koin:koin-core", version.ref = "koin" }
multiplatform-settings = { module = "com.russhwolf:multiplatform-settings-no-arg", version.ref = "multiplatform-settings" }

# --- Android Platform Drivers & DI (androidMain / android-app) ---
sqldelight-android-driver = { module = "app.cash.sqldelight:android-driver", version.ref = "sqldelight" }
koin-android = { module = "io.insert-koin:koin-android", version.ref = "koin" }
koin-androidx-compose = { module = "io.insert-koin:koin-androidx-compose", version.ref = "koin" }

# --- Jetpack Compose UI (clients/android-app) ---
androidx-compose-bom = { module = "androidx.compose:compose-bom", version.ref = "compose-bom" }
androidx-compose-ui = { module = "androidx.compose.ui:ui" }
androidx-compose-ui-graphics = { module = "androidx.compose.ui:ui-graphics" }
androidx-compose-ui-tooling-preview = { module = "androidx.compose.ui:ui-tooling-preview" }
androidx-compose-ui-tooling = { module = "androidx.compose.ui:ui-tooling" }
androidx-compose-material3 = { module = "androidx.compose.material3:material3" }
androidx-activity-compose = { module = "androidx.activity:activity-compose", version.ref = "androidx-activity" }
androidx-lifecycle-viewmodel-compose = { module = "androidx.lifecycle:lifecycle-viewmodel-compose", version.ref = "androidx-lifecycle" }
androidx-navigation-compose = { module = "androidx.navigation:navigation-compose", version.ref = "androidx-navigation" }

# --- Testing ---
kotlin-test = { module = "org.jetbrains.kotlin:kotlin-test", version.ref = "kotlin" }
kotlinx-coroutines-test = { module = "org.jetbrains.kotlinx:kotlinx-coroutines-test", version.ref = "coroutines" }

[plugins]
kotlin-multiplatform = { id = "org.jetbrains.kotlin.multiplatform", version.ref = "kotlin" }
kotlin-android = { id = "org.jetbrains.kotlin.android", version.ref = "kotlin" }
kotlin-serialization = { id = "org.jetbrains.kotlin.plugin.serialization", version.ref = "kotlin" }
kotlin-compose = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }
android-application = { id = "com.android.application", version.ref = "agp" }
android-library = { id = "com.android.library", version.ref = "agp" }
sqldelight = { id = "app.cash.sqldelight", version.ref = "sqldelight" }
```

### Module Build Configuration Notes
* **Android SDK Targets:** `compileSdk = 35`, `minSdk = 26` (Android 8.0+), `targetSdk = 35`.
* **JDK Target:** Java `17` across both `:shared` and `:clients:android-app`.
* **Release Shrinking:** Enable `isMinifyEnabled = true` and `isShrinkResources = true` (R8/ProGuard) in `:clients:android-app` release builds to keep the APK within the **35–55 MB** budget.
* **Future Porting Hooks (Commented in `shared/build.gradle.kts`):**
  * iOS (Swift): `sqldelight-native-driver` + `iosArm64()` / `iosSimulatorArm64()` + **SKIE** plugin (for Swift `async/await` interop).
  * Web: `sqldelight-web-worker-driver` + `js(IR)` / `wasmJs()`.

---

## 2. Python Laboratory & Verifier Dependencies (`laboratory/requirements.txt`)

Used **strictly offline** in Google Colab or local Python environments to parse dictionaries, filter sentences, subset fonts, and compile `japanese_news.db`. Never bundled into Android.

```text
# XML & KanjiVG SVG Parsing
lxml>=5.3.0
svgpathtools>=1.6.1

# Japanese Morphological Analysis & Furigana Alignment
SudachiPy>=0.6.8
SudachiDict-core>=20240716

# Data Wrangling & Native Tutor Audit Sheet Export
pandas>=2.2.0
gspread>=6.1.0

# Polite Offline Batch Scraping (robots.txt + 10-15s delay)
httpx>=0.27.0
beautifulsoup4>=4.12.3

# Japanese Font Subsetting (Noto Sans JP / Noto Serif JP -> ~3-5 MB)
fonttools>=4.54.0
brotli>=1.1.0
```

---

## 3. Open-Source Datasets & Font Assets (Required Attribution)

Every dataset bundled into `japanese_news.db` or `clients/android-app/src/main/assets/` must be credited inside the app's **About / Licenses** screen and `README.md`:

| Asset / Dataset | Maintainer | License | Usage in Project Monolith |
| :--- | :--- | :--- | :--- |
| **JMdict (`JMdict_e.gz`)** | Electronic Dictionary Research and Development Group (EDRDG) | CC BY-SA 4.0 | Headwords, readings, POS tags, English glosses, lexical stratum. |
| **KANJIDIC2 (`kanjidic2.xml.gz`)** | EDRDG | CC BY-SA 4.0 | *Kyōiku*/*jōyō* grades (`G1–G6`, `G8`), first `<stroke_count>`, radicals, SKIP codes (Jack Halpern, CC BY-NC-SA 4.0). |
| **KanjiVG** | Ulrich Apel | CC BY-SA 3.0 | Ordered SVG stroke paths for *hiragana*, *katakana*, and *jōyō* kanji. |
| **Tatoeba** | Tatoeba Project | CC BY 2.0 | Filtered example sentences (only rows passing `verifier/` gates). |
| **Noto Sans JP & Noto Serif JP** | Google Fonts | SIL OFL 1.1 | Subsetted via `pyftsubset` to kana + *jōyō* kanji for crisp newspaper print legibility. |

---

## 4. Forbidden Dependencies (Do Not Add)

To protect KMP portability, offline reliability, and APK size, the agent must **never** add:
* **Dagger / Hilt:** Breaks KMP portability (use **Koin**).
* **Gson / Moshi:** JVM-only reflection (use **`kotlinx.serialization`**).
* **Android Room:** Prefer **SQLDelight** so `japanese_news.db` queries work identically on Android, iOS, and Web.
* **Retrofit / OkHttp (in Android app):** The app is 100% offline-first; no runtime networking layer is needed.
* **ML Kit Digital Ink / TensorFlow Lite:** Unnecessary bloat; **THE RIP** uses pure-Kotlin KanjiVG circle-drag vector math.