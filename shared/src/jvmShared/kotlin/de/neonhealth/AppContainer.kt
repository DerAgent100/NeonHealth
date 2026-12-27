package de.neonhealth

import androidx.compose.runtime.mutableStateListOf
import de.neonhealth.data.Store
import de.neonhealth.domain.Metric
import de.neonhealth.osc.VrChatController
import de.neonhealth.platform.BandStatus
import de.neonhealth.platform.LiveHr
import de.neonhealth.platform.PlatformHooks
import de.neonhealth.sync.SyncManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.time.LocalDate
import java.time.LocalTime

/** Bildschirme der App. */
sealed class Screen {
    data object Start : Screen()
    data class Detail(val metric: Metric) : Screen()
    data object DayEntry : Screen()
    data object Timeline : Screen()
    data object VrChat : Screen()
    data object Settings : Screen()
    data object SettingsSync : Screen()
    data object SettingsSources : Screen()
    data object SettingsGoals : Screen()
    data object SettingsReminders : Screen()
    data object SettingsAppearance : Screen()
    data object About : Screen()
    data object Band : Screen()
    data object BandApps : Screen()
    data object HuaweiImport : Screen()
}

class Navigator {
    val stack = mutableStateListOf<Screen>(Screen.Start)
    val current: Screen get() = stack.last()

    fun go(s: Screen) { stack.add(s) }
    /** Für die PC-Seitenleiste: Bereich direkt öffnen. */
    fun root(s: Screen) { stack.clear(); stack.add(s) }
    fun back(): Boolean {
        if (stack.size <= 1) return false
        stack.removeAt(stack.lastIndex)
        return true
    }
}

/** Hält alle Bausteine der App zusammen (eine Instanz pro Prozess). */
class AppContainer(dataDir: File, val hooks: PlatformHooks) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val store = Store(dataDir)
    val live = MutableStateFlow<LiveHr?>(null)
    val liveHistory = MutableStateFlow<List<LiveHr>>(emptyList())
    val bandStatus = MutableStateFlow(BandStatus.OFF)
    val coreHacker = de.neonhealth.platform.BandFace(de.neonhealth.platform.BandFace.HACKER)
    val coreNeon = de.neonhealth.platform.BandFace(de.neonhealth.platform.BandFace.NEON)
    val connections = de.neonhealth.sync.ConnectionManager()
    val sync = SyncManager(this)
    val vr = VrChatController(scope, store, live, hooks.isDesktop)
    val nav = Navigator()
    val isDesktop get() = hooks.isDesktop

    init {
        vr.start()
        if (!isDesktop) sync.startPeriodic(scope)
    }

    /** Neuer Live-Pulswert (Band oder WLAN-Weiterleitung). */
    fun onLiveHr(hr: LiveHr) {
        live.value = hr
        val cutoff = hr.at - 5 * 60_000
        liveHistory.value = (liveHistory.value + hr).filter { it.at >= cutoff }.takeLast(400)
    }

    /** Fällige Erinnerungen auslösen (wird regelmäßig aufgerufen). */
    fun checkReminders() {
        val today = LocalDate.now().toString()
        val nowT = LocalTime.now()
        val st = store.settings.value
        store.data.value.reminders.filter { it.enabled && !it.deleted }.forEach { r ->
            val due = LocalTime.of(r.hour, r.minute)
            if (!nowT.isBefore(due) && st.reminderFired[r.id] != today) {
                // nur auslösen, wenn nicht schon Stunden vorbei sind
                if (java.time.Duration.between(due, nowT).toMinutes() <= 90) {
                    hooks.notify("NeonHealth", r.title)
                }
                store.updateSettings { it.copy(reminderFired = it.reminderFired + (r.id to today)) }
            }
        }
    }

    companion object {
        lateinit var instance: AppContainer
        val isReady get() = ::instance.isInitialized
    }
}
