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

/** Zustand der direkten Band-Verbindung (Huawei). */
data class BandInfo(
    val isHuawei: Boolean = false,
    val state: String = "",
    val detail: String = "",
    val battery: Int = -1,
    val model: String = "",
    val firmware: String = "",
    val lastSync: Long = 0,
    val syncing: Boolean = false,
)

/** Einstellungen, die direkt ans Band geschickt werden. */
enum class BandSetting { HEART_RATE_AUTO, SPO2_AUTO, STRESS_AUTO, TRUSLEEP, LIFT_WRIST, DND, WEAR_LEFT }

data class AppEntry(val packageName: String, val label: String)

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
    /** Direkte Band-Verbindung (nur Android, Huawei). */
    val bandInfo: StateFlow<BandInfo> get() = MutableStateFlow(BandInfo())
    fun syncBand() {}
    fun applyBandSetting(setting: BandSetting) {}
    fun forgetBandPairing() {}
    /** Kopplung über den QR-Code am Band (Kamera). */
    val canScanQr: Boolean get() = false
    fun scanBandQr() {}
    /** Letzte Meldung der QR-Kopplung für die Oberfläche. */
    val qrStatus: StateFlow<String> get() = MutableStateFlow("")

    /** Benachrichtigungen ans Band. */
    fun hasNotificationAccess(): Boolean = false
    fun openNotificationAccess() {}
    fun installedApps(): List<AppEntry> = emptyList()

    fun refreshLiveService() {}
    fun scheduleBackgroundWork() {}
    fun setAutostart(enabled: Boolean): String? = null
    fun notify(title: String, text: String) {}
    fun localAddresses(): List<String> = emptyList()
}
