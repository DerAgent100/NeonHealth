package de.neonhealth

import de.neonhealth.data.Store
import de.neonhealth.desktop.LanServer
import de.neonhealth.model.EntryType
import de.neonhealth.osc.Osc
import de.neonhealth.osc.UdpSender
import de.neonhealth.platform.PlatformHooks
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
        server.start()
        try {
            val phone = Store(phoneDir)
            phone.addEntry(EntryType.WATER, 330.0)

            val answer = LanClient.exchange("127.0.0.1", Crypto.pack(phone.data.value, "gemeinsam123"))
            phone.merge(Crypto.unpack(answer, "gemeinsam123"))

            assertTrue(phone.data.value.entries.any { it.text == "vom PC" }, "Handy hat PC-Eintrag")
            assertTrue(pc.store.data.value.entries.any { it.value == 330.0 }, "PC hat Handy-Eintrag")

            // falsches Passwort wird abgelehnt
            assertFailsWith<SyncException> { LanClient.exchange("127.0.0.1", Crypto.pack(phone.data.value, "anderes-pw")) }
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
