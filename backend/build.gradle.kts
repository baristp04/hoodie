// Hoodie backend — derleme betiği.
// Sürümler gradle/libs.versions.toml dosyasından gelir.

plugins {
    // Kotlin/JVM derleyicisi
    alias(libs.plugins.kotlin.jvm)
    // @Serializable sınıfları için kotlinx.serialization derleyici eklentisi
    alias(libs.plugins.kotlin.serialization)
    // `./gradlew run` görevini sağlar
    application
}

group = "com.hoodie"
version = "0.1.0"

application {
    // main() fonksiyonu Application.kt içinde; Kotlin onu ApplicationKt sınıfına derler.
    mainClass.set("com.hoodie.ApplicationKt")
}

kotlin {
    // devenv JDK 17 sağlar; derleme de JDK 17 hedefler.
    jvmToolchain(17)
}

dependencies {
    // Ktor sunucu
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.netty)
    implementation(libs.ktor.server.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.ktor.server.auth)
    implementation(libs.ktor.server.auth.jwt)
    implementation(libs.ktor.server.status.pages)

    // Veritabanı
    implementation(libs.exposed.core)
    implementation(libs.exposed.jdbc)
    implementation(libs.exposed.java.time)
    implementation(libs.postgresql)
    implementation(libs.hikari)

    // Güvenlik
    implementation(libs.jbcrypt)

    // Loglama
    implementation(libs.logback.classic)
}

tasks.named<JavaExec>("run") {
    // `./gradlew run` sunucuyu backend/ klasöründe başlatır; böylece
    // uploads/ göreli yolu backend/uploads klasörünü gösterir.
    workingDir = projectDir
}
