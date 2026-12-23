// Hoodie backend: Gradle settings.
// This project is completely independent of android/ (there is no shared module).
rootProject.name = "hoodie-backend"

dependencyResolutionManagement {
    // Dependencies are downloaded only from Maven Central.
    repositories {
        mavenCentral()
    }
}
