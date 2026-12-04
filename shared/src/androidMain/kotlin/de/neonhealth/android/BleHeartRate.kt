package de.neonhealth.android

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import de.neonhealth.platform.BandDevice
import de.neonhealth.platform.BandStatus
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.UUID

/**
 * Live-Puls über das Standard-Bluetooth-Herzfrequenzprofil (Service 0x180D, Messwert 0x2A37).
 * Das Band muss dafür „Herzfrequenz-Datenübertragung“ eingeschaltet haben.
 */
@SuppressLint("MissingPermission")
class BleHeartRate(
    private val ctx: Context,
    private val onHr: (Int) -> Unit,
    private val status: MutableStateFlow<BandStatus>,
) {
    companion object {
        val HR_SERVICE: UUID = UUID.fromString("0000180d-0000-1000-8000-00805f9b34fb")
        val HR_MEASUREMENT: UUID = UUID.fromString("00002a37-0000-1000-8000-00805f9b34fb")
        val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

        /** Wert aus dem Herzfrequenz-Messpaket lesen (8 oder 16 Bit). */
        fun parse(value: ByteArray): Int? {
            if (value.size < 2) return null
            val flags = value[0].toInt()
            return if (flags and 0x01 != 0) {
                if (value.size < 3) null else (value[1].toInt() and 0xFF) or ((value[2].toInt() and 0xFF) shl 8)
            } else value[1].toInt() and 0xFF
        }
    }

    val scanResults = MutableStateFlow<List<BandDevice>>(emptyList())
    var lastError: String = ""
        private set

    private val manager = ctx.getSystemService(BluetoothManager::class.java)
    private val adapter: BluetoothAdapter? get() = manager?.adapter
    private val main = Handler(Looper.getMainLooper())
    private var gatt: BluetoothGatt? = null
    private var wanted: String? = null

    // ---------- Suche ----------

    private val scanCb = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val name = result.scanRecord?.deviceName ?: runCatching { result.device.name }.getOrNull() ?: ""
            if (name.isBlank()) return
            val hasHr = result.scanRecord?.serviceUuids?.contains(ParcelUuid(HR_SERVICE)) == true
            val dev = BandDevice(name, result.device.address, hasHr, result.rssi)
            scanResults.value = (scanResults.value.filterNot { it.address == dev.address } + dev)
        }

        override fun onScanFailed(errorCode: Int) {
            lastError = "Suche fehlgeschlagen ($errorCode)"
            status.value = BandStatus.OFF
        }
    }

    fun startScan() {
        val scanner = adapter?.bluetoothLeScanner ?: run { lastError = "Bluetooth ist aus"; return }
        scanResults.value = emptyList()
        status.value = BandStatus.SCANNING
        runCatching {
            scanner.startScan(null, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), scanCb)
            main.postDelayed({ stopScan() }, 20_000)
        }.onFailure { lastError = it.message ?: "Suche nicht möglich"; status.value = BandStatus.OFF }
    }

    fun stopScan() {
        runCatching { adapter?.bluetoothLeScanner?.stopScan(scanCb) }
        if (status.value == BandStatus.SCANNING) status.value = BandStatus.OFF
    }

    // ---------- Verbindung ----------

    private val gattCb = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, st: Int, newState: Int) {
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> { status.value = BandStatus.CONNECTING; g.discoverServices() }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    g.close()
                    if (gatt == g) gatt = null
                    val addr = wanted
                    if (addr != null) {
                        status.value = BandStatus.RECONNECTING
                        main.postDelayed({ if (wanted == addr && gatt == null) open(addr) }, 4_000)
                    } else status.value = BandStatus.OFF
                }
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, st: Int) {
            val ch = g.getService(HR_SERVICE)?.getCharacteristic(HR_MEASUREMENT)
            if (ch == null) {
                lastError = "Kein Puls-Signal gefunden. Am Band „Herzfrequenz-Datenübertragung“ einschalten (evtl. Training starten)."
                status.value = BandStatus.RECONNECTING
                g.disconnect()
                return
            }
            g.setCharacteristicNotification(ch, true)
            ch.getDescriptor(CCCD)?.let { g.writeDescriptor(it, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) }
            lastError = ""
            status.value = BandStatus.CONNECTED
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, ch: BluetoothGattCharacteristic, value: ByteArray) {
            if (ch.uuid == HR_MEASUREMENT) parse(value)?.takeIf { it in 25..250 }?.let(onHr)
        }
    }

    private fun open(address: String) {
        val dev = runCatching { adapter?.getRemoteDevice(address) }.getOrNull() ?: run { lastError = "Gerät nicht gefunden"; return }
        status.value = BandStatus.CONNECTING
        gatt = dev.connectGatt(ctx, false, gattCb, BluetoothDevice.TRANSPORT_LE)
    }

    fun connect(address: String) {
        stopScan()
        if (wanted == address && gatt != null) return
        disconnect()
        wanted = address
        open(address)
    }

    fun disconnect() {
        wanted = null
        gatt?.let { runCatching { it.disconnect(); it.close() } }
        gatt = null
        status.value = BandStatus.OFF
    }
}
