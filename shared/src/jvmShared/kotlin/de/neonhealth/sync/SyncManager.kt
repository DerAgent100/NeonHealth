package de.neonhealth.sync

import de.neonhealth.data.Store
import de.neonhealth.data.now
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class SyncState(val running: Boolean = false, val message: String = "")

/** Steuert den Abgleich: zuerst direkt im WLAN mit der PC-App, dann über GitHub. */
class SyncManager(private val store: Store, private val isDesktop: Boolean,
    private val face: de.neonhealth.platform.BandFace, private val activateFace: () -> Unit,
    private val neon: de.neonhealth.platform.BandFace, private val useNeon: () -> Unit) {
    private val mutex = Mutex()
    private val _state = MutableStateFlow(SyncState())
    val state: StateFlow<SyncState> = _state.asStateFlow()

    /** Führt einen Abgleich aus. Gibt eine Statusmeldung zurück. */
    suspend fun syncNow(): String = mutex.withLock {
        withContext(Dispatchers.IO) {
            _state.value = SyncState(true, "Abgleich läuft …")
            val s = store.settings.value
            val msgs = mutableListOf<String>()
            var error = ""
            if (s.syncPassword.isBlank()) {
                val m = "Abgleich noch nicht eingerichtet (Einstellungen → Abgleich)"
                _state.value = SyncState(false, m)
                return@withContext m
            }

            // 1) WLAN (nur Handy -> PC)
            if (!isDesktop && s.lanEnabled) {
                try {
                    var host = s.pcHost
                    if (host.isBlank()) {
                        host = LanClient.discover() ?: ""
                        if (host.isNotBlank()) store.updateSettings { it.copy(pcHost = host) }
                    }
                    if (host.isNotBlank()) {
                        val challenge = face.challenge()
                        val outgoing = store.data.value.copy(faceChallenge = challenge, faceStatus = face.state.value.name, neonStatus = neon.state.value.name)
                        val answer = Crypto.unpack(LanClient.exchange(host, Crypto.pack(outgoing, s.syncPassword)), s.syncPassword)
                        store.merge(answer.copy(faceChallenge = null, faceStatus = null, faceReply = null, neonStatus = null))
                        when (answer.faceReply) {
                            challenge -> activateFace()
                            "neon:$challenge" -> useNeon()
                        }
                        store.updateSettings { it.copy(lastLanSync = now()) }
                        msgs += "PC-App ✓"
                    } else msgs += "PC-App nicht gefunden"
                } catch (e: WrongPasswordException) {
                    error = "PC-App: Passwort passt nicht"
                } catch (e: SyncException) {
                    error = e.message ?: "WLAN-Fehler"
                } catch (e: Exception) {
                    msgs += "PC-App nicht erreichbar"
                }
            }

            // 2) GitHub
            if (s.githubOwner.isNotBlank() && s.githubRepo.isNotBlank() && s.githubToken.isNotBlank()) {
                try {
                    val gh = GitHubSync(s.githubOwner.trim(), s.githubRepo.trim(), s.githubToken.trim())
                    val n = gh.sync(
                        ownId = s.deviceId,
                        deviceName = s.deviceName.ifBlank { if (isDesktop) "PC" else "Handy" },
                        readOthers = { blob -> store.merge(Crypto.unpack(blob, s.syncPassword)) },
                        ownBlob = { Crypto.pack(store.data.value, s.syncPassword) },
                    )
                    store.updateSettings { it.copy(lastGitSync = now()) }
                    msgs += "GitHub ✓ ($n ${if (n == 1) "anderes Gerät" else "andere Geräte"})"
                } catch (e: WrongPasswordException) {
                    error = "GitHub: Daten eines anderen Geräts nutzen ein anderes Passwort"
                } catch (e: SyncException) {
                    error = e.message ?: "GitHub-Fehler"
                } catch (e: Exception) {
                    error = "GitHub nicht erreichbar (${e.javaClass.simpleName})"
                }
            }

            if (msgs.isEmpty() && error.isBlank()) msgs += "Nichts eingerichtet"
            store.updateSettings { it.copy(lastSyncError = error) }
            val text = (msgs + listOfNotNull(error.ifBlank { null })).joinToString(" · ")
            _state.value = SyncState(false, text)
            text
        }
    }

    /** Regelmäßiger Abgleich solange die App läuft (PC; Handy nutzt zusätzlich WorkManager). */
    fun startPeriodic(scope: CoroutineScope) {
        scope.launch {
            delay(5_000)
            while (isActive) {
                runCatching { syncNow() }
                delay(store.settings.value.syncIntervalMin.coerceAtLeast(5) * 60_000L)
            }
        }
    }
}
