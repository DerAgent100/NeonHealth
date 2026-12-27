package de.neonhealth.android

import android.annotation.SuppressLint
import android.bluetooth.*
import android.content.Context
import android.util.Log
import de.neonhealth.AppContainer
import de.neonhealth.data.now
import de.neonhealth.huawei.Transport
import nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.HuaweiUploadManager
import de.neonhealth.platform.BandStatus
import de.neonhealth.platform.LiveHr
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.devices.huawei.HuaweiConstants
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice
import nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.HuaweiSupportProvider
import nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.*
import java.util.ArrayDeque
import java.util.UUID
import de.neonhealth.band.HuaweiSession

/**
 * Direkte Verbindung zum Huawei Band 8 (ersetzt Huawei Health).
 * Eigener Code: Bluetooth-GATT-Transport und Übernahme der Daten in NeonHealth.
 * Das Protokoll selbst kommt aus dem Modul `huawei` (Gadgetbridge, AGPL-3.0).
 */
@SuppressLint("MissingPermission")
class HuaweiBand(private val ctx: Context, app: AppContainer) : HuaweiSession<BluetoothGatt>(app) {
    override fun loadNeon() = ctx.assets.open("watchfaces/core-neon.bin").use { it.readBytes() }
    override fun refreshServices(current: BluetoothGatt) { current.discoverServices() }

    companion object {
        private const val TAG = "NeonHuawei"
        private val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

        /** Erkennt Huawei-Bänder/-Uhren am Bluetooth-Namen. */
        fun isHuaweiName(name: String?): Boolean =
            name != null && Regex("^(HUAWEI|HONOR) ", RegexOption.IGNORE_CASE).containsMatchIn(name.trim() + " ")
    }

    private val manager = ctx.getSystemService(BluetoothManager::class.java)
    private var writeChar: BluetoothGattCharacteristic? = null
    private var wantedAddress: String? = null
    @Volatile private var servicesInitialized = false

    // Warteschlange für GATT-Operationen (Android erlaubt immer nur eine gleichzeitig)
    private val queue = ArrayDeque<Transport.Op>()
    private var busy = false
    private val descriptorQueue = ArrayDeque<BluetoothGattDescriptor>()

    // ------------------------------------------------------------------
    // Verbinden / Trennen
    // ------------------------------------------------------------------

    fun connect(address: String, name: String) {
        disconnect(keepWanted = false)
        wantedAddress = address
        GBApplication.init(ctx)
        val device = GBDevice(address, name)
        provider = HuaweiSupportProvider(ctx, device, this, this)
        open(address)
    }

    fun pairAgain() {
        val old = provider ?: return
        val address = wantedAddress ?: return
        if (info.value.state !in setOf("ERROR", "RECONNECTING") || uploadState.value.running) return
        disconnect(keepWanted = true)
        val next = HuaweiSupportProvider(ctx, old.device, this, this)
        next.requestPairing()
        provider = next
        main.postDelayed({
            if (provider === next && wantedAddress == address && gatt == null) open(address)
        }, 600)
    }

    private fun open(address: String) {
        val dev = manager?.adapter?.getRemoteDevice(address) ?: return
        app.bandStatus.value = BandStatus.CONNECTING
        info.value = info.value.copy(state = "CONNECTING", detail = "Bluetooth verbindet …")
        gatt = dev.connectGatt(ctx, false, gattCb, BluetoothDevice.TRANSPORT_LE)
    }

    fun disconnect(keepWanted: Boolean = false) {
        if (!keepWanted) wantedAddress = null
        val previous = gatt
        resetConnection()
        previous?.let { runCatching { it.disconnect() }; it.close() }
        app.bandStatus.value = BandStatus.OFF
    }

    private fun resetConnection() {
        resetSession()
        descriptorQueue.clear()
        writeChar = null
        servicesInitialized = false
        synchronized(queue) { queue.clear(); busy = false }
    }

    /** Kopplungsdaten vergessen (vor erneutem Koppeln nach Werksreset des Bands). */
    fun forgetPairing() { provider?.forgetPairing() }

    private val gattCb = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (g !== gatt) return
            Log.i(TAG, "GATT Verbindungsstatus: status=$status neu=$newState")
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    info.value = info.value.copy(state = "CONNECTING", detail = "Dienste werden gelesen …")
                    g.requestMtu(512)
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    resetConnection()
                    g.close()
                    val addr = wantedAddress
                    if (addr != null) {
                        app.bandStatus.value = BandStatus.RECONNECTING
                        info.value = info.value.copy(state = "RECONNECTING", detail = "Verbindung verloren, verbinde neu …")
                        main.postDelayed({ if (wantedAddress == addr && gatt == null) open(addr) }, 5_000)
                    } else app.bandStatus.value = BandStatus.OFF
                }
            }
        }

        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
            if (g !== gatt) return
            Log.i(TAG, "MTU = $mtu (status $status)")
            provider?.paramsProvider?.setMtu(mtu - 3)
            g.discoverServices()
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (g !== gatt) return
            Log.i(TAG, "Dienste: " + g.services.joinToString { it.uuid.toString().substring(4, 8) })
            val svc = g.getService(HuaweiConstants.UUID_SERVICE_HUAWEI_SERVICE)
            if (svc == null) {
                fail("Kein Huawei-Dienst gefunden – ist das Band noch mit Huawei Health gekoppelt?")
                return
            }
            writeChar = svc.getCharacteristic(HuaweiConstants.UUID_CHARACTERISTIC_HUAWEI_WRITE)
            val read = svc.getCharacteristic(HuaweiConstants.UUID_CHARACTERISTIC_HUAWEI_READ)
            if (writeChar == null || read == null) { fail("Huawei-Dienst unvollständig"); return }

            if (servicesInitialized) {
                // Erneute Diensteabfrage während einer laufenden Verbindung (z. B. nach dem Umschalten des
                // Echtzeit-Pulsmodus): nur prüfen, ob der Standard-Pulsdienst jetzt verfügbar ist – die
                // Anmeldung läuft bereits und darf nicht noch einmal gestartet werden.
                g.getService(BleHeartRate.HR_SERVICE)?.getCharacteristic(BleHeartRate.HR_MEASUREMENT)?.let { hr ->
                    g.setCharacteristicNotification(hr, true)
                    hr.getDescriptor(CCCD)?.let { g.writeDescriptor(it, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) }
                    Log.i(TAG, "Standard-Pulsdienst erneut abonniert (falls jetzt verfügbar)")
                }
                return
            }
            servicesInitialized = true

            g.setCharacteristicNotification(read, true)
            read.getDescriptor(CCCD)?.let { descriptorQueue.add(it) }
            // Standard-Pulsdienst auf derselben Verbindung (wenn „Herzfrequenz-Datenübertragung“ an ist)
            g.getService(BleHeartRate.HR_SERVICE)?.getCharacteristic(BleHeartRate.HR_MEASUREMENT)?.let { hr ->
                g.setCharacteristicNotification(hr, true)
                hr.getDescriptor(CCCD)?.let { descriptorQueue.add(it) }
            }
            writeNextDescriptor(g)
        }

        override fun onDescriptorWrite(g: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            if (g !== gatt) return
            Log.i(TAG, "Benachrichtigung aktiviert für ${descriptor.characteristic.uuid} (status $status)")
            writeNextDescriptor(g)
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, ch: BluetoothGattCharacteristic, value: ByteArray) {
            if (g !== gatt) return
            when (ch.uuid) {
                HuaweiConstants.UUID_CHARACTERISTIC_HUAWEI_READ -> {
                    val copy = value.copyOf()
                    main.post { runCatching { provider?.onDataReceived(copy) }.onFailure { Log.w(TAG, "Paket fehlerhaft", it) } }
                }
                BleHeartRate.HR_MEASUREMENT -> BleHeartRate.parse(value)?.takeIf { it in 25..250 }?.let {
                    app.onLiveHr(LiveHr(it, now(), "Band"))
                }
            }
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, ch: BluetoothGattCharacteristic, status: Int) {
            if (g !== gatt) return
            synchronized(queue) { busy = false }
            pump()
        }
    }

    private fun writeNextDescriptor(g: BluetoothGatt) {
        val d = descriptorQueue.poll()
        if (d != null) {
            g.writeDescriptor(d, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
        } else {
            // Alle Benachrichtigungen aktiv → Anmeldung beim Band starten
            main.post {
                if (gatt !== g) return@post
                provider?.startAuthentication()
                main.postDelayed({
                    if (gatt === g && info.value.state == HuaweiSupportProvider.STATE_AUTHENTICATING) {
                        fail("Kopplung am Band nicht bestätigt")
                    }
                }, 60_000)
            }
        }
    }

    private fun fail(message: String) {
        info.value = info.value.copy(state = "ERROR", detail = message)
        Log.w(TAG, message)
    }

    // ------------------------------------------------------------------
    // Transport für die Huawei-Anfragen
    // ------------------------------------------------------------------

    override fun submit(name: String, ops: List<Transport.Op>) {
        synchronized(queue) { queue.addAll(ops) }
        pump()
    }

    private fun pump() {
        val g = gatt ?: return
        val op: Transport.Op
        synchronized(queue) {
            if (busy) return
            op = queue.poll() ?: return
            busy = true
        }
        if (op.data == null) {
            main.postDelayed({ synchronized(queue) { busy = false }; pump() }, op.sleepMs.toLong())
            return
        }
        val ch = writeChar
        if (ch == null) { synchronized(queue) { busy = false }; return }
        val res = g.writeCharacteristic(ch, op.data, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
        if (res != BluetoothStatusCodes.SUCCESS) {
            // Später erneut versuchen
            synchronized(queue) { queue.addFirst(op); busy = false }
            main.postDelayed({ pump() }, 100)
        }
    }

    /** Lädt eine .hwt-Zifferblatt-Datei (vom Nutzer per Dateiauswahl gewählt) aufs Band. */
    fun uploadWatchface(uri: android.net.Uri) {
        val p = provider ?: return
        if (!isReady) { uploadState.value = WatchfaceUploadState(message = "Band nicht verbunden"); return }
        if (uploadState.value.running) return
        val helper = nodomain.freeyourgadget.gadgetbridge.util.UriHelper.get(uri, ctx)
        val data = nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.HuaweiUploadManager.UploadDataFile(helper)
        sendFace(p, data, p.huaweiWatchfaceManager.randomName)
    }

    private var notificationId = 0

    /** Handy-Benachrichtigung ans Band schicken. */
    fun sendNotification(appId: String, appName: String, title: String?, text: String?) {
        val p = provider ?: return
        if (!isReady) return
        val spec = nodomain.freeyourgadget.gadgetbridge.model.NotificationSpec(++notificationId).apply {
            this.sourceAppId = appId; this.sourceName = appName; this.title = title; this.body = text
            this.type = nodomain.freeyourgadget.gadgetbridge.model.NotificationType.UNKNOWN
        }
        runCatching { SendNotificationRequest(p).apply { buildNotificationTLVFromNotificationSpec(spec) }.doPerform() }
            .onFailure { Log.w(TAG, "Benachrichtigung fehlgeschlagen", it) }
    }

    /** Eingehenden Anruf am Band anzeigen (bzw. beenden). */
    fun sendCall(name: String?, number: String?, incoming: Boolean) {
        val p = provider ?: return
        if (!isReady) return
        val spec = nodomain.freeyourgadget.gadgetbridge.model.CallSpec().apply {
            this.name = name; this.number = number
            this.command = if (incoming) nodomain.freeyourgadget.gadgetbridge.model.CallSpec.CALL_INCOMING else nodomain.freeyourgadget.gadgetbridge.model.CallSpec.CALL_END
        }
        runCatching {
            if (incoming) SendNotificationRequest(p).apply { buildNotificationTLVFromCallSpec(spec) }.doPerform()
            else StopNotificationRequest(p, 1.toByte()).doPerform()
        }.onFailure { Log.w(TAG, "Anruf-Anzeige fehlgeschlagen", it) }
    }

}
