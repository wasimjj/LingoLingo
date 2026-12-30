plugins {
    kotlin("multiplatform") version "2.1.0"
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.0"
    id("org.jetbrains.compose") version "1.7.3"
}

kotlin {
    listOf(iosArm64(), iosSimulatorArm64()).forEach {
        it.binaries.framework { baseName = "Speako"; isStatic = true }
    }
    compilerOptions { freeCompilerArgs.addAll("-Xallow-kotlin-package", "-opt-in=kotlinx.cinterop.ExperimentalForeignApi") }
    sourceSets {
        // The Android app's own sources. Excluded: what talks to Android itself; src/iosMain/kotlin/app has the iOS versions, jvm and android the stand-ins.
        iosMain {
            kotlin.srcDir("../app/src/main/java")
            kotlin.srcDir("build/generated/ios")
            listOf("MainActivity", "AppContainer", "audio/Speaker", "audio/SoundEffects", "audio/ClipPlayer", "audio/SelfRecorder", "audio/SpeechInput", "notify/OfferWorker",
                "data/Analytics", "data/PackFiles", "data/Updates", "data/records/SqliteRecordStore", "net/HttpTransport", "net/GoogleSignIn",
                "ui/components/HapticFeedbackManager", "ui/soft/BlurredRect").forEach { kotlin.exclude("com/multilingo/app/$it.kt") }
        }
        // The Android app's own tests, except those about Android's files, source code and Play Store.
        iosTest {
            kotlin.srcDir("../app/src/test/java")
            listOf("HardcodedStringsTest", "LocalizationTest", "ActivitySourceTest", "CharacterVoicesTest", "PackFilesTest", "UpdatesTest").forEach { kotlin.exclude("com/multilingo/app/$it.kt") }
            dependencies { implementation(kotlin("test")) }
        }
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.materialIconsExtended)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation("org.jetbrains.androidx.navigation:navigation-compose:2.8.0-alpha11")
            implementation("org.jetbrains.androidx.lifecycle:lifecycle-viewmodel-compose:2.8.4")
            implementation("org.jetbrains.kotlinx:kotlinx-datetime:0.6.1")
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
            implementation("androidx.sqlite:sqlite-bundled:2.5.0")
        }
    }
}

// The tests read lessons by paths relative to app/, as on Android.
tasks.withType<org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest>().configureEach {
    testLogging { events("started", "passed", "failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL } // shows which test is slow or stuck
    filter.excludeTestsMatching("*theWebsitesAccountOnTheRealFirebase") // needs the real test account
    environment("SIMCTL_CHILD_SPEAKO_APP", file("../app").absolutePath)
}
