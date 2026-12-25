package de.neonhealth.android

import android.annotation.SuppressLint
import android.bluetooth.*
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import de.neonhealth.AppContainer
import de.neonhealth.data.now
import de.neonhealth.data.zone
import de.neonhealth.huawei.Transport
import de.neonhealth.model.HealthDay
import de.neonhealth.model.HrPoint
import de.neonhealth.platform.CoreHacker
import de.neonhealth.model.SleepStage
import de.neonhealth.platform.BandStatus
import de.neonhealth.platform.LiveHr
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.devices.huawei.HuaweiConstants
import nodomain.freeyourgadget.gadgetbridge.devices.huawei.HuaweiPacket
import nodomain.freeyourgadget.gadgetbridge.deviceevents.GBDeviceEvent
import nodomain.freeyourgadget.gadgetbridge.deviceevents.GBDeviceEventBatteryInfo
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice
import nodomain.freeyourgadget.gadgetbridge.model.Alarm
import nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.HuaweiSupportProvider
import nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.HuaweiWatchfaceManager
import nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.*
import java.time.Instant
import java.time.LocalDate
import java.util.ArrayDeque
import java.util.UUID
import kotlin.math.roundToInt

/** Zustand der Huawei-Direktverbindung für die Oberfläche. */
data class HuaweiInfo(
    val state: String = "",
    val detail: String = "",
    val battery: Int = -1,
    val firmware: String = "",
    val model: String = "",
    val lastSync: Long = 0,
    val syncing: Boolean = false,
    /** Unterstützt dieses Band den Echtzeit-Pulsmodus (Dienst 0x07, Befehl 0x1c)? */
    val supportsRealtimeHr: Boolean = false,

)

/**
 * Direkte Verbindung zum Huawei Band 8 (ersetzt Huawei Health).
 * Eigener Code: Bluetooth-GATT-Transport und Übernahme der Daten in NeonHealth.
 * Das Protokoll selbst kommt aus dem Modul `huawei` (Gadgetbridge, AGPL-3.0).
 */
@SuppressLint("MissingPermission")
class HuaweiBand(private val ctx: Context, private val app: AppContainer) : Transport, HuaweiSupportProvider.Listener {

    companion object {
        private const val TAG = "NeonHuawei"
        private val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

        /** Erkennt Huawei-Bänder/-Uhren am Bluetooth-Namen. */
        fun isHuaweiName(name: String?): Boolean =
            name != null && Regex("^(HUAWEI|HONOR) ", RegexOption.IGNORE_CASE).containsMatchIn(name.trim() + " ")
    }

    val info = MutableStateFlow(HuaweiInfo())

    private val main = Handler(Looper.getMainLooper())
    private val manager = ctx.getSystemService(BluetoothManager::class.java)
    @Volatile private var gatt: BluetoothGatt? = null
    private var provider: HuaweiSupportProvider? = null
    private var writeChar: BluetoothGattCharacteristic? = null
    private var wantedAddress: String? = null
    @Volatile private var servicesInitialized = false

    // Warteschlange für GATT-Operationen (Android erlaubt immer nur eine gleichzeitig)
    private val queue = ArrayDeque<Transport.Op>()
    private var busy = false
    private val descriptorQueue = ArrayDeque<BluetoothGattDescriptor>()

    // Sammelwerte während einer Datenübertragung
    private val stepBuckets = HashMap<LocalDate, DayAcc>()
    private val sleepSegments = mutableListOf<Triple<Int, Int, Byte>>()

    private class DayAcc {
        var steps = 0; var kcal = 0; var distance = 0
        val hr = HashMap<Long, MutableList<Int>>()
        val spo2 = mutableListOf<Int>()
        var resting: Int? = null
    }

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
        app.coreHacker.state.value = CoreHacker.State.UNKNOWN
        watchfaces.value = emptyList()
        info.value = info.value.copy(state = "OFF", syncing = false, detail = "Getrennt")
        gatt = null
        periodicSyncJob?.cancel()
        descriptorQueue.clear()
        info.value = info.value.copy(supportsRealtimeHr = false)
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
            if (ch.uuid != BleHeartRate.HR_MEASUREMENT) Log.d(TAG, "RX " + value.joinToString("") { "%02x".format(it) })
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
            main.post { provider?.startAuthentication() }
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
        Log.d(TAG, "TX " + op.data.joinToString("") { "%02x".format(it) })
        val res = g.writeCharacteristic(ch, op.data, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
        if (res != BluetoothStatusCodes.SUCCESS) {
            // Später erneut versuchen
            synchronized(queue) { queue.addFirst(op); busy = false }
            main.postDelayed({ pump() }, 100)
        }
    }

    // ------------------------------------------------------------------
    // Daten holen
    // ------------------------------------------------------------------

    /** Holt Schlaf, Schritte/Puls/SpO₂ (Minutenwerte) und Tagessummen seit dem letzten Abgleich. */
    fun syncData() {
        val p = provider ?: return
        if (info.value.state != HuaweiSupportProvider.STATE_READY) return
        val last = app.store.settings.value.bandLastSync
        val end = (now() / 1000).toInt()
        val start = maxOf(((last / 1000) - 3 * 3600).toInt(), end - 7 * 86_400)
        info.value = info.value.copy(syncing = true, detail = "Daten werden geholt …")
        stepBuckets.clear(); sleepSegments.clear()
        try {
            val builder = p.createLeTransactionBuilder("Datenabruf")
            val sleepReq = GetSleepDataCountRequest(p, builder, start, end)
            val stepReq = GetStepDataCountRequest(p, start, end)
            val totalsReq = GetFitnessTotalsRequest(p)
            sleepReq.setFinalizeReq(object : Request.RequestCallback() {
                override fun call() { runCatching { stepReq.doPerform() }.onFailure { finishSync(false) } }
                override fun handleException(e: Request.ResponseParseException) { runCatching { stepReq.doPerform() } }
            })
            stepReq.setFinalizeReq(object : Request.RequestCallback() {
                override fun call() { runCatching { totalsReq.doPerform() }.onFailure { finishSync(false) } }
                override fun handleException(e: Request.ResponseParseException) { runCatching { totalsReq.doPerform() } }
            })
            totalsReq.setFinalizeReq(object : Request.RequestCallback() {
                override fun call() { finishSync(true) }
                override fun handleException(e: Request.ResponseParseException) { finishSync(false) }
            })
            sleepReq.doPerform()
            builder.queue()
        } catch (e: Exception) {
            Log.w(TAG, "Datenabruf fehlgeschlagen", e)
            finishSync(false)
        }
    }

    private fun finishSync(ok: Boolean) {
        if (ok && app.coreHacker.state.value == CoreHacker.State.UNKNOWN) {
            val current = gatt
            main.post { if (current != null && current === gatt) refreshWatchfaces() }
        }
        flushToStore()
        if (ok) app.store.updateSettings { it.copy(bandLastSync = now()) }
        info.value = info.value.copy(syncing = false, lastSync = if (ok) now() else info.value.lastSync,
            detail = if (ok) "Daten aktualisiert" else "Datenabruf unvollständig")
    }

    /** Gesammelte Werte in die NeonHealth-Tageswerte übernehmen (bestehende Werte anderer Quellen bleiben). */
    private fun flushToStore() {
        val t = now()
        val existing = app.store.data.value.healthDays.associateBy { it.date }
        val days = mutableMapOf<String, HealthDay>()
        fun base(date: LocalDate): HealthDay = days[date.toString()] ?: existing[date.toString()] ?: HealthDay(date.toString(), updatedAt = t)

        stepBuckets.forEach { (date, acc) ->
            val b = base(date)
            val points = acc.hr.toSortedMap().map { (k, v) -> HrPoint(k * 300_000, v.average().roundToInt()) }
            val mergedPoints = (b.hrSamples.filter { p -> points.none { it.t == p.t } } + points).sortedBy { it.t }
            val bpm = mergedPoints.map { it.bpm }
            days[date.toString()] = b.copy(
                steps = maxOf(b.steps ?: 0L, acc.steps.toLong()).takeIf { it > 0 } ?: b.steps,
                kcal = if (acc.kcal > 0) maxOf(b.kcal ?: 0.0, acc.kcal.toDouble()) else b.kcal,
                distanceM = if (acc.distance > 0) maxOf(b.distanceM ?: 0.0, acc.distance.toDouble()) else b.distanceM,
                hrSamples = mergedPoints,
                avgHr = bpm.takeIf { it.isNotEmpty() }?.average()?.roundToInt() ?: b.avgHr,
                minHr = bpm.minOrNull() ?: b.minHr,
                maxHr = bpm.maxOrNull() ?: b.maxHr,
                restingHr = acc.resting ?: b.restingHr,
                spo2 = acc.spo2.takeIf { it.isNotEmpty() }?.average() ?: b.spo2,
                updatedAt = t,
            )
        }

        // Schlaf: Abschnitte zu Nächten zusammenfassen (Lücke > 2 h = neue Nacht), Nacht zählt zum Aufwach-Tag
        val segs = sleepSegments.sortedBy { it.first }
        val nights = mutableListOf<MutableList<Triple<Int, Int, Byte>>>()
        segs.forEach { s -> if (nights.isEmpty() || s.first - nights.last().last().second > 7_200) nights += mutableListOf(s) else nights.last() += s }
        nights.forEach { night ->
            val stages = night.map { (s, e, type) ->
                SleepStage(s * 1000L, e * 1000L, when (type.toInt()) { 0x07 -> 2; 0x06 -> 1; else -> 1 })
            }
            val endDate = Instant.ofEpochSecond(night.last().second.toLong()).atZone(zone).toLocalDate()
            val b = base(endDate)
            fun mins(stage: Int) = stages.filter { it.stage == stage }.sumOf { (it.end - it.start) / 60_000 }.toInt()
            days[endDate.toString()] = b.copy(
                sleepStart = stages.first().start, sleepEnd = stages.last().end,
                sleepMin = mins(1) + mins(2), deepMin = mins(2), lightMin = mins(1), remMin = 0, awakeMin = 0,
                sleepStages = stages, updatedAt = t,
            )
        }
        if (days.isNotEmpty()) app.store.importHealth(days.values.toList(), emptyList(), emptyList())

        // Jüngsten automatisch gemessenen Pulswert an die „Live-Puls"-Anzeige weitergeben.
        // Das Band 8 streamt Puls nicht fortlaufend (kein 0x180D-Dienst, siehe Geräteprotokoll) –
        // es misst automatisch alle paar Minuten. Der echte Zeitpunkt der Messung wird mitgegeben,
        // damit die Oberfläche das Alter des Werts korrekt anzeigen kann.
        days.values.flatMap { it.hrSamples }.maxByOrNull { it.t }?.let { newest ->
            app.onLiveHr(de.neonhealth.platform.LiveHr(newest.bpm, newest.t, "Band (automatische Messung)"))
        }
    }

    // ------------------------------------------------------------------
    // Rückmeldungen der Steuerklasse
    // ------------------------------------------------------------------

    override fun onConnectionState(state: String, detail: String) {
        Log.i(TAG, "Zustand: $state – $detail")
        info.value = info.value.copy(state = state, detail = detail)
        app.bandStatus.value = when (state) {
            HuaweiSupportProvider.STATE_READY -> BandStatus.CONNECTED
            HuaweiSupportProvider.STATE_ERROR -> BandStatus.RECONNECTING
            else -> BandStatus.CONNECTING
        }
    }

    private var periodicSyncJob: kotlinx.coroutines.Job? = null

    override fun onReady() {
        provider?.device?.let { d ->
            info.value = info.value.copy(model = d.model ?: "", firmware = d.firmwareVersion ?: "", battery = d.batteryLevel)
        }
        val supportsRt = provider?.deviceState?.supportsRealtimeHeartRate() == true
        info.value = info.value.copy(supportsRealtimeHr = supportsRt)
        Log.i(TAG, "Echtzeit-Pulsmodus vom Band unterstützt: $supportsRt")
        // Auch ohne Echtzeitdienst braucht das Band den Befehl für automatische Messungen.
        applySetting(de.neonhealth.platform.BandSetting.HEART_RATE_AUTO)
        applySetting(de.neonhealth.platform.BandSetting.SPO2_AUTO)
        syncData()
        // Solange das Band verbunden ist, alle 2 Minuten neu abgleichen – das Band misst den Puls
        // nur automatisch im Hintergrund, häufigeres Abholen hält die Anzeige möglichst aktuell.
        periodicSyncJob?.cancel()
        periodicSyncJob = app.scope.launch {
            while (isActive) {
                delay(2 * 60_000L)
                if (isReady) main.post { syncData() } else break
            }
        }
    }

    override fun onBattery(percent: Int) { info.value = info.value.copy(battery = percent) }

    override fun onDeviceEvent(event: GBDeviceEvent) {
        if (event is GBDeviceEventBatteryInfo && event.batteryIndex == 0 && event.level >= 0) {
            info.value = info.value.copy(battery = event.level)
        }
    }

    override fun onTotals(steps: Int, calories: Int, distanceMeters: Int) {
        val today = LocalDate.now()
        val acc = stepBuckets.getOrPut(today) { DayAcc() }
        acc.steps = maxOf(acc.steps, steps); acc.kcal = maxOf(acc.kcal, calories); acc.distance = maxOf(acc.distance, distanceMeters)
    }

    override fun onStepSample(timestamp: Int, steps: Int, calories: Int, distance: Int, spo2: Int, heartRate: Int, restingHeartRate: Int) {
        val date = Instant.ofEpochSecond(timestamp.toLong()).atZone(zone).toLocalDate()
        val acc = stepBuckets.getOrPut(date) { DayAcc() }
        acc.steps += steps.coerceAtLeast(0); acc.kcal += calories.coerceAtLeast(0); acc.distance += distance.coerceAtLeast(0)
        if (heartRate in 25..250) acc.hr.getOrPut(timestamp * 1000L / 300_000) { mutableListOf() } += heartRate
        if (spo2 in 70..100) acc.spo2 += spo2
        if (restingHeartRate in 25..150) acc.resting = minOf(acc.resting ?: restingHeartRate, restingHeartRate)
    }

    override fun onSleepActivities(data: List<Triple<Int, Int, Byte>>, source: Byte) {
        sleepSegments += data
    }

    override fun onAlarms(alarms: Array<out Alarm>) { /* Wecker-Anzeige folgt in der Band-Verwaltung */ }

    override fun onAsynchronousPacket(packet: HuaweiPacket) {
        Log.d(TAG, "Unaufgefordertes Paket: Dienst ${packet.serviceId} Befehl ${packet.commandId}")
    }

    // ------------------------------------------------------------------
    // Zifferblätter: Liste, aktivieren, löschen, hochladen
    // ------------------------------------------------------------------

    data class WatchfaceEntry(val uuid: java.util.UUID, val name: String)

    val watchfaces = MutableStateFlow<List<WatchfaceEntry>>(emptyList())
    val uploadState = MutableStateFlow(WatchfaceUploadState())
    data class WatchfaceUploadState(val running: Boolean = false, val progress: Int = 0, val message: String = "")

    override fun onWatchfaces(apps: List<nodomain.freeyourgadget.gadgetbridge.impl.GBDeviceApp>) {
        val p = provider ?: return
        if (!isReady || gatt == null) return
        val installed = p.huaweiWatchfaceManager.installedWatchfaceInfoList ?: return
        val core = installed.firstOrNull { it.fileName == CoreHacker.ID }
        app.coreHacker.state.value = when {
            core == null -> CoreHacker.State.MISSING
            core.isCurrent -> CoreHacker.State.ACTIVE
            else -> CoreHacker.State.INSTALLED
        }
        Log.i(TAG, "Core Hacker: ${app.coreHacker.state.value}")
        watchfaces.value = apps.map {
            val id = HuaweiWatchfaceManager.toWatchfaceId(it.uuid)
            WatchfaceEntry(it.uuid, if (id == CoreHacker.ID) "Core Hacker" else it.name ?: id)
        }
    }

    override fun onUploadProgress(percent: Int) {
        uploadState.value = uploadState.value.copy(running = true, progress = percent)
    }

    override fun onUploadDone(success: Boolean, message: String) {
        uploadState.value = WatchfaceUploadState(running = false, progress = if (success) 100 else 0, message = message)
        if (success) refreshWatchfaces()
    }

    /** Liste der installierten Zifferblätter vom Band holen. */
    fun refreshWatchfaces() {
        val p = provider ?: return
        if (!isReady) return
        p.huaweiWatchfaceManager.requestWatchfaceList()
    }

    fun activateCoreHacker() {
        main.post {
            val p = provider ?: return@post
            if (!isReady || gatt == null || uploadState.value.running) return@post
            val installed = p.huaweiWatchfaceManager.installedWatchfaceInfoList.orEmpty()
            val face = installed.firstOrNull { it.fileName == CoreHacker.ID } ?: return@post
            if (face.isCurrent || app.coreHacker.state.value == CoreHacker.State.SWITCHING) return@post
            app.coreHacker.state.value = CoreHacker.State.SWITCHING
            activateWatchface(HuaweiWatchfaceManager.toWatchfaceUUID(face.fileName))
            main.postDelayed({
                if (provider === p) app.coreHacker.state.compareAndSet(CoreHacker.State.SWITCHING, CoreHacker.State.FAILED)
            }, 15_000)
        }
    }

    fun activateWatchface(uuid: java.util.UUID) { provider?.getHuaweiWatchfaceManager()?.setWatchface(uuid) }
    fun deleteWatchface(uuid: java.util.UUID) { provider?.getHuaweiWatchfaceManager()?.deleteWatchface(uuid) }

    /** Lädt eine .hwt-Zifferblatt-Datei (vom Nutzer per Dateiauswahl gewählt) aufs Band. */
    fun uploadWatchface(uri: android.net.Uri) {
        val p = provider ?: return
        if (!isReady) { uploadState.value = WatchfaceUploadState(message = "Band nicht verbunden"); return }
        val um = p.getHuaweiUploadManager()
        val helper = nodomain.freeyourgadget.gadgetbridge.util.UriHelper.get(uri, ctx)
        val data = nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.HuaweiUploadManager.UploadDataFile(helper)
        if (data.getSHA256() == null) { uploadState.value = WatchfaceUploadState(message = "Datei konnte nicht gelesen werden"); return }
        val info = nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.HuaweiUploadManager.FileUploadInfo()
        info.fileType = nodomain.freeyourgadget.gadgetbridge.devices.huawei.packets.FileUpload.Filetype.watchface
        info.fileName = p.getHuaweiWatchfaceManager().randomName
        info.setUploadData(data)
        info.fileUploadCallback = object : nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.HuaweiUploadManager.FileUploadCallback {
            override fun onUploadStart() { uploadState.value = WatchfaceUploadState(running = true, message = "Übertragung läuft …") }
            override fun onUploadProgress(progress: Int) { uploadState.value = uploadState.value.copy(progress = progress) }
            override fun onUploadComplete() { uploadState.value = WatchfaceUploadState(running = false, progress = 100, message = "Zifferblatt übertragen"); refreshWatchfaces() }
            override fun onError(code: Int) { uploadState.value = WatchfaceUploadState(message = "Fehler beim Hochladen (Code $code)") }
        }
        um.fileUploadInfo = info
        uploadState.value = WatchfaceUploadState(running = true, message = "Anfrage wird gesendet …")
        runCatching { SendFileUploadInfo(p, um).doPerform() }.onFailure {
            uploadState.value = WatchfaceUploadState(message = "Fehler: ${it.message}")
        }
    }

    // ------------------------------------------------------------------
    // Einstellungen und Benachrichtigungen ans Band
    // ------------------------------------------------------------------

    /** Schreibt die NeonHealth-Einstellung in die Geräte-Einstellungen und schickt sie ans Band. */
    fun applySetting(setting: de.neonhealth.platform.BandSetting) {
        val p = provider ?: return
        if (!isReady) return
        val s = app.store.settings.value
        val prefs = GBApplication.getDeviceSpecificSharedPrefs(p.device.address).edit()
        val K = nodomain.freeyourgadget.gadgetbridge.activities.devicesettings.DeviceSettingsPreferenceConst::class.java
        fun key(name: String) = K.getField(name).get(null) as String
        val req: Request = when (setting) {
            de.neonhealth.platform.BandSetting.HEART_RATE_AUTO -> {
                prefs.putBoolean(HuaweiConstants.PREF_HUAWEI_HEART_RATE_REALTIME_MODE, info.value.supportsRealtimeHr)
                    .putBoolean(key("PREF_HEARTRATE_AUTOMATIC_ENABLE"), s.bandHrAuto).apply()
                SetAutomaticHeartrateRequest(p)
            }
            de.neonhealth.platform.BandSetting.SPO2_AUTO -> {
                prefs.putBoolean(key("PREF_SPO_AUTOMATIC_ENABLE"), s.bandSpo2Auto).apply(); SetAutomaticSpoRequest(p)
            }
            de.neonhealth.platform.BandSetting.STRESS_AUTO -> SetStressRequest(p, s.bandStressAuto)
            de.neonhealth.platform.BandSetting.TRUSLEEP -> SetTruSleepRequest(p)
            de.neonhealth.platform.BandSetting.LIFT_WRIST -> {
                prefs.putBoolean(key("PREF_LIFTWRIST_NOSHED"), s.bandLiftWrist).apply(); SetActivateOnLiftRequest(p)
            }
            de.neonhealth.platform.BandSetting.WEAR_LEFT -> {
                prefs.putString(key("PREF_WEARLOCATION"), if (s.bandWearLeft) "left" else "right").apply(); SetWearLocationRequest(p)
            }
            de.neonhealth.platform.BandSetting.DND -> {
                prefs.putString(key("PREF_DO_NOT_DISTURB"), if (s.bandDndEnabled) "scheduled" else "off")
                    .putString(key("PREF_DO_NOT_DISTURB_START"), s.bandDndStart)
                    .putString(key("PREF_DO_NOT_DISTURB_END"), s.bandDndEnd).apply()
                SendDndDeleteRequest(p).also { it.nextRequest(SendDndAddRequest(p)) }
            }
        }
        runCatching { req.doPerform() }.onFailure { Log.w(TAG, "Einstellung $setting fehlgeschlagen", it); return }
        if (req is SetAutomaticHeartrateRequest && info.value.supportsRealtimeHr) {
            val current = gatt ?: return
            if (s.bandHrAuto) main.postDelayed({ if (current === gatt) current.discoverServices() }, 2_000)
        }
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

    /** Zugriff für Benachrichtigungen und Einstellungen. */
    val supportProvider: HuaweiSupportProvider? get() = provider
    val isReady: Boolean get() = info.value.state == HuaweiSupportProvider.STATE_READY
}
