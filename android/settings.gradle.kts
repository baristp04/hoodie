// Hoodie Android: Gradle settings.
// This project is completely independent of backend/ (there is no shared module).

pluginManagement {
    // Repositories the Gradle plugins (AGP, Kotlin, KSP) are downloaded from.
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    // Modules cannot declare their own repositories; all of them come from here.
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Hoodie"
include(":app")
