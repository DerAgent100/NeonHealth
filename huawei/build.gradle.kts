// Huawei-Protokoll-Kern, übernommen aus Gadgetbridge (AGPL-3.0, siehe NOTICE.md)
plugins {
    alias(libs.plugins.androidLibrary)
}

android {
    namespace = "de.neonhealth.huawei"
    compileSdk = 36
    defaultConfig { minSdk = 34 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint { abortOnError = false }
}

dependencies {
    api("org.slf4j:slf4j-api:2.0.17")
    api("com.google.code.gson:gson:2.13.1")
    implementation("androidx.annotation:annotation:1.9.1")
    implementation("org.apache.commons:commons-lang3:3.17.0")
    implementation("androidx.core:core-ktx:1.16.0")
}
