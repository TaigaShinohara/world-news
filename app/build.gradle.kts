import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Persistent signing key in the project's .local/ (never the default debug
// keystore, which is regenerated when the build machine is replaced).
val signingPropsFile = rootProject.file(".local/signing.properties")
val signingProps = Properties().apply {
    if (signingPropsFile.exists()) signingPropsFile.inputStream().use { load(it) }
}
val hasPersistentSigning = signingPropsFile.exists() &&
    rootProject.file(".local/worldnews.keystore").exists()

android {
    namespace = "com.taigashinohara.worldnews"
    compileSdk = 35
    buildToolsVersion = "35.0.0"

    defaultConfig {
        applicationId = "com.taigashinohara.worldnews"
        minSdk = 26
        targetSdk = 35
        versionCode = 14
        versionName = "0.14.0"
    }

    signingConfigs {
        if (hasPersistentSigning) {
            create("persistent") {
                storeFile = rootProject.file(".local/worldnews.keystore")
                storePassword = signingProps.getProperty("storePassword")
                keyAlias = signingProps.getProperty("keyAlias")
                keyPassword = signingProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            if (hasPersistentSigning) signingConfig = signingConfigs.getByName("persistent")
        }
        release {
            // ★ On-device AI (端末AI組み込みガイド, from the user's
            // Horihori app): R8 must stay OFF for this app. When R8
            // transforms the ML Kit GenAI classes, AICore generation
            // silently dies on real devices — debug builds never show
            // it. Both flags are spelled out so a future "cleanup"
            // cannot re-enable one of them unnoticed.
            isMinifyEnabled = false
            isShrinkResources = false
            if (hasPersistentSigning) signingConfig = signingConfigs.getByName("persistent")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-ktx:1.9.3")
    // On-device EN->JA translation (v0.6): ML Kit Translation. No API key,
    // no billing; translation runs on-device after a one-time ~30MB model
    // download via Play services.
    implementation("com.google.mlkit:translate:17.0.3")
    // On-device 3-line summaries (v0.11, trial): ML Kit GenAI Prompt API
    // (Gemini Nano via AICore). No API key, no server — generation runs
    // entirely on the device, and only on devices AICore supports.
    // 1.0.0-beta5 is the newest version the local mirror carries.
    implementation("com.google.mlkit:genai-prompt:1.0.0-beta5")
    // The GenAI API surface is coroutine-based (suspend / Flow); the
    // version matches genai-prompt's own POM so resolution stays single.
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")

    testImplementation("junit:junit:4.13.2")
    // Pre-delivery UI verification on the JVM (no emulator in the build VM).
    testImplementation("org.robolectric:robolectric:4.16.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.40.0")
}

tasks.withType<Test>().configureEach {
    jvmArgs("-Djava.net.preferIPv4Stack=true")
    maxHeapSize = "1536m"
    // Robolectric resolves its android-all runtime at test time; the test JVM
    // has no usable network here, so use the pre-downloaded jars (offline).
    // Robolectric extracts a large native runtime into java.io.tmpdir;
    // /tmp is a small shared tmpfs in this VM, so use the disk-backed dir.
    systemProperty("java.io.tmpdir", rootProject.file(".local/tmp").absolutePath)
    systemProperty("robolectric.offline", "true")
    systemProperty(
        "robolectric.dependency.dir",
        rootProject.file(".local/robolectric-deps").absolutePath,
    )
    systemProperty("user.timezone", "Asia/Tokyo")
    val record = System.getenv("ROBORAZZI_RECORD") == "1"
    systemProperty("roborazzi.test.record", record.toString())
    systemProperty("roborazzi.test.verify", (!record).toString())
}
