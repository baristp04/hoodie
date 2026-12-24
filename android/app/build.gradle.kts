// The Hoodie Android app module.
// Versions come from gradle/libs.versions.toml.

plugins {
    alias(libs.plugins.android.application)
    // kotlinx.serialization compiler plugin, needed for the @Serializable DTOs
    alias(libs.plugins.kotlin.serialization)
    // Room's code generator (annotation processor) runs with KSP
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.hoodie.app"
    // Same as devenv.nix: platform 36 and build-tools 36.0.0.
    // (Pinned because the Nix store is read-only, so Gradle cannot download another version.)
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.hoodie.app"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"

        // Address of the backend on the computer, as seen from the emulator (10.0.2.2 = host machine).
        // The code reads it as BuildConfig.API_BASE_URL.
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
        // Generates type-safe binding classes (FragmentXxxBinding) for the XML layouts
        viewBinding = true
        // Generates the BuildConfig class (for API_BASE_URL)
        buildConfig = true
    }

    testOptions {
        // Lets the Robolectric tests read the app's own strings, colors and styles
        unitTests.isIncludeAndroidResources = true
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

    // Room (offline favorites)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Map
    implementation(libs.osmdroid.android)

    // Network
    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)

    // Image loading
    implementation(libs.coil)
    implementation(libs.coil.network.okhttp)

    // Tests that run on the computer: ./gradlew testDebugUnitTest
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
}
