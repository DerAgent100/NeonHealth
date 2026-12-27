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

    fun exchange(host: String, blob: ByteArray, port: Int = NeonPorts.SYNC_HTTP,
                 open: ((URL) -> HttpURLConnection)? = null): ByteArray {
        require(host == "127.0.0.1" || ConnectionManager.privateHost(host))
        val url = URL("http://$host:$port/sync")
        val c = open?.invoke(url) ?: (url.openConnection(java.net.Proxy.NO_PROXY) as HttpURLConnection)
        try {
            c.instanceFollowRedirects = false
            c.requestMethod = "POST"
            c.connectTimeout = if (host == "127.0.0.1") 800 else 2400
            c.readTimeout = 12_000
            c.doOutput = true
            c.setFixedLengthStreamingMode(blob.size)
            c.setRequestProperty("Content-Type", "application/octet-stream")
            c.outputStream.use { it.write(blob) }
            val code = c.responseCode
            if (code == 403) throw SyncException("PC-App hat ein anderes Abgleichpasswort")
            if (code == 409) throw SyncException("Bitte Auswahl und Passwort auf dem PC prüfen")
            if (code !in 200..299) throw SyncException("PC-App meldet Fehler $code")
            return c.inputStream.use { it.readBytes() }
        } finally { c.disconnect() }
    }

}
