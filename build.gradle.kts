// Top-level build file. Kotlin 2.4.10 matches the stdlib the Compose
// 2025.12 line is built against; AGP 8.11.1 mirrors the floor the Flutter
// app was bumped to (Gradle 8.14.3 wrapper).
plugins {
    id("com.android.application") version "8.11.1" apply false
    id("org.jetbrains.kotlin.android") version "2.4.10" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.10" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.4.10" apply false
}
