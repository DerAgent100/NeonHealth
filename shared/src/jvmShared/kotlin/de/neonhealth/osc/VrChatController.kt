package de.neonhealth.osc

import de.neonhealth.data.Store
import de.neonhealth.data.now
import de.neonhealth.domain.Analytics
import de.neonhealth.model.OscRoute
import de.neonhealth.model.Settings
import de.neonhealth.platform.LiveHr
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.time.LocalDate

/** Feste Ports der App im Heimnetz. */
object NeonPorts {
    const val SYNC_HTTP = 47810
    const val DISCOVERY = 47811
    const val LIVE_RELAY = 47812
}

data class VrStatus(
    val active: Boolean = false,
    val target: String = "",
    val lastSent: String = "",
    val lastAt: Long = 0,
    val error: String = "",
)

/**
 * Sendet Live-Puls, Chatbox und Tageswerte an VRChat.
 *
 * Parameter (Pulsoid-kompatibel):
 *  - /avatar/parameters/HR        (int, bpm)
 *  - /avatar/parameters/isHRBeat  (bool, wechselt bei jedem Herzschlag)
 * Zusätzlich optional: Steps (int), SleepScore (int), SpO2 (int), Stress (int).
 *
 * Auf dem Handy mit Route "über PC-App" wird nur der Puls an die PC-App weitergereicht;
 * die PC-App übernimmt dann OSC und Chatbox.
 */
class VrChatController(
    private val scope: CoroutineScope,
    private val store: Store,
    private val live: StateFlow<LiveHr?>,
    private val isDesktop: Boolean,
) {
    private val udp = UdpSender()
    private var jobs: List<Job> = emptyList()
    private var beat = false

    private val _status = MutableStateFlow(VrStatus())
    val status: StateFlow<VrStatus> = _status.asStateFlow()

    fun start() {
        scope.launch {
            store.settings.map { it.vrEnabled }.distinctUntilChanged().collect { on ->
                jobs.forEach { it.cancel() }
                jobs = if (on) launchLoops() else emptyList()
                _status.update { it.copy(active = on, error = "") }
            }
        }
    }

    private fun s(): Settings = store.settings.value

    private fun freshHr(): LiveHr? = live.value?.takeIf { now() - it.at < 10_000 }

    /** Ziel für OSC-Pakete oder null, wenn dieses Gerät kein OSC sendet. */
    private fun oscTarget(): Pair<String, Int>? {
        val st = s()
        return when {
            isDesktop -> "127.0.0.1" to st.oscPort
            st.oscRoute == OscRoute.DIRECT && st.pcHost.isNotBlank() -> st.pcHost to st.oscPort
            else -> null
        }
    }

    private fun relayTarget(): String? {
        val st = s()
        return if (!isDesktop && st.oscRoute == OscRoute.VIA_PC && st.pcHost.isNotBlank()) st.pcHost else null
    }

    private fun launchLoops(): List<Job> = listOf(
        // Herzschlag: HR + isHRBeat im Takt des Pulses
        scope.launch(Dispatchers.IO) {
            while (isActive) {
                val hr = freshHr()
                val target = oscTarget()
                if (hr != null && target != null && s().paramPulsoid) {
                    beat = !beat
                    send(target, "/avatar/parameters/HR", hr.bpm)
                    send(target, "/avatar/parameters/isHRBeat", beat)
                    delay((60_000L / hr.bpm.coerceIn(30, 220)))
                } else delay(500)
            }
        },
        // Weiterleitung an die PC-App
        scope.launch(Dispatchers.IO) {
            while (isActive) {
                val hr = freshHr()
                val host = relayTarget()
                if (hr != null && host != null) {
                    runCatching {
                        udp.send(host, NeonPorts.LIVE_RELAY, """{"bpm":${hr.bpm},"t":${hr.at}}""".toByteArray())
                        _status.update { it.copy(target = "PC-App · $host", lastSent = "Puls ${hr.bpm} → PC-App", lastAt = now(), error = "") }
                    }.onFailure { e -> _status.update { it.copy(error = e.message ?: "Senden fehlgeschlagen") } }
                }
                delay(1_000)
            }
        },
        // Chatbox
        scope.launch(Dispatchers.IO) {
            while (isActive) {
                val st = s()
                val target = oscTarget()
                if (st.chatboxEnabled && target != null) {
                    val text = renderTemplate(st.chatboxTemplate)
                    send(target, "/chatbox/input", text.take(144), true, false)
                }
                delay(st.chatboxIntervalSec.coerceAtLeast(2) * 1_000L)
            }
        },
        // Tageswerte
        scope.launch(Dispatchers.IO) {
            while (isActive) {
                val st = s()
                val target = oscTarget()
                if (target != null) {
                    val v = values()
                    if (st.paramSteps) v.steps?.let { send(target, "/avatar/parameters/Steps", it) }
                    if (st.paramSleepScore) v.sleepScore?.let { send(target, "/avatar/parameters/SleepScore", it) }
                    if (st.paramSpo2) v.spo2?.let { send(target, "/avatar/parameters/SpO2", it) }
                    if (st.paramStress) v.stress?.let { send(target, "/avatar/parameters/Stress", it) }
                }
                delay(30_000)
            }
        },
    )

    private fun send(target: Pair<String, Int>, address: String, vararg args: Any) {
        runCatching {
            udp.send(target.first, target.second, Osc.message(address, *args))
            val shown = args.firstOrNull()?.let { if (it is String) "\"${it.replace("\n", " ")}\"" else it.toString() } ?: ""
            _status.update { it.copy(target = "${target.first}:${target.second}", lastSent = "${address.substringAfterLast('/')} $shown", lastAt = now(), error = "") }
        }.onFailure { e -> _status.update { it.copy(error = e.message ?: "Senden fehlgeschlagen") } }
    }

    data class Values(val steps: Int?, val kcal: Int?, val sleepScore: Int?, val spo2: Int?, val stress: Int?, val hrMax: Int?, val mood: Int?, val waterMl: Int?)

    fun values(): Values {
        val a = Analytics(store.data.value)
        val today = LocalDate.now()
        val d = a.day(today)
        return Values(
            steps = d?.steps?.toInt(),
            kcal = d?.kcal?.toInt(),
            sleepScore = a.sleepScore(today),
            spo2 = d?.spo2?.toInt(),
            stress = d?.stress,
            hrMax = d?.maxHr,
            mood = a.mood(today)?.toInt(),
            waterMl = a.waterMl(today).toInt(),
        )
    }

    /** Ersetzt die Platzhalter der Chatbox-Vorlage. */
    fun renderTemplate(template: String, hrOverride: Int? = null): String {
        val v = values()
        val hr = hrOverride ?: freshHr()?.bpm
        val moods = listOf("😣", "😕", "😐", "🙂", "😄")
        fun n(x: Int?) = x?.let { Analytics.fmtInt(it.toDouble()) } ?: "–"
        return template
            .replace("{hr}", hr?.toString() ?: "–")
            .replace("{hr_max}", v.hrMax?.toString() ?: "–")
            .replace("{steps}", n(v.steps))
            .replace("{kcal}", n(v.kcal))
            .replace("{stress}", v.stress?.toString() ?: "–")
            .replace("{spo2}", v.spo2?.let { "$it %" } ?: "–")
            .replace("{sleep_score}", v.sleepScore?.toString() ?: "–")
            .replace("{mood}", v.mood?.let { moods[(it - 1).coerceIn(0, 4)] } ?: "–")
            .replace("{water}", v.waterMl?.let { Analytics.fmtDec(it / 1000.0, 2) + " L" } ?: "–")
    }

    companion object {
        val VARIABLES = listOf("{hr}", "{hr_max}", "{steps}", "{kcal}", "{stress}", "{spo2}", "{sleep_score}", "{mood}", "{water}")
    }
}
