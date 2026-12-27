package de.neonhealth.sync

import de.neonhealth.data.now
import de.neonhealth.model.Settings
import de.neonhealth.model.SyncData
import de.neonhealth.osc.NeonPorts
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.Serializable

@Serializable
enum class Route(val label: String) {
    AUTO("Automatisch"), BLUETOOTH("Bluetooth direkt"), USB("USB"), VPN("Privates VPN"), LAN("Heimnetz")
}

@Serializable
data class Link(val route: Route, val sentAt: Long, val quick: Boolean,
                val bpm: Int? = null, val measuredAt: Long = 0, val band: Boolean = false,
                val bandAddress: String = "", val bandName: String = "", val releaseBand: Boolean = false,
                val requestSync: Boolean = false, val responseTo: String? = null)

fun SyncData.local() = copy(faceChallenge=null, faceReply=null, faceStatus=null, neonStatus=null, link=null)

data class Target(val route: Route, val host: String, val port: Int = NeonPorts.SYNC_HTTP)
data class Contact(val route: Route, val at: Long, val band: Boolean)

class ConnectionManager {
    val contact = MutableStateFlow<Contact?>(null)
    val usbStatus = MutableStateFlow("")
    val bluetoothStatus = MutableStateFlow("")
    @Volatile var releaseConfirmed = 0L
    @Volatile var requestUntil = 0L
    fun connected(route: Route, band: Boolean) { contact.value = Contact(route, now(), band) }

    companion object {
        const val USB_PORT = 47813
        const val FRESH = 20_000L
        fun privateHost(ip: String): Boolean {
            val parts = ip.split('.')
            if (parts.size != 4) return false
            val n = parts.map { part ->
                val v = part.toIntOrNull() ?: return false
                if (v !in 0..255 || v.toString() != part) return false
                v
            }
            return n[0]==10 || n[0]==192 && n[1]==168 || n[0]==172 && n[1] in 16..31 ||
                n[0]==100 && n[1] in 64..127
        }

        fun targets(s: Settings, vpnReady: Boolean) = buildList {
            fun use(r: Route) = s.route == Route.AUTO || s.route == r
            if (use(Route.USB)) add(Target(Route.USB, "127.0.0.1", USB_PORT))
            if (use(Route.VPN) && vpnReady && privateHost(s.vpnHost)) add(Target(Route.VPN, s.vpnHost))
            if (use(Route.LAN) && s.lanEnabled && privateHost(s.pcHost) && s.pcHost != s.vpnHost)
                add(Target(Route.LAN, s.pcHost))
        }
    }
}
