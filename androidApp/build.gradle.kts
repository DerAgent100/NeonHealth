import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.kotlinAndroid)
    alias(libs.plugins.composeCompiler)
}

android {
    namespace = "de.neonhealth.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "de.neonhealth.app"
        minSdk = 34
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Für die private Nutzung mit dem Debug-Schlüssel signieren
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    implementation(project(":shared"))
    // Protokoll-Ausgabe des übernommenen Gadgetbridge-Codes (SLF4J) ins Android-Log
    runtimeOnly("uk.uuid.slf4j:slf4j-android:2.0.17-0")
    // QR-Code-Leser für die Band-Kopplung
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
}
