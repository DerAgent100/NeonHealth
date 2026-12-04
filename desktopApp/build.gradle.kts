import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {

    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
}

compose.desktop {
    application {
        mainClass = "de.neonhealth.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe)
            packageName = "NeonHealth"
            packageVersion = "1.0.0"
            description = "NeonHealth – Gesundheitsdaten, Auswertungen und VRChat OSC"
            modules("java.net.http", "jdk.httpserver")
            windows {
                menu = true
                shortcut = true
                perUserInstall = true
                upgradeUuid = "6f1c2a7e-3b9d-4e55-9a0f-2c8b7d4e1a60"
            }
        }
    }
}

// Entwickler-Werkzeug: Vorschaubilder mit Beispieldaten erzeugen
tasks.register<JavaExec>("screenshots") {
    group = "neonhealth"
    description = "Rendert Bildschirme mit Beispieldaten nach build/screens"
    mainClass.set("de.neonhealth.desktop.DevScreenshotsKt")
    classpath = sourceSets["main"].runtimeClasspath
    workingDir = layout.projectDirectory.asFile
}
