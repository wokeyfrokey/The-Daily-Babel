import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.sqldelight)
}

kotlin {
    androidTarget {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    // ---------------------------------------------------------------------
    // FUTURE PORTS (Milestone 6) — intentionally disabled for Milestone 0.
    // Enable together with the matching platform driver + SpeechEngine actual:
    //   iOS:  iosArm64() / iosSimulatorArm64()  + app.cash.sqldelight:native-driver
    //   Web:  js { browser() }                  + app.cash.sqldelight:web-worker-driver
    // ---------------------------------------------------------------------
    // iosArm64()
    // iosSimulatorArm64()
    // js { browser() }

    compilerOptions {
        // expect/actual classes are still Beta in Kotlin 2.1; keep the build
        // clean while DatabaseDriverFactory/SpeechEngineFactory use that bridge.
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.datetime)
            implementation(libs.sqldelight.runtime)
            implementation(libs.sqldelight.coroutines)
            implementation(libs.koin.core)
            implementation(libs.multiplatform.settings)
        }

        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }

        androidMain.dependencies {
            implementation(libs.sqldelight.android.driver)
        }
    }
}

android {
    namespace = "com.dailybabel.shared"
    compileSdk = 35

    defaultConfig {
        minSdk = 26
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

sqldelight {
    databases {
        create("BabelDatabase") {
            packageName.set("com.dailybabel.db")
        }
    }
}
