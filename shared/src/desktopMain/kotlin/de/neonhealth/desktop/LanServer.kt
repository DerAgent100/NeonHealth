package de.neonhealth.desktop

import com.sun.net.httpserver.HttpServer
import de.neonhealth.AppContainer
import de.neonhealth.data.now
import de.neonhealth.osc.NeonPorts
import de.neonhealth.platform.LiveHr
import de.neonhealth.sync.Crypto
import de.neonhealth.sync.LanClient
import de.neonhealth.sync.WrongPasswordException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.util.concurrent.Executors

/**
 * PC-Seite im Heimnetz:
 *  - HTTP  47810  POST /sync  (verschlüsselter Datenabgleich mit dem Handy)
 *  - UDP   47811  Suche ("NEONHEALTH?" -> "NEONHEALTH!")
 *  - UDP   47812  Live-Puls vom Handy ({"bpm":96,"t":...})
 */
class LanServer(private val app: AppContainer) {
    private var http: HttpServer? = null
    @Volatile var lastError: String = ""

    fun start() {
        runCatching {
            val server = HttpServer.create(InetSocketAddress(NeonPorts.SYNC_HTTP), 0)
            server.createContext("/sync") { ex ->
                try {
                    if (ex.requestMethod != "POST") { ex.sendResponseHeaders(405, -1); return@createContext }
                    val pw = app.store.settings.value.syncPassword
                    if (pw.isBlank()) { ex.sendResponseHeaders(409, -1); return@createContext }
                    val body = ex.requestBody.use { it.readBytes() }
                    val incoming = try { Crypto.unpack(body, pw) } catch (e: WrongPasswordException) {
                        ex.sendResponseHeaders(403, -1); return@createContext
                    }
                    app.store.merge(incoming)
                    app.store.updateSettings { it.copy(lastLanSync = now()) }
                    val answer = Crypto.pack(app.store.data.value, pw)
                    ex.responseHeaders.add("Content-Type", "application/octet-stream")
                    ex.sendResponseHeaders(200, answer.size.toLong())
                    ex.responseBody.use { it.write(answer) }
                } catch (e: Exception) {
                    lastError = e.message ?: "Fehler"
                    runCatching { ex.sendResponseHeaders(500, -1) }
                } finally {
                    ex.close()
                }
            }
            server.executor = Executors.newFixedThreadPool(2)
            server.start()
            http = server
        }.onFailure { lastError = "Port ${NeonPorts.SYNC_HTTP} belegt: ${it.message}" }

        daemon("NeonHealth-Suche") {
            DatagramSocket(NeonPorts.DISCOVERY).use { s ->
                val buf = ByteArray(256)
                while (true) {
                    val p = DatagramPacket(buf, buf.size)
                    s.receive(p)
                    if (String(p.data, 0, p.length).startsWith(LanClient.DISCOVER_REQUEST)) {
                        val reply = (LanClient.DISCOVER_REPLY + app.store.settings.value.deviceName).toByteArray()
                        s.send(DatagramPacket(reply, reply.size, p.address, p.port))
                    }
                }
            }
        }

        daemon("NeonHealth-Live") {
            DatagramSocket(NeonPorts.LIVE_RELAY).use { s ->
                val buf = ByteArray(512)
                while (true) {
                    val p = DatagramPacket(buf, buf.size)
                    s.receive(p)
                    runCatching {
                        val o = Json.parseToJsonElement(String(p.data, 0, p.length)).jsonObject
                        val bpm = o["bpm"]!!.jsonPrimitive.int
                        if (bpm in 25..250) app.onLiveHr(LiveHr(bpm, now(), "Handy"))
                    }
                }
            }
        }
    }

    private fun daemon(name: String, block: () -> Unit) {
        Thread({ runCatching(block).onFailure { lastError = "$name: ${it.message}" } }, name).apply { isDaemon = true; start() }
    }

    fun stop() { http?.stop(0) }
}
