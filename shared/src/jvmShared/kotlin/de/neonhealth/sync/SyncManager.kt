package de.neonhealth.sync

import de.neonhealth.AppContainer
import de.neonhealth.data.now
import de.neonhealth.model.SyncData
import de.neonhealth.platform.BandStatus
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class SyncState(val running: Boolean = false, val message: String = "")

class SyncManager(private val app: AppContainer) {
    private val store = app.store
    private val connections = app.connections
    private val mutex = Mutex()
    private val _state = MutableStateFlow(SyncState())
    val state = _state.asStateFlow()
    private var nextFull = 0L
    private var lastDiscovery = 0L

    suspend fun syncNow(): String = mutex.withLock {
        withContext(Dispatchers.IO) {
            _state.value = SyncState(true, "Abgleich läuft …")
            val result = when {
                store.settings.value.route == Route.BLUETOOTH -> {
                    app.hooks.syncBand()
                    "Bandabgleich angefragt"
                }
                store.settings.value.syncPassword.isBlank() -> "Abgleichpasswort in den Einstellungen setzen"
                app.isDesktop -> {
                    connections.requestUntil = now() + 120_000
                    "Abgleich angefragt · warte auf Handy"
                }
                else -> exchange(false)
            }
            _state.value = SyncState(false, result)
            result
        }
    }

    private fun exchange(quick: Boolean): String {
        var s = store.settings.value
        if (s.syncPassword.isBlank() || s.route == Route.BLUETOOTH) return "Lokal"
        val tunnel = runCatching { app.hooks.vpnFor(s.vpnHost) }.getOrNull()
        if (s.lanEnabled && s.pcHost.isBlank() && s.route in listOf(Route.AUTO, Route.LAN) &&
            now() - lastDiscovery > 60_000 && connections.contact.value?.route != Route.USB) {
            lastDiscovery = now()
            val found = runCatching { LanClient.discover() }.getOrNull()
            if (found != null && ConnectionManager.privateHost(found)) s = s.copy(pcHost = found)
        }
        val candidates = ConnectionManager.targets(s, tunnel != null)
        var problem = if (s.route == Route.VPN && candidates.isEmpty())
            "VPN und private PC-Adresse prüfen" else "PC nicht erreichbar"
        for (target in candidates) {
            try {
                val key = app.coreNeon.challenge()
                val band = app.bandStatus.value == BandStatus.CONNECTED
                val pulse = app.live.value?.takeIf { now() - it.at in 0..15_000 }
                val link = Link(target.route, now(), quick, pulse?.bpm, pulse?.at ?: 0, band,
                    bandAddress = s.bandAddress, bandName = s.bandName)
                val data = if (quick) SyncData() else store.data.value
                val outgoing = data.copy(faceChallenge = key, faceStatus = app.coreHacker.state.value.name,
                    neonStatus = app.coreNeon.state.value.name, link = link)
                val raw = LanClient.exchange(target.host, Crypto.pack(outgoing, s.syncPassword), target.port,
                    if (target.route == Route.VPN) tunnel else null)
                val answer = Crypto.unpack(raw, s.syncPassword)
                val reply = answer.link
                if (reply == null || reply.responseTo != key || reply.route != target.route)
                    throw SyncException("PC-App aktualisieren")
                if (s.route != store.settings.value.route) return "Verbindungsweg geändert"
                app.hooks.handoffToPC(reply.releaseBand)
                connections.connected(target.route, band)
                if (!quick) {
                    store.merge(answer.local())
                    store.updateSettings { it.copy(lastLanSync = now(), lastSyncError = "",
                        pcHost = if (target.route == Route.LAN && it.pcHost.isBlank()) target.host else it.pcHost) }
                    nextFull = now() + s.syncIntervalMin.coerceAtLeast(5) * 60_000L
                } else if (reply.requestSync) nextFull = 0
                when (answer.faceReply) {
                    key -> app.hooks.activateCoreHacker()
                    "neon:$key" -> app.hooks.useCoreNeon()
                }
                return "PC verbunden · ${target.route.label}"
            } catch (e: WrongPasswordException) { problem = "Passwort prüfen" }
              catch (e: SyncException) { problem = e.message ?: problem }
              catch (_: java.io.IOException) { /* im Automatikmodus nächste Verbindung prüfen */ }
              catch (_: Exception) { problem = "Abgleich fehlgeschlagen" }
        }
        connections.contact.value = null
        if (!quick && store.settings.value.lastSyncError != problem)
            store.updateSettings { it.copy(lastSyncError = problem) }
        return problem
    }

    fun startPeriodic(scope: CoroutineScope) {
        if (app.isDesktop) return
        scope.launch(Dispatchers.IO) {
            delay(6000)
            while (isActive) {
                mutex.withLock {
                    if (store.settings.value.syncPassword.isNotBlank()) {
                        val quick = now() < nextFull
                        if (!quick) nextFull = now() + 60_000
                        val result = exchange(quick)
                        _state.value = SyncState(false, if (connections.contact.value != null) "" else result)
                    }
                }
                delay(when {
                    connections.contact.value == null -> 10_000L
                    app.live.value?.let { now() - it.at in 0..15_000 } == true -> 2_000L
                    else -> 6_000L
                })
            }
        }
    }
}
