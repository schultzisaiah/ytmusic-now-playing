plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "dev.ytmnp.tv"
    // Compose 1.13 / Material 3 1.5 need the 37.1 platform; targetSdk stays 36.
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        applicationId = "dev.ytmnp.tv"
        minSdk = 31
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }
    buildFeatures { compose = true }
    buildTypes {
        // Debug builds are debuggable, so ART mostly interprets them. Compose is far too
        // slow that way on a TV CPU (the Streamer spent 87% of its time in the interpreter).
        // Always measure and use release builds on real hardware.
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Sideloaded personal builds: sign with the local debug key so they install over each other.
            signingConfig = signingConfigs.getByName("debug")
        }
    }
}

// Google Sans Flex (variable, with ROND), converted locally; the app falls back
// to the system font when it's missing. See README.
androidComponents {
    onVariants { v -> v.sources.assets?.addStaticSourceDirectory(file("fonts").absolutePath) }
}

dependencies {
    val bom = platform("androidx.compose:compose-bom:2026.11.01")
    implementation(bom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.12.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("androidx.graphics:graphics-shapes:1.0.1")
    implementation("com.google.zxing:core:3.5.3") // QR encoding for the share code
}
