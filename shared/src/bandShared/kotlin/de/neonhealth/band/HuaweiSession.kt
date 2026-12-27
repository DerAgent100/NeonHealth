package de.neonhealth.band

import android.os.Handler
import android.os.Looper
import android.util.Log
import de.neonhealth.AppContainer
import de.neonhealth.data.now
import de.neonhealth.data.zone
import de.neonhealth.huawei.Transport
import de.neonhealth.model.HealthDay
import de.neonhealth.model.HrPoint
import de.neonhealth.platform.BandFace
import nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.HuaweiUploadManager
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
import nodomain.freeyourgadget.gadgetbridge.model.Alarm
import nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.HuaweiSupportProvider
import nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.HuaweiWatchfaceManager
import nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.*
import java.time.Instant
import java.time.LocalDate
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

/** Gemeinsame Datenerfassung und Zifferblattverwaltung für Android-GATT und Windows-GATT. */
abstract class HuaweiSession<G : Any>(protected val app: AppContainer) : Transport, HuaweiSupportProvider.Listener {
    private val TAG = "NeonHuawei"
    protected val main = Handler(Looper.getMainLooper())
    @Volatile protected var provider: HuaweiSupportProvider? = null
    @Volatile protected var gatt: G? = null
    protected abstract fun loadNeon(): ByteArray
    protected open fun refreshServices(current: G) {}
    val info = MutableStateFlow(HuaweiInfo())

    // Sammelwerte während einer Datenübertragung
    private val stepBuckets = HashMap<LocalDate, DayAcc>()
    private val sleepSegments = mutableListOf<Triple<Int, Int, Byte>>()

    private class DayAcc {
        var steps = 0; var kcal = 0; var distance = 0
        val hr = HashMap<Long, MutableList<Int>>()
        val spo2 = mutableListOf<Int>()
        var resting: Int? = null
    }

    protected fun resetSession() {
        app.coreHacker.state.value = BandFace.State.UNKNOWN
        app.coreNeon.state.value = BandFace.State.UNKNOWN
        if (uploadState.value.running) uploadState.value = WatchfaceUploadState(message = "Verbindung unterbrochen")
        watchfaces.value = emptyList()
        info.value = info.value.copy(state = "OFF", syncing = false, detail = "Getrennt")
        gatt = null
        periodicSyncJob?.cancel()
        info.value = info.value.copy(supportsRealtimeHr = false)
    }

    // ------------------------------------------------------------------
    // Daten holen
    // ------------------------------------------------------------------

    /** Holt Schlaf, Schritte/Puls/SpO₂ (Minutenwerte) und Tagessummen seit dem letzten Abgleich. */
    fun syncData() {
        val p = provider ?: return
        if (!isReady || info.value.syncing || uploadState.value.running) return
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
        if (ok && app.coreHacker.state.value == BandFace.State.UNKNOWN) {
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
        for (face in listOf(app.coreHacker, app.coreNeon)) {
            val item = installed.firstOrNull { it.fileName == face.id }
            face.state.value = when {
                item == null -> BandFace.State.MISSING
                item.isCurrent -> BandFace.State.ACTIVE
                else -> BandFace.State.INSTALLED
            }
        }
        Log.i(TAG, "Core Neon: ${app.coreNeon.state.value}, Core Hacker: ${app.coreHacker.state.value}")
        watchfaces.value = apps.map {
            val id = HuaweiWatchfaceManager.toWatchfaceId(it.uuid)
            WatchfaceEntry(it.uuid, when (id) {
                BandFace.HACKER -> "Core Hacker"
                BandFace.NEON -> "Core Neon ${BandFace.NEON_VERSION}"
                "814260211" -> "Core Neon 2.1.1 (alt)"
                else -> it.name ?: id
            })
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

    fun activateCoreHacker() = useFace(app.coreHacker)
    fun useCoreNeon() = useFace(app.coreNeon)

    private fun useFace(face: BandFace) {
        main.post {
            val p = provider ?: return@post
            if (!isReady || gatt == null || uploadState.value.running) return@post
            val installed = p.huaweiWatchfaceManager.installedWatchfaceInfoList ?: return@post
            val item = installed.firstOrNull { it.fileName == face.id }
            if (item == null) {
                if (face !== app.coreNeon || face.state.value != BandFace.State.MISSING) return@post
                if (!p.device.name.orEmpty().startsWith("HUAWEI Band 8", ignoreCase = true)) {
                    uploadState.value = WatchfaceUploadState(message = "Für Core Neon ein Huawei Band 8 verbinden")
                    return@post
                }
                val bytes = runCatching { loadNeon() }
                    .getOrElse {
                        uploadState.value = WatchfaceUploadState(message = "Core Neon konnte nicht geladen werden")
                        return@post
                    }
                sendFace(p, HuaweiUploadManager.UploadDataBuffer(bytes), "${BandFace.NEON}_${BandFace.NEON_VERSION}")
            } else if (!item.isCurrent && face.state.value == BandFace.State.INSTALLED) {
                activateWatchface(HuaweiWatchfaceManager.toWatchfaceUUID(item.fileName))
                checkActivation(p, face)
            }
        }
    }

    private fun checkActivation(p: HuaweiSupportProvider, face: BandFace) {
        face.state.value = BandFace.State.SWITCHING
        val connection = gatt
        for (delay in listOf(2500L, 8000L, 16000L)) main.postDelayed({
            if (provider === p && connection === gatt && face.state.value != BandFace.State.ACTIVE) refreshWatchfaces()
        }, delay)
        main.postDelayed({
            if (provider === p && connection === gatt) face.state.compareAndSet(BandFace.State.SWITCHING, BandFace.State.FAILED)
        }, 22_000)
    }

    fun activateWatchface(uuid: java.util.UUID) { provider?.getHuaweiWatchfaceManager()?.setWatchface(uuid) }
    fun deleteWatchface(uuid: java.util.UUID) { provider?.getHuaweiWatchfaceManager()?.deleteWatchface(uuid) }

    protected fun sendFace(p: HuaweiSupportProvider, data: HuaweiUploadManager.UploadData, name: String) {
        val um = p.huaweiUploadManager
        if (data.getSHA256() == null) { uploadState.value = WatchfaceUploadState(message = "Datei konnte nicht gelesen werden"); return }
        val info = nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.HuaweiUploadManager.FileUploadInfo()
        info.fileType = nodomain.freeyourgadget.gadgetbridge.devices.huawei.packets.FileUpload.Filetype.watchface
        info.fileName = name
        info.setUploadData(data)
        val connection = gatt
        var lastActivity = android.os.SystemClock.elapsedRealtime()
        val timeout = object : Runnable {
            override fun run() {
                if (provider !== p || connection !== gatt || um.fileUploadInfo !== info) return
                val left = 60_000L - (android.os.SystemClock.elapsedRealtime() - lastActivity)
                if (left > 0) main.postDelayed(this, left) else {
                    um.fileUploadInfo = null
                    uploadState.value = WatchfaceUploadState(message = "Keine Antwort vom Band. Bitte erneut versuchen.")
                    refreshWatchfaces()
                }
            }
        }
        info.fileUploadCallback = object : HuaweiUploadManager.FileUploadCallback {
            override fun onUploadStart() { uploadState.value = WatchfaceUploadState(running = true, message = "Übertragung läuft …") }
            override fun onUploadProgress(progress: Int) {
                lastActivity = android.os.SystemClock.elapsedRealtime()
                uploadState.value = uploadState.value.copy(progress = progress)
            }
            override fun onUploadComplete() {
                if (provider !== p || connection !== gatt) return
                uploadState.value = WatchfaceUploadState(progress = 100, message = "Daten gesendet")
                if (name.startsWith(BandFace.NEON + "_")) checkActivation(p, app.coreNeon)
                else refreshWatchfaces()
            }
            override fun onError(code: Int) { uploadState.value = WatchfaceUploadState(message = "Fehler beim Hochladen (Code $code)") }
        }
        um.fileUploadInfo = info
        main.postDelayed(timeout, 60_000)
        uploadState.value = WatchfaceUploadState(running = true, message = "Anfrage wird gesendet …")
        runCatching { SendFileUploadInfo(p, um).doPerform() }.onFailure {
            um.fileUploadInfo = null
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
            if (s.bandHrAuto) main.postDelayed({ if (current === gatt) refreshServices(current) }, 2_000)
        }
    }
    /** Zugriff für Benachrichtigungen und Einstellungen. */
    val supportProvider: HuaweiSupportProvider? get() = provider
    val isReady: Boolean get() = info.value.state == HuaweiSupportProvider.STATE_READY
}
