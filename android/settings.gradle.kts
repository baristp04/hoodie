// Hoodie Android — Gradle ayarları.
// Bu proje backend/ projesinden tamamen bağımsızdır (ortak modül yok).

pluginManagement {
    // Gradle eklentilerinin (AGP, Kotlin, KSP) indirileceği depolar.
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    // Modüller kendi depolarını tanımlayamaz; hepsi buradan gelir.
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Hoodie"
include(":app")
