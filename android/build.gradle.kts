// Kök derleme betiği: eklentiler burada yalnızca sürümleriyle tanımlanır
// (apply false), asıl uygulama app/build.gradle.kts içinde yapılır.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
}
