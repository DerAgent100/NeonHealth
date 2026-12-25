package de.neonhealth.desktop

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import de.neonhealth.App
import de.neonhealth.AppContainer
import de.neonhealth.Screen
import de.neonhealth.data.DemoData
import de.neonhealth.domain.Metric
import de.neonhealth.platform.LiveHr
import de.neonhealth.platform.PlatformHooks
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.nio.file.Files

/**
 * Entwickler-Werkzeug: rendert Bildschirme mit Beispieldaten als PNG.
 * Aufruf: gradlew :desktopApp:screenshots  → Bilder in desktopApp/build/screens
 * Nutzt einen temporären Datenordner, echte Daten bleiben unberührt.
 */
fun main() {
    val out = File("build/screens").apply { mkdirs() }
    listOf(true, false).forEach { desktop ->
        val dir = Files.createTempDirectory("neon-demo").toFile()
        val hooks = object : PlatformHooks { override val isDesktop = desktop }
        val app = AppContainer(dir, hooks)
        app.store.updateData { DemoData.build() }
        app.store.updateSettings { it.copy(vrEnabled = true, bandName = "Band 9", pcHost = "192.168.178.24", syncPassword = "demo-passwort", githubOwner = "demo") }
        val nowT = System.currentTimeMillis()
        if (desktop) {
            ImageComposeScene(392, 748, Density(2f)) {
                de.neonhealth.ui.start.CoreHackerDial(app, nowT, androidx.compose.ui.Modifier, demo = true)
            }.use { scene ->
                val png = scene.render(0).encodeToData(EncodedImageFormat.PNG)!!.bytes
                File(out, "core-hacker.png").writeBytes(png)
            }
        }
        listOf(72, 75, 74, 80, 86, 90, 88, 92, 96).forEachIndexed { i, b -> app.onLiveHr(LiveHr(b, nowT - (9 - i) * 1000L, "Band")) }

        val screens = listOf(
            "start" to Screen.Start,
            "schlaf" to Screen.Detail(Metric.SLEEP),
            "herz" to Screen.Detail(Metric.HEART),
            "zeitstrahl" to Screen.Timeline,
            "tageseintrag" to Screen.DayEntry,
            "vrchat" to Screen.VrChat,
            "einstellungen" to Screen.Settings,
        )
        val (w, h) = if (desktop) 1240 to 820 else 400 to 1500
        screens.forEach { (name, s) ->
            if (desktop) app.nav.root(s) else { app.nav.root(Screen.Start); if (s != Screen.Start) app.nav.go(s) }
            ImageComposeScene(w, h, Density(1f)) { App(app) }.use { scene ->
                scene.render(0)
                scene.render(500_000_000)
                val img = scene.render(1_000_000_000)
                val png = img.encodeToData(EncodedImageFormat.PNG)!!.bytes
                File(out, "${if (desktop) "pc" else "handy"}-$name.png").writeBytes(png)
            }
        }
        dir.deleteRecursively()
    }
    println("Bilder gespeichert in ${out.absolutePath}")
    System.exit(0)
}
