package de.neonhealth.desktop

import androidx.compose.ui.graphics.toComposeImageBitmap

import de.neonhealth.platform.PlatformHooks
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface

/** Windows-spezifische Funktionen. */
class DesktopHooks : PlatformHooks {
    override val isDesktop = true
    private lateinit var band: WindowsBand

    fun startBand(app: de.neonhealth.AppContainer) {
        band = WindowsBand(app)
        band.start()
    }
    override val watchfaceUpload get() = band.transfer
    override val bandInfo get() = band.details
    override fun syncBand() = band.syncData()
    override fun refreshWatchfaces() = band.refreshWatchfaces()
    override fun activateCoreHacker() = band.activateCoreHacker()
    override fun useCoreNeon() = band.useCoreNeon()

    override fun coreNeonPreview() = javaClass.getResourceAsStream("/watchfaces/core-neon.jpg")?.use {
        org.jetbrains.skia.Image.makeFromEncoded(it.readBytes()).toComposeImageBitmap()
    }

    /** Wird vom Fenster gesetzt (Windows-Benachrichtigung über das Infobereich-Symbol). */
    var notifier: ((String, String) -> Unit)? = null

    override fun notify(title: String, text: String) {
        notifier?.invoke(title, text)
    }

    override fun localAddresses(): List<String> = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback && !it.isVirtual }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .map { it.hostAddress }
            .filter { it.startsWith("192.168.") || it.startsWith("10.") || it.startsWith("172.") }
    }.getOrDefault(emptyList())

    /**
     * Autostart über den Registry-Schlüssel HKCU\...\Run.
     * Funktioniert nur in der installierten Version (MSI/EXE), nicht beim Start aus Gradle.
     * Gibt bei Problemen eine Meldung zurück, sonst null.
     */
    override fun setAutostart(enabled: Boolean): String? {
        val key = "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run"
        return runCatching {
            val cmd = if (enabled) {
                val exe = System.getProperty("jpackage.app-path")
                    ?: return "Autostart geht nur mit der installierten App (MSI), nicht im Entwicklungsmodus."
                listOf("reg", "add", key, "/v", "NeonHealth", "/t", "REG_SZ", "/d", "\"$exe\" --minimized", "/f")
            } else listOf("reg", "delete", key, "/v", "NeonHealth", "/f")
            val p = ProcessBuilder(cmd).redirectErrorStream(true).start()
            val out = p.inputStream.bufferedReader().readText()
            if (p.waitFor() != 0 && enabled) "Autostart konnte nicht gesetzt werden: $out" else null
        }.getOrElse { "Autostart fehlgeschlagen: ${it.message}" }
    }

    companion object {
        /** Datenordner: %APPDATA%\NeonHealth */
        fun dataDir(): File {
            val base = System.getenv("APPDATA")?.let { File(it) } ?: File(System.getProperty("user.home"), ".neonhealth")
            return File(base, "NeonHealth")
        }
    }
}
