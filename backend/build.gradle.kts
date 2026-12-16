// Hoodie backend build script.
// All versions come from gradle/libs.versions.toml.

plugins {
    // Kotlin/JVM compiler
    alias(libs.plugins.kotlin.jvm)
    // kotlinx.serialization compiler plugin for @Serializable classes
    alias(libs.plugins.kotlin.serialization)
    // Provides the `./gradlew run` task
    application
}

group = "com.hoodie"
version = "0.1.0"

application {
    // main() lives in Application.kt; Kotlin compiles it into the ApplicationKt class.
    mainClass.set("com.hoodie.ApplicationKt")
}

kotlin {
    // devenv provides JDK 17, and the build targets JDK 17 as well.
    jvmToolchain(17)
}

dependencies {
    // Ktor server
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.netty)
    implementation(libs.ktor.server.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.ktor.server.auth)
    implementation(libs.ktor.server.auth.jwt)
    implementation(libs.ktor.server.status.pages)

    // Database
    implementation(libs.exposed.core)
    implementation(libs.exposed.jdbc)
    implementation(libs.exposed.java.time)
    implementation(libs.postgresql)
    implementation(libs.hikari)

    // Security (password hashing)
    implementation(libs.jbcrypt)

    // Logging
    implementation(libs.logback.classic)
}

tasks.named<JavaExec>("run") {
    // `./gradlew run` starts the server inside backend/, so the relative path
    // uploads/ points to backend/uploads.
    workingDir = projectDir

    // Load backend/.env into the server's environment. This makes `./gradlew run` work the
    // same way on Linux, macOS and Windows without exporting the variables by hand first.
    // Format: one KEY=value per line; blank lines and lines starting with # are skipped,
    // and quotes around the value are removed. A variable that is already set in the shell
    // wins over the file, so a single value can still be overridden for one run.
    // The values are never printed.
    //
    // The file is read in doFirst, i.e. when the task runs, not while Gradle configures the
    // build. Gradle's configuration cache would otherwise keep serving the values from the
    // first run, and edits to .env would be ignored until the cache was cleared.
    val envFile = file(".env")
    doFirst {
        if (!envFile.exists()) return@doFirst
        val task = this as JavaExec
        envFile.readLines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") && "=" in it }
            .forEach { line ->
                val key = line.substringBefore("=").removePrefix("export ").trim()
                val value = line.substringAfter("=").trim()
                    .removeSurrounding("\"")
                    .removeSurrounding("'")
                if (System.getenv(key) == null) task.environment(key, value)
            }
    }
}
