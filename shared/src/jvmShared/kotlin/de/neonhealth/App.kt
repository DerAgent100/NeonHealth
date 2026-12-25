package de.neonhealth

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.neonhealth.domain.Metric
import de.neonhealth.platform.BandStatus
import de.neonhealth.ui.components.Dot
import de.neonhealth.ui.detail.DetailScreen
import de.neonhealth.ui.eingabe.DayEntryScreen
import de.neonhealth.ui.eingabe.QuickEntrySheet
import de.neonhealth.ui.eingabe.TimelineScreen
import de.neonhealth.ui.einstellungen.*
import de.neonhealth.ui.start.StartScreen
import de.neonhealth.ui.start.freshAt
import de.neonhealth.ui.start.displayedPulse
import de.neonhealth.ui.start.rememberTicker
import de.neonhealth.ui.theme.Neon
import de.neonhealth.ui.theme.NeonTheme
import de.neonhealth.ui.vrchat.VrChatScreen

/** Einstieg der Oberfläche (Handy und PC). */
@Composable
fun App(app: AppContainer) {
    val settings by app.store.settings.collectAsState()
    NeonTheme(settings.theme) {
        Box(Modifier.fillMaxSize().background(Neon.c.bg)) {
            if (app.isDesktop) DesktopShell(app) else PhoneShell(app)
        }
    }
}

@Composable
private fun ScreenContent(app: AppContainer, screen: Screen, wide: Boolean) {
    when (screen) {
        Screen.Start -> StartScreen(app, if (wide) 4 else 2)
        is Screen.Detail -> DetailScreen(app, screen.metric, wide)
        Screen.DayEntry -> DayEntryScreen(app, wide)
        Screen.Timeline -> TimelineScreen(app, wide)
        Screen.VrChat -> VrChatScreen(app, wide)
        Screen.Settings -> SettingsScreen(app, wide)
        Screen.SettingsSync -> SyncSettingsScreen(app)
        Screen.SettingsSources -> SourcesScreen(app)
        Screen.SettingsGoals -> GoalsScreen(app)
        Screen.SettingsReminders -> RemindersScreen(app)
        Screen.SettingsAppearance -> AppearanceScreen(app)
        Screen.About -> AboutScreen(app)
        Screen.Band -> de.neonhealth.ui.band.BandScreen(app)
        Screen.BandApps -> de.neonhealth.ui.band.BandAppsScreen(app)
        Screen.HuaweiImport -> de.neonhealth.ui.band.HuaweiImportScreen(app)
    }
}

// ---------------- Handy ----------------

@Composable
private fun PhoneShell(app: AppContainer) {
    val c = Neon.c
    val screen = app.nav.current
    var sheet by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().systemBarsPadding()) {
        key(screen) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                ScreenContent(app, screen, wide = false)
            }
        }
        if (screen == Screen.Start) {
            Box(
                Modifier.align(Alignment.BottomEnd).padding(20.dp).size(58.dp)
                    .then(if (c.dark) Modifier.shadow(14.dp, RoundedCornerShape(14.dp), ambientColor = c.accent, spotColor = c.accent) else Modifier)
                    .clip(RoundedCornerShape(14.dp)).background(c.accent).clickable { sheet = true },
                contentAlignment = Alignment.Center,
            ) { Text("+", color = c.onAccent, fontSize = 30.sp, fontWeight = FontWeight.Bold) }
        }
    }
    if (sheet) QuickEntrySheet(app) { sheet = false }
}

// ---------------- PC ----------------

private data class NavItem(val icon: String, val title: String, val screen: Screen)

private val desktopNav = listOf(
    NavItem("⌂", "Übersicht", Screen.Start),
    NavItem("☾", "Schlaf", Screen.Detail(Metric.SLEEP)),
    NavItem("♥", "Herz & Vital", Screen.Detail(Metric.HEART)),
    NavItem("👣", "Aktivität", Screen.Detail(Metric.STEPS)),
    NavItem("🏃", "Training", Screen.Detail(Metric.TRAINING)),
    NavItem("📝", "Tagebuch", Screen.Timeline),
    NavItem("⚖", "Körper", Screen.Detail(Metric.WEIGHT)),
    NavItem("💧", "Wasser", Screen.Detail(Metric.WATER)),
    NavItem("🍽", "Ernährung", Screen.Detail(Metric.NUTRITION)),
    NavItem("🥽", "VRChat", Screen.VrChat),
    NavItem("⚙", "Einstellungen", Screen.Settings),
)

@Composable
private fun DesktopShell(app: AppContainer) {
    val c = Neon.c
    val screen = app.nav.current
    val root = app.nav.stack.first()
    val settings by app.store.settings.collectAsState()
    val live by app.live.collectAsState()
    val tick = rememberTicker()
    var sheet by remember { mutableStateOf(false) }

    Row(Modifier.fillMaxSize()) {
        Column(Modifier.width(210.dp).fillMaxHeight().background(c.side).padding(horizontal = 10.dp, vertical = 16.dp)) {
            Text("♥ NeonHealth", color = c.accent, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(start = 10.dp, bottom = 16.dp))
            desktopNav.forEach { item ->
                val on = root == item.screen
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(if (on) c.card2 else Color.Transparent)
                        .clickable { app.nav.root(item.screen) }.padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (on) Box(Modifier.width(3.dp).height(16.dp).background(c.accent))
                    Spacer(Modifier.width(if (on) 7.dp else 10.dp))
                    Text("${item.icon}  ${item.title}", color = if (on) c.text else c.muted, fontSize = 14.sp)
                }
            }
            Spacer(Modifier.weight(1f))
            Box(Modifier.fillMaxWidth().height(1.dp).background(c.border))
            val data by app.store.data.collectAsState()
            val today = java.time.LocalDate.now().toString()
            val lastPulse = remember(data, today) {
                displayedPulse(null, data.healthDays.lastOrNull { it.date == today }?.hrSamples.orEmpty())
            }
            val phoneLive = live?.freshAt(tick) == true
            StatusLine(if (phoneLive) c.good else c.muted, when {
                phoneLive -> "Handy sendet Puls"
                lastPulse != null -> "Zuletzt ${lastPulse.bpm} bpm"
                else -> "Kein Live-Puls"
            })
            StatusLine(if (settings.lastLanSync > 0) c.good else c.muted, if (settings.lastLanSync > 0) "WLAN-Abgleich ${ago(settings.lastLanSync, tick)}" else "Noch kein WLAN-Abgleich")
            StatusLine(if (settings.lastSyncError.isBlank() && settings.lastGitSync > 0) c.good else if (settings.lastSyncError.isNotBlank()) c.bad else c.muted,
                if (settings.lastGitSync > 0) "GitHub ${ago(settings.lastGitSync, tick)}" else "GitHub nicht eingerichtet")
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(c.border))
        Box(Modifier.weight(1f).fillMaxHeight()) {
            key(screen) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 12.dp)) {
                    Box(Modifier.widthIn(max = 1100.dp)) {
                        Column {
                            if (app.nav.stack.size > 1) {
                                Text("‹ Zurück", color = c.muted, fontSize = 13.sp, modifier = Modifier.clickable { app.nav.back() }.padding(vertical = 6.dp))
                            }
                            ScreenContent(app, screen, wide = true)
                        }
                    }
                }
            }
            if (screen == Screen.Start || screen == Screen.Timeline) {
                Box(
                    Modifier.align(Alignment.BottomEnd).padding(24.dp).clip(RoundedCornerShape(12.dp)).background(c.accent)
                        .clickable { sheet = true }.padding(horizontal = 18.dp, vertical = 12.dp),
                ) { Text("+ Eintrag", color = c.onAccent, fontWeight = FontWeight.Bold) }
            }
        }
    }
    if (sheet) QuickEntrySheet(app) { sheet = false }
}

@Composable
private fun StatusLine(color: Color, text: String) {
    Row(Modifier.padding(start = 10.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Dot(color, 7.dp)
        Spacer(Modifier.width(7.dp))
        Text(text, color = Neon.c.muted, fontSize = 12.sp)
    }
}

fun ago(t: Long, now: Long): String {
    val m = (now - t) / 60_000
    return when {
        m < 1 -> "gerade eben"
        m < 60 -> "vor $m min"
        m < 1440 -> "vor ${m / 60} h"
        else -> "vor ${m / 1440} Tagen"
    }
}
