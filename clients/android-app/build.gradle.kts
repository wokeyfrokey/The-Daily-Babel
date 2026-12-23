plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.dailybabel.android"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.dailybabel"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0-m0"
        buildConfigField("String", "UPDATE_REPO", "\"wokeyfrokey/The-Daily-Babel\"")
        buildConfigField("String", "GIT_COMMIT_SHA", "\"local\"")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Offline-first policy: the STANDARD flavor ships with zero network
    // permission (src/main/AndroidManifest.xml). The DEVTOOLS flavor adds
    // INTERNET + the in-app GitHub updater via its own source set
    // (src/devtools/), same applicationId and signing key so either APK can
    // install over the other in place.
    flavorDimensions += "channel"
    productFlavors {
        create("standard") {
            dimension = "channel"
        }
        create("devtools") {
            dimension = "channel"
            // Rolling dev builds get 1000 + the CI run number as versionCode:
            // always strictly newer than the legacy hand-built APKs (vc <= 6)
            // and increasing on every CI publish, so OTA installs never hit
            // INSTALL_FAILED_VERSION_DOWNGRADE. Local builds land at 1001.
            versionCode = 1_000 + ((System.getenv("GITHUB_RUN_NUMBER") ?: "1").toIntOrNull() ?: 1)
            buildConfigField("String", "GIT_COMMIT_SHA", "\"" + (System.getenv("GITHUB_SHA") ?: "local") + "\"")
        }
    }

    signingConfigs {
        create("release") {
            // CI injects these environment variables; a local unsigned release
            // build keeps working when they are absent.
            val keystorePath = System.getenv("KEYSTORE_PATH")
            if (!keystorePath.isNullOrBlank()) {
                storeFile = file(keystorePath)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // Spec 05 §1: keep the APK inside the 35–55 MB budget.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            val releaseSigning = signingConfigs.getByName("release")
            if (releaseSigning.storeFile != null) {
                signingConfig = releaseSigning
            }
        }
    }

    sourceSets {
        getByName("main") {
            java.srcDirs("src/main/kotlin")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        jniLibs {
            // 16 KB page-size compliance for future Android; harmless today
            // (no native libs in this pure-Kotlin app).
            useLegacyPackaging = false
        }
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":shared"))

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.koin.android)
    implementation(libs.koin.androidx.compose)
    implementation(libs.kotlinx.serialization.json)

    debugImplementation(libs.androidx.compose.ui.tooling)
}
