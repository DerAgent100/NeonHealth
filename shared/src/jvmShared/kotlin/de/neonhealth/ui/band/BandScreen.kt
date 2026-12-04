package de.neonhealth.ui.band

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.neonhealth.AppContainer
import de.neonhealth.Screen
import de.neonhealth.ago
import de.neonhealth.model.Settings
import de.neonhealth.platform.BandSetting
import de.neonhealth.platform.BandStatus
import de.neonhealth.ui.components.*
import de.neonhealth.ui.start.rememberTicker
import de.neonhealth.ui.theme.Neon

/** Schematisches Band (Platzhalter-Grafik, kein Originaldesign). */
@Composable
private fun BandGraphic(bpm: Int?) {
    val c = Neon.c
    Box(
        Modifier.size(width = 46.dp, height = 74.dp).clip(RoundedCornerShape(14.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF1F1F33), Color(0xFF10101A))))
            .border(2.dp, Color(0xFF33334D), RoundedCornerShape(14.dp)).padding(7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)).background(Color.Black).border(1.dp, c.accent.copy(alpha = 0.35f), RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center) {
            Text(bpm?.let { "♥ $it" } ?: "♥", color = c.accent2, fontSize = 9.sp)
        }
    }
}

@Composable
private fun Row(icon: String, title: String, sub: String? = null, value: String? = null, onClick: (() -> Unit)? = null, trailing: @Composable (() -> Unit)? = null) {
    val c = Neon.c
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBox(icon)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) { Body(title); if (sub != null) Sub(sub) }
        if (value != null) Text(value, fontSize = 13.sp, color = c.muted)
        if (trailing != null) trailing() else if (onClick != null) Text("  ›", color = c.muted, fontSize = 16.sp)
    }
}

/** Band-Verwaltung (Variante 1: Gerätekarte + gruppierte Liste). */
@Composable
fun BandScreen(app: AppContainer) {
    val c = Neon.c
    val s by app.store.settings.collectAsState()
    val info by app.hooks.bandInfo.collectAsState()
    val band by app.bandStatus.collectAsState()
    val live by app.live.collectAsState()
    val tick = rememberTicker(5_000)
    var confirmForget by remember { mutableStateOf(false) }
    fun set(setting: BandSetting, block: (Settings) -> Settings) {
        app.store.updateSettings(block)
        app.hooks.applyBandSetting(setting)
    }
    val connected = band == BandStatus.CONNECTED

    Column {
        TopBar(s.bandName.ifBlank { "Band" }, onBack = { app.nav.back() })

        if (s.bandAddress.isBlank()) {
            NeonCard(Modifier.fillMaxWidth()) {
                Body("Noch kein Band gekoppelt", weight = FontWeight.SemiBold)
                Sub("Entkopple das Band zuerst in Huawei Health (dort „Gerät entfernen“), damit NeonHealth sich verbinden kann. Danach hier suchen.", Modifier.padding(top = 6.dp))
                Spacer(Modifier.height(10.dp))
                PrimaryButton("Band suchen") { app.nav.go(Screen.SettingsSources) }
            }
            return@Column
        }

        // Gerätekarte
        NeonCard(Modifier.fillMaxWidth()) {
            androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                BandGraphic(live?.takeIf { tick - it.at < 10_000 }?.bpm)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(info.model.ifBlank { s.bandName.ifBlank { "Band" } }, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.text, modifier = Modifier.weight(1f))
                        StatusPill(band.text, if (connected) c.good else c.muted)
                    }
                    Sub(buildString {
                        append(if (info.battery >= 0) "🔋 ${info.battery} %" else "🔋 –")
                        if (info.firmware.isNotBlank()) append(" · Firmware ${info.firmware}")
                    }, Modifier.padding(top = 6.dp))
                    Sub(when {
                        info.syncing -> "Daten werden geholt …"
                        info.lastSync > 0 -> "Zuletzt synchronisiert ${ago(info.lastSync, tick)}"
                        s.bandLastSync > 0 -> "Zuletzt synchronisiert ${ago(s.bandLastSync, tick)}"
                        else -> info.detail.ifBlank { "Noch nicht synchronisiert" }
                    })
                    if (info.state == "ERROR") Sub(info.detail, color = c.bad)
                }
            }
            Spacer(Modifier.height(12.dp))
            androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton(if (info.syncing) "Läuft …" else "⟳ Synchronisieren", Modifier.weight(1f), enabled = connected && !info.syncing) { app.hooks.syncBand() }
                if (!connected) Box(Modifier.width(120.dp)) {
                    GhostButton("Verbinden") { app.hooks.connectBand(de.neonhealth.platform.BandDevice(s.bandName, s.bandAddress, true, 0)) }
                }
            }
            if (!info.isHuawei) Sub("Dieses Gerät wird nur als Pulsgurt genutzt (kein Huawei-Gerät erkannt).", Modifier.padding(top = 8.dp))
        }

        SectionTitle("Benachrichtigungen")
        NeonCard(Modifier.fillMaxWidth(), padding = 14.dp) {
            Row("📞", "Anrufe", trailing = { NeonSwitch(s.notifyCalls) { v -> app.store.updateSettings { it.copy(notifyCalls = v) } } })
            Divider()
            Row("💬", "Apps", if (s.notifyApps.isEmpty()) "keine ausgewählt" else "${s.notifyApps.size} ausgewählt", onClick = { app.nav.go(Screen.BandApps) })
            if (!app.hooks.hasNotificationAccess()) {
                Divider()
                Row("🔓", "Zugriff auf Benachrichtigungen erlauben", "nötig, damit NeonHealth sie ans Band weitergeben darf", onClick = { app.hooks.openNotificationAccess() })
            }
        }

        SectionTitle("Messungen")
        NeonCard(Modifier.fillMaxWidth(), padding = 14.dp) {
            Row("♥", "Puls dauerhaft messen", trailing = { NeonSwitch(s.bandHrAuto) { v -> set(BandSetting.HEART_RATE_AUTO) { it.copy(bandHrAuto = v) } } })
            Divider()
            Row("🫁", "SpO₂ automatisch", trailing = { NeonSwitch(s.bandSpo2Auto) { v -> set(BandSetting.SPO2_AUTO) { it.copy(bandSpo2Auto = v) } } })
            Divider()
            Row("😰", "Stress automatisch", "braucht einmalig eine Kalibrierung am Band", trailing = { NeonSwitch(s.bandStressAuto) { v -> set(BandSetting.STRESS_AUTO) { it.copy(bandStressAuto = v) } } })
            Divider()
            Row("☾", "Erweiterte Schlafanalyse (TruSleep)", trailing = { NeonSwitch(s.bandTruSleep) { v -> set(BandSetting.TRUSLEEP) { it.copy(bandTruSleep = v) } } })
        }

        SectionTitle("Band")
        NeonCard(Modifier.fillMaxWidth(), padding = 14.dp) {
            Row("🌙", "Nicht stören", if (s.bandDndEnabled) "${s.bandDndStart}–${s.bandDndEnd}" else "aus",
                trailing = { NeonSwitch(s.bandDndEnabled) { v -> set(BandSetting.DND) { it.copy(bandDndEnabled = v) } } })
            if (s.bandDndEnabled) {
                var start by remember { mutableStateOf(s.bandDndStart) }
                var end by remember { mutableStateOf(s.bandDndEnd) }
                androidx.compose.foundation.layout.Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    NeonField(start, { start = it }, "von", Modifier.weight(1f))
                    NeonField(end, { end = it }, "bis", Modifier.weight(1f))
                    Box(Modifier.width(56.dp)) {
                        PrimaryButton("✓", enabled = Regex("""^\d{2}:\d{2}$""").matches(start) && Regex("""^\d{2}:\d{2}$""").matches(end)) {
                            set(BandSetting.DND) { it.copy(bandDndStart = start, bandDndEnd = end) }
                        }
                    }
                }
            }
            Divider()
            Row("✋", "Handgelenk anheben zum Einschalten", trailing = { NeonSwitch(s.bandLiftWrist) { v -> set(BandSetting.LIFT_WRIST) { it.copy(bandLiftWrist = v) } } })
            Divider()
            Row("⌚", "Getragen am", trailing = {
                Box(Modifier.width(150.dp)) { Segmented(listOf(true, false), s.bandWearLeft, { if (it) "links" else "rechts" }, { v -> set(BandSetting.WEAR_LEFT) { it.copy(bandWearLeft = v) } }) }
            })
            Divider()
            Row("⏰", "Wecker", "werden mit den NeonHealth-Erinnerungen verwaltet", onClick = { app.nav.go(Screen.SettingsReminders) })
        }

        if (info.isHuawei) {
            SectionTitle("Band-Display")
            NeonCard(Modifier.fillMaxWidth()) {
                Row("🖥️", "Werte auf dem Band anzeigen", "nutzt dieselbe Vorlage wie die VRChat-Chatbox",
                    trailing = { NeonSwitch(s.bandDisplayEnabled) { v -> app.store.updateSettings { it.copy(bandDisplayEnabled = v) }; app.hooks.refreshBandDisplay() } })
                if (s.bandDisplayEnabled) {
                    Spacer(Modifier.height(8.dp))
                    var tpl by remember(s.bandDisplayTemplate) { mutableStateOf(s.bandDisplayTemplate) }
                    NeonField(tpl, { tpl = it }, "Vorlage (z. B. {hr}, {steps}, {sleep_score})", singleLine = false)
                    Spacer(Modifier.height(8.dp))
                    androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Sub("Alle ${s.bandDisplayIntervalSec} s", Modifier.weight(1f))
                        Box(Modifier.width(90.dp)) {
                            GhostButton("Speichern") { app.store.updateSettings { it.copy(bandDisplayTemplate = tpl) }; app.hooks.refreshBandDisplay() }
                        }
                    }
                }
            }

            SectionTitle("Zifferblätter")
            NeonCard(Modifier.fillMaxWidth()) {
                val faces by app.hooks.watchfaces.collectAsState()
                val upload by app.hooks.watchfaceUpload.collectAsState()
                Row("📥", "Neues Zifferblatt hochladen", "eigene .hwt-Datei wählen", onClick = { if (!upload.running) app.hooks.pickWatchfaceFile() })
                if (upload.running || upload.message.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    if (upload.running) {
                        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(c.track)) {
                            Box(Modifier.fillMaxHeight().fillMaxWidth((upload.progress / 100f).coerceIn(0.02f, 1f)).clip(RoundedCornerShape(3.dp)).background(c.accent))
                        }
                    }
                    Sub(upload.message.ifBlank { "${upload.progress} %" }, Modifier.padding(top = 4.dp))
                }
                Spacer(Modifier.height(8.dp))
                GhostButton("⟳ Liste aktualisieren") { app.hooks.refreshWatchfaces() }
                if (faces.isEmpty()) {
                    Sub("Noch keine eigenen Zifferblätter geladen.", Modifier.padding(top = 10.dp))
                } else {
                    faces.forEachIndexed { i, f ->
                        Divider()
                        Row("⌚", f.name,
                            trailing = {
                                androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    GhostButton("Aktiv", Modifier.width(70.dp)) { app.hooks.activateWatchface(f.id) }
                                    Text("✕", color = c.accent2, fontSize = 16.sp, modifier = Modifier.clickable { app.hooks.deleteWatchface(f.id) }.padding(6.dp))
                                }
                            })
                    }
                }
            }
        }

        SectionTitle("Daten")
        NeonCard(Modifier.fillMaxWidth(), padding = 14.dp) {
            Row("📦", "Huawei-Export importieren", "alte Daten aus Huawei Health übernehmen", onClick = { app.nav.go(Screen.HuaweiImport) })
            Divider()
            Row("⛓️", "Band entkoppeln", "Kopplung in NeonHealth vergessen", onClick = { confirmForget = true })
            if (confirmForget) {
                Sub("Wirklich entkoppeln? Danach muss das Band am Band selbst zurückgesetzt und neu gekoppelt werden.", Modifier.padding(vertical = 6.dp), color = c.warn)
                androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GhostButton("Abbrechen", Modifier.weight(1f)) { confirmForget = false }
                    GhostButton("Entkoppeln", Modifier.weight(1f), color = c.accent2) {
                        app.hooks.disconnectBand(); app.hooks.forgetBandPairing()
                        app.store.updateSettings { it.copy(bandAddress = "", bandName = "", bandActive = false, bandLastSync = 0) }
                        confirmForget = false
                    }
                }
            }
        }
        Spacer(Modifier.height(40.dp))
    }
}

/** Auswahl der Apps, deren Benachrichtigungen ans Band gehen. */
@Composable
fun BandAppsScreen(app: AppContainer) {
    val s by app.store.settings.collectAsState()
    val apps = remember { app.hooks.installedApps() }
    var filter by remember { mutableStateOf("") }
    Column {
        TopBar("Apps fürs Band", onBack = { app.nav.back() })
        NeonField(filter, { filter = it }, "Suchen")
        Spacer(Modifier.height(10.dp))
        Sub("${s.notifyApps.size} von ${apps.size} Apps ausgewählt")
        Spacer(Modifier.height(8.dp))
        NeonCard(Modifier.fillMaxWidth(), padding = 14.dp) {
            val shown = apps.filter { filter.isBlank() || it.label.contains(filter, ignoreCase = true) }
                .sortedByDescending { it.packageName in s.notifyApps }
            if (shown.isEmpty()) Sub("Keine Apps gefunden.")
            shown.forEachIndexed { i, a ->
                if (i > 0) Divider()
                androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Body(a.label, Modifier.weight(1f))
                    NeonSwitch(a.packageName in s.notifyApps) { on ->
                        app.store.updateSettings { st -> st.copy(notifyApps = if (on) (st.notifyApps + a.packageName).distinct() else st.notifyApps - a.packageName) }
                    }
                }
            }
        }
        Spacer(Modifier.height(40.dp))
    }
}
