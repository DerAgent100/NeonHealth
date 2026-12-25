package de.neonhealth.platform

import kotlinx.coroutines.flow.MutableStateFlow
import java.util.UUID

/** Nur ein bereits installiertes Zifferblatt auswählen, nie eine Datei vom PC ausführen. */
class CoreHacker {
    companion object {
        const val ID = "2186466893"
        const val TIMEOUT = 120_000L
    }

    enum class State(val label: String) {
        UNKNOWN("Bandstatus unbekannt"), MISSING("Auf dem Band nicht gefunden"),
        INSTALLED("Auf dem Band installiert"), ACTIVE("Auf dem Band aktiv"),
        SWITCHING("Aktivierung wird geprüft …"), FAILED("Keine Bestätigung vom Band")
    }

    val state = MutableStateFlow(State.UNKNOWN)
    val pendingUntil = MutableStateFlow(0L)
    val reportedAt = MutableStateFlow(0L)

    // Eine Antwort gilt nur für den laufenden WLAN-Abgleich dieses Handys.
    fun challenge() = UUID.randomUUID().toString()

    @Synchronized
    fun reply(challenge: String?, status: String?, now: Long): String? {
        if (challenge.isNullOrBlank()) return null
        val report = State.entries.firstOrNull { it.name == status } ?: return null
        state.value = report
        reportedAt.value = now
        if (pendingUntil.value <= now || report == State.ACTIVE) {
            pendingUntil.value = 0
            return null
        }
        if (report != State.INSTALLED) return null
        pendingUntil.value = 0
        return challenge
    }
}
