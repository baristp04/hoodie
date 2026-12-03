// Hoodie backend — Gradle ayarları.
// Bu proje android/ projesinden tamamen bağımsızdır (ortak modül yok).
rootProject.name = "hoodie-backend"

dependencyResolutionManagement {
    // Bağımlılıklar yalnızca Maven Central'dan indirilir.
    repositories {
        mavenCentral()
    }
}
