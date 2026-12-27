package de.neonhealth.desktop

import android.content.Context
import de.neonhealth.AppContainer
import de.neonhealth.band.HuaweiSession
import de.neonhealth.data.now
import de.neonhealth.huawei.Transport
import de.neonhealth.platform.*
import de.neonhealth.sync.ConnectionManager
import de.neonhealth.sync.Route
import java.nio.file.Files
import java.util.Base64
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice
import nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.HuaweiSupportProvider

/** WinRT führt nur GATT aus. Kopplung, Abgleich und Upload laufen im selben Kern wie auf Android. */
class WindowsBand(app: AppContainer) : HuaweiSession<Process>(app) {
    companion object { const val FAILED = "Bluetooth fehlgeschlagen · Auto wählen" }
    private val context = Context(DesktopHooks.dataDir().resolve("Bluetooth"))
    private val status = app.connections.bluetoothStatus
    private val executable by lazy {
        val temp = Files.createTempFile("NeonBandGatt-", ".exe").toFile()
        temp.deleteOnExit()
        checkNotNull(javaClass.getResourceAsStream("/NeonBandGatt.exe")).use { src ->
            temp.outputStream().use { src.copyTo(it) }
        }
        temp.absolutePath
    }
    private val ops = LinkedBlockingQueue<Transport.Op>()
    private val ack = LinkedBlockingQueue<Boolean>()
    val transfer = uploadState.map { WatchfaceUpload(it.running, it.progress, it.message) }
        .stateIn(app.scope, SharingStarted.Eagerly, WatchfaceUpload())
    val details = info.map { BandInfo(true, it.state, it.detail, it.battery, it.model, it.firmware, it.lastSync, it.syncing) }
        .stateIn(app.scope, SharingStarted.Eagerly, BandInfo())

    override fun loadNeon() = checkNotNull(javaClass.getResourceAsStream("/watchfaces/core-neon.bin")).use { it.readBytes() }
    override fun submit(name: String, ops: List<Transport.Op>) {
        if (gatt?.isAlive == true) this.ops.addAll(ops)
    }

    private fun wanted(): Boolean {
        val s = app.store.settings.value
        if (s.route == Route.BLUETOOTH) return status.value != FAILED
        if (s.route != Route.AUTO || !s.bandActive) return false
        val last = app.connections.contact.value
        return last == null || now() - last.at > ConnectionManager.FRESH
    }

    fun start() = app.scope.launch(Dispatchers.IO) {
        val launchTime = now()
        GBApplication.init(context)
        while (isActive) {
            delay(1500)
            if (!wanted()) continue
            val s = app.store.settings.value
            if (s.bandAddress.isBlank() || !s.bandName.startsWith("HUAWEI Band 8", true)) {
                status.value = "Zuerst Handy abgleichen"
                continue
            }
            if (s.route == Route.AUTO && app.connections.contact.value == null && now() - launchTime < 25_000) continue
            val recent = app.connections.contact.value?.let { now() - it.at < ConnectionManager.FRESH } == true
            if (recent && now() - app.connections.releaseConfirmed > ConnectionManager.FRESH) {
                status.value = "Warte auf Freigabe am Handy"
                continue
            }
            status.value = "Bluetooth verbindet …"
            app.bandStatus.value = BandStatus.CONNECTING
            try {
                connect(s.bandAddress, s.bandName)
            } catch (_: Exception) {
                status.value = FAILED
            } finally {
                val process = gatt
                process?.destroyForcibly()
                withContext(NonCancellable + Dispatchers.Main) {
                    resetSession()
                    provider = null
                    ops.clear()
                    ack.clear()
                    app.bandStatus.value = BandStatus.OFF
                }
            }
            if (app.store.settings.value.route == Route.BLUETOOTH) status.value = FAILED
            else status.value = ""
            delay(10_000)
        }
    }

    private suspend fun connect(address: String, name: String) = coroutineScope {
        require(address.matches(Regex("(?i)[0-9a-f]{2}(:[0-9a-f]{2}){5}")))
        val process = ProcessBuilder(executable, address.replace(":", "")).start()
        gatt = process
        val started = now()
        val monitor = launch(Dispatchers.IO) {
            while (process.isAlive) {
                delay(500)
                if ((!wanted() && !uploadState.value.running) || info.value.state == "ERROR" ||
                    (!isReady && now() - started > 45_000)) process.destroyForcibly()
            }
        }
        val writer = launch(Dispatchers.IO) {
            val out = process.outputStream.bufferedWriter()
            try {
                while (process.isAlive) {
                    val op = ops.poll(500, TimeUnit.MILLISECONDS) ?: continue
                    if (op.data == null) { delay(op.sleepMs.toLong()); continue }
                    out.write(Base64.getEncoder().encodeToString(op.data))
                    out.newLine()
                    out.flush()
                    if (ack.poll(8, TimeUnit.SECONDS) != true) break
                }
            } finally { process.destroyForcibly() }
        }
        try {
            process.inputStream.bufferedReader().useLines { lines ->
                for (line in lines) {
                    if (line == "OK") { ack.offer(true); continue }
                    main.post {
                        if (gatt !== process) return@post
                        runCatching {
                            when {
                                line.startsWith("READY ") -> {
                                    val p = HuaweiSupportProvider(context, GBDevice(address, name), this@WindowsBand, this@WindowsBand)
                                    provider = p
                                    p.paramsProvider.setMtu((line.substringAfter(' ').toInt() - 3).coerceIn(20, 514))
                                    p.startAuthentication()
                                }
                                line.startsWith("RX ") -> provider?.onDataReceived(Base64.getDecoder().decode(line.substring(3)))
                                line.startsWith("HR ") && isReady -> {
                                    val bpm = line.substring(3).toInt()
                                    if (bpm in 25..250) app.onLiveHr(LiveHr(bpm, now(), "Band · Bluetooth"))
                                }
                            }
                        }.onFailure { process.destroyForcibly() }
                    }
                }
            }
        } finally {
            process.destroyForcibly()
            monitor.cancel()
            writer.cancel()
        }
    }

    override fun onConnectionState(state: String, detail: String) {
        super.onConnectionState(state, detail)
        status.value = if (detail == "Erstkopplung") "Kopplung am Band bestätigen" else detail
    }

    override fun onReady() {
        app.store.updateSettings { it.copy(bandActive = true) }
        super.onReady()
    }
}
