package de.neonhealth

import de.neonhealth.data.Store
import de.neonhealth.desktop.LanServer
import de.neonhealth.model.EntryType
import de.neonhealth.osc.Osc
import de.neonhealth.osc.UdpSender
import de.neonhealth.platform.PlatformHooks
import de.neonhealth.sync.Link
import de.neonhealth.sync.Route
import de.neonhealth.sync.Crypto
import de.neonhealth.sync.LanClient
import de.neonhealth.sync.SyncException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.nio.file.Files
import kotlin.test.*

class LanIntegrationTest {
    @Test
    fun phoneSyncsWithDesktopOverHttp() {
        val pcDir = Files.createTempDirectory("neon-pc").toFile()
        val phoneDir = Files.createTempDirectory("neon-phone").toFile()
        val pc = AppContainer(pcDir, object : PlatformHooks { override val isDesktop = true })
        pc.store.updateSettings { it.copy(syncPassword = "gemeinsam123") }
        pc.store.addEntry(EntryType.NOTE, text = "vom PC")
        val server = LanServer(pc)
        server.start(localOnly = true)
        try {
            val phone = Store(phoneDir)
            phone.addEntry(EntryType.WATER, 330.0)

            fun exchange(data: de.neonhealth.model.SyncData) =
                LanClient.exchange("127.0.0.1", Crypto.pack(data, "gemeinsam123"), server.port)
            val answer = exchange(phone.data.value)
            phone.merge(Crypto.unpack(answer, "gemeinsam123"))

            assertTrue(phone.data.value.entries.any { it.text == "vom PC" }, "Handy hat PC-Eintrag")
            assertTrue(pc.store.data.value.entries.any { it.value == 330.0 }, "PC hat Handy-Eintrag")

            // falsches Passwort wird abgelehnt
            assertFailsWith<SyncException> { LanClient.exchange("127.0.0.1", Crypto.pack(phone.data.value, "anderes-pw"), server.port) }
            val request = phone.data.value.copy(faceChallenge = "probe", faceStatus = "INSTALLED")
            pc.coreHacker.pendingUntil.value = System.currentTimeMillis() + 60_000
            fun reply() = Crypto.unpack(exchange(request), "gemeinsam123").faceReply
            assertEquals("probe", reply())
            assertNull(reply())
            assertNull(pc.store.data.value.faceChallenge)
            pc.coreHacker.pendingUntil.value = 1
            assertNull(reply())
            pc.coreHacker.pendingUntil.value = System.currentTimeMillis() + 60_000
            assertNull(Crypto.unpack(exchange(request.copy(faceStatus = "ACTIVE")), "gemeinsam123").faceReply)
            assertEquals(0L, pc.coreHacker.pendingUntil.value)

            pc.coreNeon.pendingUntil.value = System.currentTimeMillis() + 60_000
            fun neonReply(status: String?) = Crypto.unpack(
                exchange(request.copy(neonStatus = status)), "gemeinsam123"
            ).faceReply
            assertNull(neonReply(null)) // älteres Handy
            assertNull(neonReply("UNKNOWN"))
            assertEquals("neon:probe", neonReply("MISSING"))
            assertNull(neonReply("MISSING"))
            assertNull(pc.store.data.value.neonStatus)
            pc.coreNeon.pendingUntil.value = System.currentTimeMillis() + 60_000
            assertNull(neonReply("ACTIVE"))
            assertEquals(0L, pc.coreNeon.pendingUntil.value)

            // Puls und Zifferblattstatus ohne Datenbanktransfer, veraltete Werte werden verworfen.
            val timestamp = System.currentTimeMillis()
            val link = Link(Route.USB, timestamp, true, 84, timestamp, true)
            val quick = request.copy(link = link, neonStatus = "ACTIVE")
            val result = Crypto.unpack(exchange(quick), "gemeinsam123")
            assertEquals("probe", result.link?.responseTo)
            assertTrue(result.entries.isEmpty())
            assertEquals(84, pc.live.value?.bpm)
            assertNull(pc.store.data.value.link)
            exchange(quick.copy(link = link.copy(bpm = 95, measuredAt = timestamp - 40_000)))
            assertEquals(84, pc.live.value?.bpm)
            pc.store.updateSettings { it.copy(route = Route.VPN) }
            assertFailsWith<SyncException> { exchange(quick) }
            pc.store.updateSettings { it.copy(route = Route.AUTO) }
            assertFailsWith<SyncException> { exchange(quick.copy(link = link.copy(sentAt = 1))) }

            val band = link.copy(bandAddress = "02:00:00:00:00:01", bandName = "HUAWEI Band 8-Test")
            fun handoff(message: Link) = Crypto.unpack(exchange(quick.copy(link = message)), "gemeinsam123").link!!
            assertFalse(handoff(band).releaseBand)
            assertEquals(band.bandAddress, pc.store.settings.value.bandAddress)
            pc.store.updateSettings { it.copy(route = Route.BLUETOOTH) }
            assertFalse(handoff(band.copy(bandAddress = "02:00:00:00:00:02")).releaseBand)
            assertTrue(handoff(band).releaseBand)
            assertEquals(0L, pc.connections.releaseConfirmed)
            assertTrue(handoff(band.copy(band = false)).releaseBand)
            assertTrue(pc.connections.releaseConfirmed >= timestamp)
            pc.connections.bluetoothStatus.value = de.neonhealth.desktop.WindowsBand.FAILED
            assertFalse(handoff(band).releaseBand)
            assertEquals(84, pc.live.value?.bpm)
        } finally {
            server.stop()
            pcDir.deleteRecursively(); phoneDir.deleteRecursively()
        }
    }

    @Test
    fun oscPacketArrivesOverUdp() {
        DatagramSocket(0).use { rx ->
            rx.soTimeout = 2000
            UdpSender().send("127.0.0.1", rx.localPort, Osc.message("/avatar/parameters/HR", 101))
            val buf = ByteArray(256)
            val p = DatagramPacket(buf, buf.size)
            rx.receive(p)
            assertEquals(Osc.message("/avatar/parameters/HR", 101).toList(), buf.copyOf(p.length).toList())
        }
    }
}
