package de.neonhealth.platform

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Aktueller Live-Puls (vom Band per Bluetooth oder vom Handy per WLAN). */
data class LiveHr(val bpm: Int, val at: Long, val source: String)

enum class BandStatus(val text: String) {
    OFF("nicht verbunden"),
    SCANNING("sucht …"),
    CONNECTING("verbindet …"),
    CONNECTED("verbunden"),
    RECONNECTING("Verbindung verloren, verbinde neu …"),
}

data class BandDevice(val name: String, val address: String, val hasHrService: Boolean, val rssi: Int)

/** Plattform-spezifische Funktionen. Desktop nutzt die leeren Standardwerte. */
interface PlatformHooks {
    val isDesktop: Boolean
    val canReadHealth: Boolean get() = false
    val canUseBand: Boolean get() = false

    val scanResults: StateFlow<List<BandDevice>> get() = MutableStateFlow(emptyList())

    fun requestHealthPermissions() {}
    suspend fun hasHealthPermissions(): Boolean = false
    /** Liest Health Connect und speichert die Daten. Gibt eine Statusmeldung zurück. */
    suspend fun importHealth(days: Int): String = "Auf diesem Gerät nicht verfügbar."

    fun requestBluetoothPermissions() {}
    fun startBandScan() {}
    fun stopBandScan() {}
    fun connectBand(device: BandDevice) {}
    fun disconnectBand() {}

    /** Hintergrunddienst (Live-Puls + OSC) passend zu den Einstellungen starten/stoppen. */
    fun refreshLiveService() {}
    fun scheduleBackgroundWork() {}
    fun setAutostart(enabled: Boolean): String? = null
    fun notify(title: String, text: String) {}
    fun localAddresses(): List<String> = emptyList()
}
