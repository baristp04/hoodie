// Root build script: plugins are only declared here with their versions (apply false);
// app/build.gradle.kts is where they are applied.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
}
