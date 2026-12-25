package de.neonhealth.sync

import de.neonhealth.osc.NeonPorts
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.URL

/** Handy-Seite des WLAN-Abgleichs mit der PC-App. */
object LanClient {
    const val DISCOVER_REQUEST = "NEONHEALTH?"
    const val DISCOVER_REPLY = "NEONHEALTH!"

    /** Sucht die PC-App per UDP-Broadcast. Gibt die IP-Adresse zurück oder null. */
    fun discover(timeoutMs: Int = 2_000): String? {
        DatagramSocket().use { s ->
            s.broadcast = true
            s.soTimeout = timeoutMs
            val msg = DISCOVER_REQUEST.toByteArray()
            s.send(DatagramPacket(msg, msg.size, InetAddress.getByName("255.255.255.255"), NeonPorts.DISCOVERY))
            val buf = ByteArray(256)
            val p = DatagramPacket(buf, buf.size)
            return try {
                s.receive(p)
                val text = String(p.data, 0, p.length)
                if (text.startsWith(DISCOVER_REPLY)) p.address.hostAddress else null
            } catch (e: SocketTimeoutException) {
                null
            }
        }
    }

    /** Schickt die eigenen (verschlüsselten) Daten und bekommt die zusammengeführten Daten des PCs zurück. */
    fun exchange(host: String, blob: ByteArray, port: Int = NeonPorts.SYNC_HTTP): ByteArray {
        val c = URL("http://$host:$port/sync").openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.connectTimeout = 4_000
        c.readTimeout = 20_000
        c.doOutput = true
        c.setRequestProperty("Content-Type", "application/octet-stream")
        c.outputStream.use { it.write(blob) }
        val code = c.responseCode
        if (code == 403) throw SyncException("PC-App: anderes Abgleich-Passwort eingestellt")
        if (code !in 200..299) throw SyncException("PC-App antwortet mit Fehler $code")
        return c.inputStream.use { it.readBytes() }.also { c.disconnect() }
    }
}
