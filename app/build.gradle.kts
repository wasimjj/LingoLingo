import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Play Store signing: keystore.properties (never committed) names the upload key. See docs/RELEASE.md.
val signing = rootProject.file("keystore.properties").takeIf { it.exists() }
    ?.let { f -> Properties().apply { f.inputStream().use { load(it) } } }

// The store id is permanent once published. -PqaApp: a separate app with its own data, for tools/qa/stability.py.
val appId = if (project.hasProperty("qaApp")) "com.multilingo.app.qa" else "com.dgs.learn.languages"
// Usage statistics need the Firebase project's file, and only for the app ids it lists. Without it the app builds and never asks.
val firebase = file("google-services.json").takeIf { it.exists() }?.readText()?.contains("\"$appId\"") == true
if (firebase) { apply(plugin = "com.google.gms.google-services"); apply(plugin = "com.google.firebase.crashlytics") }

android {
    namespace = "com.multilingo.app"
    compileSdk = 36

    signingConfigs {
        if (signing != null) create("upload") {
            storeFile = rootProject.file(signing.getProperty("storeFile"))
            storePassword = signing.getProperty("storePassword")
            keyAlias = signing.getProperty("keyAlias")
            keyPassword = signing.getProperty("keyPassword")
        }
    }

    defaultConfig {
        applicationId = appId
        buildConfigField("boolean", "ANALYTICS", firebase.toString())
        minSdk = 26
        targetSdk = 36
        versionCode = 4
        versionName = "1.1.3"
        // Release builds ship with online features switched off until a production URL exists.
        buildConfigField("String", "API_BASE_URL", "\"\"")
        // Google sign-in: the OAuth "web client" ID, the same value as GOOGLE_CLIENT_ID on the server. Empty hides the button.
        buildConfigField("String", "GOOGLE_CLIENT_ID", "\"${project.findProperty("googleClientId") ?: ""}\"")
        // The QA menu (Me → QA menu): only in the separate QA app, debug or release.
        buildConfigField("boolean", "QA", project.hasProperty("qaApp").toString())
    }

    buildTypes {
        debug {
            // en-XA / ar-XB pseudo-locales: prove no interface text is hardcoded (see AppLocale).
            isPseudoLocalesEnabled = true
            // The emulator reaches the PC's localhost at 10.0.2.2. For a USB device run
            // `adb reverse tcp:8000 tcp:8000` and build with -PapiBaseUrl=http://127.0.0.1:8000; -PapiBaseUrl=firebase uses the accounts on Firebase
            val url = (project.findProperty("apiBaseUrl") as String?) ?: "http://10.0.2.2:8000"
            buildConfigField("String", "API_BASE_URL", "\"$url\"")
        }
        release {
            // Accounts are on Firebase (net/CloudTransport.kt); -PapiBaseUrl=https://<ip-with-dashes>.sslip.io uses our own server (deploy/deploy.sh prints it).
            val url = (project.findProperty("apiBaseUrl") as String?) ?: if (firebase) "firebase" else ""
            buildConfigField("String", "API_BASE_URL", "\"$url\"")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // The upload key when keystore.properties exists; otherwise the debug key, so `assembleRelease` still
            // produces an installable APK locally.
            signingConfig = signingConfigs.findByName("upload") ?: signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
    // The recordings of later levels: a separate download. Only in bundles; an APK never contains it (so only the QA app has all in one file).
    if (!project.hasProperty("qaApp")) assetPacks += ":voices"
    testOptions { unitTests { isReturnDefaultValues = true; all { it.maxParallelForks = 4 } } }
}

// Bundles compiled content packs (tools/content/compile.py) so every lesson works offline.
val packsDir = layout.buildDirectory.dir("generated/packs")
val bundleContentPacks by tasks.registering(Copy::class) {
    val src = rootProject.file("content-packs/build")
    doFirst {
        check(src.resolve("index.json").exists()) {
            "Content packs missing. Run: server/.venv/Scripts/python tools/content/compile.py"
        }
    }
    from(src) { include("*.json") }
    from(rootProject.file("content")) { include("*/v1-map.json"); eachFile { path = "v1-map-" + file.parentFile.name + ".json" } }
    into(packsDir.map { it.dir("packs") })
    includeEmptyDirs = false
}
// Debug builds bundle the development packs, which include draft learning outcomes (labelled as drafts in the app).
android.sourceSets["debug"].assets.srcDir(packsDir)

// Release builds never reuse those: they compile their own packs with --release, and the build fails if the exact folder
// being bundled contains a pack not built in release mode, or any outcome that is not Reviewed or Published.
val python: String = listOf("server/.venv/Scripts/python.exe", "server/.venv/bin/python")
    .map { rootProject.file(it) }.firstOrNull { it.exists() }?.path ?: "python"
val compiler: String = rootProject.file("tools/content/compile.py").path
val releaseSrc = rootProject.file("content-packs/release")
val releasePacksDir = layout.buildDirectory.dir("generated/packs-release")
val compileReleasePacks by tasks.registering(Exec::class) {
    workingDir = rootProject.projectDir
    // The QA app keeps every level for testing; the real release stops at the course's release_levels.
    commandLine(listOf(python, compiler, "--release", "--quiet", "--out", releaseSrc.path) + if (project.hasProperty("qaApp")) listOf("--all-levels") else emptyList())
}
val bundleReleasePacks by tasks.registering(Sync::class) {
    dependsOn(compileReleasePacks)
    from(releaseSrc) { include("*.json") }
    from(rootProject.file("content")) { include("*/v1-map.json"); eachFile { path = "packs/v1-map-" + file.parentFile.name + ".json" } }
    eachFile { if (!path.startsWith("packs/")) path = "packs/$path" }
    into(releasePacksDir)
    includeEmptyDirs = false
}
val verifyReleasePacks by tasks.registering(Exec::class) {
    dependsOn(bundleReleasePacks)
    workingDir = rootProject.projectDir
    commandLine(python, compiler, "--verify-release", releasePacksDir.get().dir("packs").asFile.path)
}
android.sourceSets["release"].assets.srcDir(releasePacksDir)

// The store app holds only the first level's recordings; Google Play brings the rest right after the install (tools/voice/split.py).
val storeAssetsDir = layout.buildDirectory.dir("generated/store-assets")
val splitVoices by tasks.registering(Exec::class) {
    dependsOn(verifyReleasePacks)
    workingDir = rootProject.projectDir
    commandLine(python, rootProject.file("tools/voice/split.py").path, releasePacksDir.get().dir("packs").asFile.path,
        storeAssetsDir.get().asFile.path, rootProject.file("voices/src/main/assets").path)
}
if (!project.hasProperty("qaApp")) {
    android.sourceSets["main"].assets.setSrcDirs(emptyList<File>())
    android.sourceSets["debug"].assets.srcDir("src/main/assets")
    android.sourceSets["release"].assets.srcDir(storeAssetsDir)
}

tasks.configureEach {
    when (name) {
        "preDebugBuild" -> dependsOn(bundleContentPacks)
        "preReleaseBuild" -> dependsOn(if (project.hasProperty("qaApp")) verifyReleasePacks else splitVoices)
    }
    if (name.startsWith("assetPack")) dependsOn(splitVoices)
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.03")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.navigation:navigation-compose:2.8.4")
    // Reward offers: schedules the phone's own checks, also after a restart. Free, local; no push service.
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    // Usage statistics and crash reports, off until the learner says yes. Free plan.
    implementation(platform("com.google.firebase:firebase-bom:34.13.0"))
    implementation("com.google.firebase:firebase-analytics")
    implementation("com.google.firebase:firebase-crashlytics")
    // Forced updates: asks Google Play for a newer version. Free, no server.
    implementation("com.google.android.play:app-update:2.1.0")
    // The recordings of later levels, downloaded by Google Play after the install. Free, no server.
    implementation("com.google.android.play:asset-delivery:2.3.0")
    // "Continue with Google": the phone's own account chooser. Free.
    implementation("androidx.credentials:credentials:1.6.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.6.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303") // real org.json on the JVM for parser tests
}
