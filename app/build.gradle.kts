import java.io.File

// Intuitive versioning: versionCode is simply the number of commits on the
// current branch (1, 2, 3, …) — small, monotonically increasing, and every
// build of the same source carries the same code. Falls back to 1 when git
// history is unavailable (e.g. building from a source tarball).
val commitCount: Int = try {
    providers.exec {
        commandLine("git", "rev-list", "--count", "HEAD")
    }.standardOutput.asText.get().trim().toIntOrNull() ?: 1
} catch (_: Exception) {
    1
}

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.danimorph.backupsweeper.kotlin"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.nielsync.backupsweeper"
        minSdk = 24
        targetSdk = 36
        // Shown by the system as "1.3.3 (6)", "1.3.3 (7)", … — one step per commit.
        versionCode = commitCount
        versionName = "1.3.3"
    }

    buildTypes {
        release {
            // Smaller release APK: R8 minification strips unused code and
            // shrinks what remains; resource shrinking drops unused
            // resources as well. ProGuard rules keep reflection-based
            // entry points (and kotlinx.serialization generated
            // serializers) intact — versionName/applicationId unchanged.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Sign release with the debug key so updates install over the
            // existing app without losing data (mirrors the Flutter
            // original's signing approach). On CI the keystore file is
            // pinned via DEBUG_KEYSTORE_PATH (restored from a secret) —
            // without the pin, runner-generated keystores make every CI
            // build a different signature.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    signingConfigs {
        getByName("debug") {
            val ciKeystore = System.getenv("DEBUG_KEYSTORE_PATH")
            if (ciKeystore != null && File(ciKeystore).exists()) {
                storeFile = File(ciKeystore)
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

// Release-only builds: the debug variant is disabled entirely so only signed
// release APKs are ever generated.
androidComponents {
    beforeVariants(selector().withBuildType("debug")) { it.enable = false }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.11.0")

    // 2025.12 line: the newest Compose that builds with AGP 8.x / compileSdk 36.
    implementation(platform("androidx.compose:compose-bom:2025.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    // The icons library is frozen at 1.7.x and no longer moves with the BOM.
    implementation("androidx.compose.material:material-icons-extended:1.7.8")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.12.0")

    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
}
