// Hoodie Android uygulama modülü.
// Sürümler gradle/libs.versions.toml dosyasından gelir.

plugins {
    alias(libs.plugins.android.application)
    // @Serializable DTO'lar için kotlinx.serialization derleyici eklentisi
    alias(libs.plugins.kotlin.serialization)
    // Room'un kod üreticisi (annotation processor) KSP ile çalışır
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.hoodie.app"
    // devenv.nix ile aynı: platform 36 ve build-tools 36.0.0
    // (Nix store salt okunur olduğundan Gradle başka sürüm indiremez, bu yüzden sabitlenir.)
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.hoodie.app"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"

        // Emülatörden bilgisayardaki backend'e erişim adresi (10.0.2.2 = host makine).
        // Kodda BuildConfig.API_BASE_URL olarak okunur.
        buildConfigField("String", "API_BASE_URL", "\"http://10.0.2.2:8080/\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        // XML layout'lar için tip güvenli bağlama sınıfları (FragmentXxxBinding) üretir
        viewBinding = true
        // BuildConfig sınıfını (API_BASE_URL için) üretir
        buildConfig = true
    }
}

dependencies {
    // AndroidX + Material 3
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.recyclerview)
    implementation(libs.material)

    // ViewModel / Lifecycle
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)

    // Navigation
    implementation(libs.androidx.navigation.fragment)
    implementation(libs.androidx.navigation.ui)

    // Room (favoriler çevrimdışı)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Harita
    implementation(libs.osmdroid.android)

    // Ağ
    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)

    // Görsel yükleme
    implementation(libs.coil)
    implementation(libs.coil.network.okhttp)
}
