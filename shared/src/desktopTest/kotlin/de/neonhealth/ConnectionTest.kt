package de.neonhealth

import de.neonhealth.sync.*
import de.neonhealth.model.Settings
import kotlin.test.*

class ConnectionTest {
    @Test fun windowsProtocolLoadsWithoutAndroidRuntime() {
        val dir = java.nio.file.Files.createTempDirectory("neon-ble-test").toFile()
        try {
            val context = android.content.Context(dir)
            nodomain.freeyourgadget.gadgetbridge.GBApplication.init(context)
            val band = nodomain.freeyourgadget.gadgetbridge.impl.GBDevice("02:00:00:00:00:03", "HUAWEI Band 8-Test")
            val app = AppContainer(dir, object : de.neonhealth.platform.PlatformHooks { override val isDesktop = true })
            val listener = de.neonhealth.desktop.WindowsBand(app)
            val sent = mutableListOf<de.neonhealth.huawei.Transport.Op>()
            val provider = nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.HuaweiSupportProvider(
                context, band, { _, ops -> sent.addAll(ops) }, listener)
            provider.paramsProvider.setMtu(244)
            provider.startAuthentication()
            assertTrue(sent.any { it.data != null && it.data.isNotEmpty() })
            assertEquals("AUTHENTICATING", listener.info.value.state)
            assertNotNull(javaClass.getResource("/NeonBandGatt.exe"))
        } finally { dir.deleteRecursively() }
    }

    @Test fun onlyPrivateNumericAddresses() {
        for (host in listOf("127.0.0.1", "8.8.8.8", "192.168.0.300", "10.1.1.1@site", "100.128.0.1", "172.32.0.1", "10.1.2"))
            assertFalse(ConnectionManager.privateHost(host), host)
        for (host in listOf("192.168.0.20", "172.31.0.1", "10.0.0.8", "100.64.10.2"))
            assertTrue(ConnectionManager.privateHost(host), host)
    }

    @Test fun automaticAndManualSelection() {
        val s = Settings(pcHost="192.168.1.10", vpnHost="100.64.0.2")
        fun modes(mode: Route, tunnel: Boolean) = ConnectionManager.targets(s.copy(route=mode), tunnel).map { it.route }
        assertEquals(listOf(Route.USB, Route.VPN, Route.LAN), modes(Route.AUTO, true))
        assertEquals(listOf(Route.USB, Route.LAN), modes(Route.AUTO, false))
        assertEquals(listOf(Route.USB), modes(Route.USB, true))
        assertEquals(listOf(Route.VPN), modes(Route.VPN, true))
        assertTrue(modes(Route.VPN, false).isEmpty())
        assertTrue(modes(Route.BLUETOOTH, true).isEmpty())
    }
}
