package de.neonhealth.desktop

import de.neonhealth.AppContainer
import de.neonhealth.sync.ConnectionManager
import de.neonhealth.sync.Route
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*

/** Nur ein bereits für diesen PC freigegebenes USB-Gerät. Keine WLAN-ADB-Verbindungen. */
class UsbBridge(private val app: AppContainer) {
    private val adb = listOfNotNull(System.getenv("ANDROID_HOME"), System.getenv("ANDROID_SDK_ROOT"),
        System.getenv("LOCALAPPDATA")?.let { "$it/Android/Sdk" })
        .map { File(it, "platform-tools/adb.exe") }.firstOrNull { it.isFile }
    private val port = "tcp:${ConnectionManager.USB_PORT}"

    private fun reverse(vararg args: String): String? {
        val p = ProcessBuilder(listOf(adb!!.absolutePath, "-d", "reverse") + args).redirectErrorStream(true).start()
        if (!p.waitFor(4, TimeUnit.SECONDS)) { p.destroyForcibly(); return null }
        return if (p.exitValue() == 0) p.inputStream.bufferedReader().readText() else null
    }

    fun start() = app.scope.launch(Dispatchers.IO) {
        while (isActive) {
            app.connections.usbStatus.value = runCatching {
                when {
                    adb == null -> "Android SDK Platform-Tools fehlen"
                    app.store.settings.value.route !in listOf(Route.AUTO, Route.USB) -> "USB abgewählt"
                    else -> {
                        val current = reverse("--list")
                        when {
                            current == null -> "Handy per USB verbinden und freigeben"
                            current.lineSequence().any { it.trim().endsWith(" $port $port") } -> "USB bereit"
                            reverse("--no-rebind", port, port) != null -> "USB bereit"
                            else -> "USB-Port am Handy belegt"
                        }
                    }
                }
            }.getOrDefault("USB nicht verfügbar")
            delay(10_000)
        }
    }
}
