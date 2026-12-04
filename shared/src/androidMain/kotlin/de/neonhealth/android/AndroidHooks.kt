package de.neonhealth.android

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import de.neonhealth.AppContainer
import de.neonhealth.data.now
import de.neonhealth.platform.BandDevice
import de.neonhealth.platform.LiveHr
import de.neonhealth.platform.PlatformHooks
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first

/** Android-spezifische Funktionen (Health Connect, Bluetooth, Hintergrund, Benachrichtigungen). */
class AndroidHooks(private val ctx: Context) : PlatformHooks {
    override val isDesktop = false
    override val canReadHealth = true
    override val canUseBand = true

    lateinit var app: AppContainer
    val health by lazy { HealthImporter(ctx, app.store) }
    val ble by lazy { BleHeartRate(ctx, { bpm -> app.onLiveHr(LiveHr(bpm, now(), "Band")) }, app.bandStatus) }
    /** Direktverbindung für Huawei-Bänder (ersetzt Huawei Health). */
    val huawei by lazy { HuaweiBand(ctx, app) }

    /** Ist das gespeicherte Band ein Huawei-Gerät? */
    fun isHuaweiBand(): Boolean = HuaweiBand.isHuaweiName(app.store.settings.value.bandName)

    /** Wird von der Activity gesetzt, um Berechtigungsdialoge zu öffnen. */
    var healthPermissionLauncher: ((Set<String>) -> Unit)? = null
    var runtimePermissionLauncher: ((Array<String>) -> Unit)? = null

    override val scanResults: StateFlow<List<BandDevice>> get() = ble.scanResults

    private val bandInfoFlow by lazy {
        kotlinx.coroutines.flow.MutableStateFlow(de.neonhealth.platform.BandInfo()).also { out ->
            app.scope.launch {
                huawei.info.collect { i ->
                    out.value = de.neonhealth.platform.BandInfo(isHuaweiBand(), i.state, i.detail, i.battery, i.model, i.firmware, i.lastSync, i.syncing)
                }
            }
        }
    }
    override val bandInfo: StateFlow<de.neonhealth.platform.BandInfo> get() = bandInfoFlow

    override fun syncBand() { huawei.syncData() }
    override fun applyBandSetting(setting: de.neonhealth.platform.BandSetting) { huawei.applySetting(setting) }
    override fun forgetBandPairing() { huawei.forgetPairing() }

    // ---------- Kopplung per QR-Code ----------

    /** Wird von der Activity gesetzt: öffnet den QR-Code-Scanner. */
    var qrLauncher: (() -> Unit)? = null
    private val qrStatusFlow = kotlinx.coroutines.flow.MutableStateFlow("")
    override val qrStatus: StateFlow<String> get() = qrStatusFlow
    override val canScanQr = true

    override fun scanBandQr() {
        if (!hasBt()) { requestBluetoothPermissions(); return }
        qrLauncher?.invoke()
    }

    /** Ergebnis des Scanners: Adresse auslesen, Band gezielt suchen und verbinden. */
    fun onQrScanned(text: String?) {
        if (text.isNullOrBlank()) { qrStatusFlow.value = "Scan abgebrochen"; return }
        android.util.Log.i("NeonHuawei", "QR-Inhalt: $text")
        val qr = de.neonhealth.platform.parseBandQr(text)
        if (qr == null) { qrStatusFlow.value = "Im QR-Code wurde keine Bluetooth-Adresse gefunden"; return }
        qrStatusFlow.value = "Suche Band ${qr.address} …"
        disconnectBand()
        huawei.forgetPairing()
        ble.startScan()
        app.scope.launch {
            val found = kotlinx.coroutines.withTimeoutOrNull(20_000) {
                ble.scanResults.first { list -> list.any { it.address.equals(qr.address, true) } }
                    .first { it.address.equals(qr.address, true) }
            }
            ble.stopScan()
            val name = found?.name?.ifBlank { null } ?: qr.name ?: "HUAWEI Band 8"
            qrStatusFlow.value = if (found != null) "Band gefunden – verbinde …" else "Band nicht in der Nähe gefunden, versuche trotzdem …"
            connectBand(BandDevice(name, qr.address, true, found?.rssi ?: 0))
        }
    }

    override fun hasNotificationAccess(): Boolean =
        androidx.core.app.NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)

    override fun openNotificationAccess() {
        ctx.startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    override fun installedApps(): List<de.neonhealth.platform.AppEntry> {
        val pm = ctx.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(launcher, 0)
            .map { de.neonhealth.platform.AppEntry(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
            .filter { it.packageName != ctx.packageName }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    override fun requestHealthPermissions() {
        healthPermissionLauncher?.invoke(health.permissions)
    }

    override suspend fun hasHealthPermissions(): Boolean = runCatching { health.hasPermissions() }.getOrDefault(false)

    override suspend fun importHealth(days: Int): String = runCatching { health.import(days) }.getOrElse { "Fehler beim Lesen: ${it.message}" }

    private val runtimePermissions = arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.POST_NOTIFICATIONS)

    fun missingRuntimePermissions(): List<String> =
        runtimePermissions.filter { ContextCompat.checkSelfPermission(ctx, it) != PackageManager.PERMISSION_GRANTED }

    override fun requestBluetoothPermissions() {
        val missing = missingRuntimePermissions()
        if (missing.isNotEmpty()) runtimePermissionLauncher?.invoke(missing.toTypedArray())
    }

    private fun hasBt(): Boolean = missingRuntimePermissions().none { it != Manifest.permission.POST_NOTIFICATIONS }

    override fun startBandScan() {
        if (!hasBt()) { requestBluetoothPermissions(); return }
        ble.startScan()
    }

    override fun stopBandScan() = ble.stopScan()

    override fun connectBand(device: BandDevice) {
        if (!hasBt()) { requestBluetoothPermissions(); return }
        app.store.updateSettings { it.copy(bandAddress = device.address, bandName = device.name.ifBlank { it.bandName }, bandActive = true) }
        refreshLiveService()
    }

    override fun disconnectBand() {
        app.store.updateSettings { it.copy(bandActive = false) }
        ble.disconnect()
        huawei.disconnect()
        refreshLiveService()
    }

    /** Hintergrunddienst starten, solange das Band verbunden sein soll. */
    override fun refreshLiveService() {
        val s = app.store.settings.value
        val intent = Intent(ctx, LiveService::class.java)
        if (s.bandActive && s.bandAddress.isNotBlank() && hasBt()) {
            ContextCompat.startForegroundService(ctx, intent)
        } else {
            ctx.stopService(intent)
        }
    }

    override fun scheduleBackgroundWork() {
        val wm = WorkManager.getInstance(ctx)
        val s = app.store.settings.value
        if (!s.runInBackground) { wm.cancelUniqueWork(SyncWorker.NAME); return }
        val req = PeriodicWorkRequestBuilder<SyncWorker>(s.syncIntervalMin.coerceAtLeast(15).toLong(), TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        wm.enqueueUniquePeriodicWork(SyncWorker.NAME, ExistingPeriodicWorkPolicy.UPDATE, req)
    }

    override fun notify(title: String, text: String) {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val n = NotificationCompat.Builder(ctx, CHANNEL_REMINDER)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title).setContentText(text).setAutoCancel(true)
            .setContentIntent(launchIntent(ctx))
            .build()
        nm.notify((now() % 100_000).toInt(), n)
    }

    companion object {
        const val CHANNEL_LIVE = "live"
        const val CHANNEL_REMINDER = "erinnerungen"

        fun createChannels(ctx: Context) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL_LIVE, "Live-Puls & VRChat", NotificationManager.IMPORTANCE_LOW))
            nm.createNotificationChannel(NotificationChannel(CHANNEL_REMINDER, "Erinnerungen", NotificationManager.IMPORTANCE_DEFAULT))
        }

        fun launchIntent(ctx: Context): android.app.PendingIntent {
            val i = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)!!.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            return android.app.PendingIntent.getActivity(ctx, 0, i, android.app.PendingIntent.FLAG_IMMUTABLE)
        }
    }
}
