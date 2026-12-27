import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
}

kotlin {
    androidTarget {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    jvm("desktop") {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }

    sourceSets {
        val commonMain by getting {
            dependencies {
                api(compose.runtime)
                api(compose.foundation)
                api(compose.material3)
                api(compose.ui)
                api(libs.kotlinx.coroutines.core)
                api(libs.kotlinx.serialization.json)
            }
        }
        // Gemeinsamer Code für Android und Desktop (beide JVM, daher java.* nutzbar)
        val jvmShared by creating {
            dependsOn(commonMain)
        }
        val androidMain by getting {
            kotlin.srcDir("src/bandShared/kotlin")
            dependsOn(jvmShared)
            dependencies {
                api(libs.kotlinx.coroutines.android)
                api(libs.androidx.activity.compose)
                api(libs.androidx.core.ktx)
                api(libs.androidx.health.connect)
                api(libs.androidx.work)
                implementation(project(":huawei"))
            }
        }
        val desktopMain by getting {
            kotlin.srcDir("src/bandShared/kotlin")
            dependsOn(jvmShared)
            dependencies {
                implementation(project(":bandDesktop"))
                api(compose.desktop.currentOs)
                api(libs.kotlinx.coroutines.swing)
            }
        }
        val desktopTest by getting {
            dependencies {
                implementation(kotlin("test"))
            }
        }
    }
}

android {
    namespace = "de.neonhealth.shared"
    compileSdk = 36
    defaultConfig { minSdk = 34 }
    sourceSets.getByName("main").assets.srcDir("src/jvmShared/resources")
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
