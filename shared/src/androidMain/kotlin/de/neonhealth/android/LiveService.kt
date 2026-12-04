package de.neonhealth.android

import android.app.Notification
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import de.neonhealth.AppContainer
import de.neonhealth.data.now
import kotlinx.coroutines.*

/**
 * Vordergrund-Dienst: hält die Bluetooth-Verbindung zum Band und damit den Live-Puls
 * (und das Senden an VRChat) auch bei gesperrtem Bildschirm am Laufen.
 */
class LiveService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val hooks get() = AppContainer.instance.hooks as AndroidHooks

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            hooks.disconnectBand()
            stopSelf()
            return START_NOT_STICKY
        }
        ServiceCompat.startForeground(this, 1, build("Verbinde mit dem Band …"), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        val s = AppContainer.instance.store.settings.value
        if (s.bandAddress.isNotBlank()) {
            if (hooks.isHuaweiBand()) hooks.huawei.connect(s.bandAddress, s.bandName) else hooks.ble.connect(s.bandAddress)
        }
        scope.coroutineContext.cancelChildren()
        scope.launch {
            while (isActive) {
                val app = AppContainer.instance
                val hr = app.live.value?.takeIf { now() - it.at < 10_000 }
                val vr = app.store.settings.value.vrEnabled
                val text = buildString {
                    append(hr?.let { "♥ ${it.bpm} bpm" } ?: "♥ – (${app.bandStatus.value.text})")
                    if (vr) append(if (now() - app.vr.status.value.lastAt < 5_000) " · OSC aktiv" else " · OSC wartet")
                }
                getSystemService(android.app.NotificationManager::class.java).notify(1, build(text))
                delay(3_000)
            }
        }
        return START_STICKY
    }

    private fun build(text: String): Notification {
        val stop = android.app.PendingIntent.getService(this, 1, Intent(this, LiveService::class.java).setAction(ACTION_STOP), android.app.PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, AndroidHooks.CHANNEL_LIVE)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("NeonHealth")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(AndroidHooks.launchIntent(this))
            .addAction(0, "Trennen", stop)
            .build()
    }

    override fun onDestroy() {
        scope.cancel()
        if (!AppContainer.instance.store.settings.value.bandActive) { hooks.ble.disconnect(); hooks.huawei.disconnect() }
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "de.neonhealth.STOP_LIVE"
    }
}
