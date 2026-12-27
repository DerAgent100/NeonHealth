package de.neonhealth.desktop

import com.sun.net.httpserver.HttpServer
import de.neonhealth.AppContainer
import de.neonhealth.data.now
import de.neonhealth.osc.NeonPorts
import de.neonhealth.platform.LiveHr
import de.neonhealth.sync.Crypto
import de.neonhealth.sync.LanClient
import de.neonhealth.sync.WrongPasswordException
import de.neonhealth.sync.*
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.util.concurrent.Executors

/** Die USB-Weiterleitung endet ausschließlich am Loopback-Port. */
class LanServer(private val app: AppContainer) {
    private var http: HttpServer? = null
    private var usb: HttpServer? = null
    private var discovery: DatagramSocket? = null
    @Volatile var lastError: String = ""
    val port: Int get() = checkNotNull(http) { lastError }.address.port

    private fun serve(address: InetSocketAddress, usbOnly: Boolean, testing: Boolean): HttpServer {
        val server = HttpServer.create(address, 0)
        server.createContext("/sync") { ex ->
            try {
                fun refuse(code: Int) = ex.sendResponseHeaders(code, -1)
                if (ex.requestMethod != "POST") return@createContext refuse(405)
                val settings = app.store.settings.value
                val pw = settings.syncPassword
                if (pw.isBlank()) return@createContext refuse(409)
                val remote = ex.remoteAddress.address
                if (!remote.isLoopbackAddress && !ConnectionManager.privateHost(remote.hostAddress))
                    return@createContext refuse(403)
                val body = ex.requestBody.use { it.readNBytes(16_777_217) }
                if (body.size > 16_777_216) return@createContext refuse(413)
                val incoming = try { Crypto.unpack(body, pw) } catch (_: WrongPasswordException) {
                    return@createContext refuse(403)
                }
                val link = incoming.link
                val route = link?.route ?: Route.LAN
                val direct = settings.route == Route.BLUETOOTH
                if ((!testing && usbOnly != (route == Route.USB)) ||
                    route !in listOf(Route.LAN, Route.USB, Route.VPN) ||
                    (settings.route != Route.AUTO && !direct && settings.route != route) ||
                    (link != null && (link.responseTo != null || link.sentAt !in now()-60_000..now()+60_000)))
                    return@createContext refuse(409)
                val knownBand = link != null && link.bandName.startsWith("HUAWEI Band 8", true) &&
                    link.bandAddress.matches(Regex("(?i)[0-9a-f]{2}(:[0-9a-f]{2}){5}"))
                if (knownBand && settings.bandAddress.isBlank()) {
                    app.store.updateSettings { it.copy(bandAddress = link!!.bandAddress, bandName = link.bandName) }
                }
                val matching = knownBand && link!!.bandAddress.equals(settings.bandAddress, true)
                if (direct && matching && !link!!.band) app.connections.releaseConfirmed = now()
                if (link?.quick != true) {
                    app.store.merge(incoming.local())
                    app.store.updateSettings { it.copy(lastLanSync = now(), lastSyncError = "") }
                    app.connections.requestUntil = 0
                }
                app.connections.connected(route, link?.band == true)
                if (!direct && link?.bpm != null && link.bpm in 25..250 && link.measuredAt in now()-15_000..now()+1000 &&
                    link.measuredAt > (app.live.value?.at ?: 0))
                    app.onLiveHr(LiveHr(link.bpm, link.measuredAt, "Handy · ${route.label}"))
                val reply = if (direct || app.bandStatus.value == de.neonhealth.platform.BandStatus.CONNECTED) null
                    else app.coreNeon.reply(incoming.faceChallenge, incoming.neonStatus, now())
                    ?: app.coreHacker.reply(incoming.faceChallenge, incoming.faceStatus, now())
                val data = if (link?.quick == true) de.neonhealth.model.SyncData() else app.store.data.value
                val answer = Crypto.pack(data.copy(faceReply = reply, link = Link(route, now(), link?.quick == true,
                    releaseBand = direct && matching && app.connections.bluetoothStatus.value != WindowsBand.FAILED,
                    requestSync = app.connections.requestUntil > now(), responseTo = incoming.faceChallenge)), pw)
                ex.responseHeaders.add("Content-Type", "application/octet-stream")
                ex.sendResponseHeaders(200, answer.size.toLong())
                ex.responseBody.use { it.write(answer) }
            } catch (e: Exception) {
                lastError = e.message ?: "Fehler"
                runCatching { ex.sendResponseHeaders(500, -1) }
            } finally { ex.close() }
        }
        server.executor = Executors.newFixedThreadPool(2)
        server.start()
        return server
    }

    fun start(localOnly: Boolean = false) {
        runCatching {
            val address = if (localOnly) InetSocketAddress("127.0.0.1", 0) else InetSocketAddress(NeonPorts.SYNC_HTTP)
            http = serve(address, false, localOnly)
        }.onFailure { lastError = "PC-Port belegt" }
        if (localOnly) return
        runCatching {
            usb = serve(InetSocketAddress("127.0.0.1", ConnectionManager.USB_PORT), true, false)
            UsbBridge(app).start()
        }.onFailure { app.connections.usbStatus.value = "USB-Port belegt" }
        daemon("NeonHealth-Suche") {
            DatagramSocket(NeonPorts.DISCOVERY).use { s ->
                discovery = s
                val buf = ByteArray(256)
                while (!s.isClosed) {
                    val p = DatagramPacket(buf, buf.size)
                    s.receive(p)
                    if (app.store.settings.value.route in listOf(Route.AUTO, Route.LAN) &&
                        ConnectionManager.privateHost(p.address.hostAddress) &&
                        String(p.data, 0, p.length) == LanClient.DISCOVER_REQUEST) {
                        val reply = LanClient.DISCOVER_REPLY.toByteArray()
                        s.send(DatagramPacket(reply, reply.size, p.address, p.port))
                    }
                }
            }
        }
    }

    private fun daemon(name: String, block: () -> Unit) {
        Thread({ runCatching(block).onFailure { lastError = "$name: ${it.message}" } }, name).apply { isDaemon = true; start() }
    }

    fun stop() {
        discovery?.close()
        for (server in listOfNotNull(http, usb)) {
            server.stop(0)
            (server.executor as? java.util.concurrent.ExecutorService)?.shutdownNow()
        }
        usb = null
        http = null
    }
}
