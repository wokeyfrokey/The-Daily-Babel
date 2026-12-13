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

        // JVM unit tests get a real SQLite driver so the *bundled* asset
        // database (audit DEF-16) can be opened and asserted on-device schema.
        getByName("androidUnitTest").dependencies {
            implementation(libs.sqlite.jdbc)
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
    testOptions {
        unitTests.all {
            // Absolute path of the shipped asset DB for the DEF-16 invariant test.
            it.systemProperty(
                "dailybabel.bundledDb",
                rootProject.layout.projectDirectory
                    .file("clients/android-app/src/main/assets/daily_babel.db")
                    .asFile.absolutePath,
            )
        }
    }
}

sqldelight {
    databases {
        create("BabelDatabase") {
            packageName.set("com.dailybabel.db")
        }
    }
}
