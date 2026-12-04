package de.neonhealth.ui.einstellungen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.neonhealth.AppContainer
import de.neonhealth.Screen
import de.neonhealth.ago
import de.neonhealth.data.newId
import de.neonhealth.data.now
import de.neonhealth.domain.Analytics
import de.neonhealth.model.GoalMetric
import de.neonhealth.model.Reminder
import de.neonhealth.model.Settings
import de.neonhealth.model.ThemeMode
import de.neonhealth.osc.NeonPorts
import de.neonhealth.platform.BandStatus
import de.neonhealth.sync.GitHubSync
import de.neonhealth.ui.components.*
import de.neonhealth.ui.eingabe.toDoubleDe
import de.neonhealth.ui.start.rememberTicker
import de.neonhealth.ui.theme.Neon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
private fun SettingRow(icon: String, title: String, sub: String? = null, value: String? = null, onClick: (() -> Unit)? = null, trailing: @Composable (() -> Unit)? = null) {
    val c = Neon.c
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBox(icon)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Body(title)
            if (sub != null) Sub(sub)
        }
        if (value != null) Text(value, fontSize = 13.sp, color = c.muted)
        if (trailing != null) trailing()
        else if (onClick != null) Text("  ›", color = c.muted, fontSize = 16.sp)
    }
}

@Composable
private fun Group(content: @Composable ColumnScope.() -> Unit) {
    NeonCard(Modifier.fillMaxWidth(), padding = 14.dp) {
        Column(Modifier.padding(vertical = 0.dp), content = content)
    }
}

/** Einstellungen als gruppierte Liste (Variante 1). */
@Composable
fun SettingsScreen(app: AppContainer, wide: Boolean) {
    val s by app.store.settings.collectAsState()
    val data by app.store.data.collectAsState()
    val band by app.bandStatus.collectAsState()
    val tick = rememberTicker(30_000)
    fun upd(block: (Settings) -> Settings) = app.store.updateSettings(block)

    Column {
        TopBar("Einstellungen", onBack = if (wide) null else ({ app.nav.back() }))

        SectionTitle("Abgleich")
        Group {
            SettingRow("🖥️", if (app.isDesktop) "Handy im WLAN" else "PC-App",
                if (s.lastLanSync > 0) "zuletzt ${ago(s.lastLanSync, tick)}" else if (app.isDesktop) "wartet auf das Handy" else s.pcHost.ifBlank { "nicht gekoppelt" },
                onClick = { app.nav.go(Screen.SettingsSync) })
            Divider()
            SettingRow("🐙", "GitHub-Repository",
                if (s.githubOwner.isBlank()) "nicht eingerichtet" else "privat · ${s.githubRepo}" + if (s.lastGitSync > 0) " · ${ago(s.lastGitSync, tick)}" else "",
                onClick = { app.nav.go(Screen.SettingsSync) })
            Divider()
            SettingRow("🔒", "Verschlüsselung", value = if (s.syncPassword.isBlank()) "Passwort fehlt" else "AES-256 · an", onClick = { app.nav.go(Screen.SettingsSync) })
            Divider()
            SettingRow("⏱️", "Intervall", value = "${s.syncIntervalMin} min", onClick = { app.nav.go(Screen.SettingsSync) })
            if (s.lastSyncError.isNotBlank()) Sub("⚠ ${s.lastSyncError}", color = Neon.c.bad)
        }

        SectionTitle("Datenquellen")
        Group {
            if (app.isDesktop) {
                SettingRow("📱", "Daten kommen vom Handy", "Health Connect und Band laufen über die Handy-App", onClick = { app.nav.go(Screen.SettingsSources) })
            } else {
                SettingRow("❤️", "Health Connect",
                    if (s.lastHealthImport > 0) "zuletzt gelesen ${ago(s.lastHealthImport, tick)} · ${data.healthDays.size} Tage" else "noch nicht verbunden",
                    onClick = { app.nav.go(Screen.SettingsSources) })
                Divider()
                SettingRow("⌚", s.bandName.ifBlank { "Band" }, "Verwaltung · ${band.text}", onClick = { app.nav.go(if (s.bandAddress.isNotBlank()) Screen.Band else Screen.SettingsSources) })
            }
        }

        SectionTitle("Allgemein")
        Group {
            SettingRow("🎯", "Ziele", "${data.goals.count { !it.deleted }} aktiv", onClick = { app.nav.go(Screen.SettingsGoals) })
            Divider()
            SettingRow("🔔", "Erinnerungen", value = "${data.reminders.count { !it.deleted && it.enabled }} aktiv", onClick = { app.nav.go(Screen.SettingsReminders) })
            Divider()
            SettingRow("🎨", "Darstellung", value = when (s.theme) { ThemeMode.SYSTEM -> "System"; ThemeMode.DARK -> "Dunkel"; ThemeMode.LIGHT -> "Hell" },
                onClick = { app.nav.go(Screen.SettingsAppearance) })
            Divider()
            if (app.isDesktop) {
                var msg by remember { mutableStateOf<String?>(null) }
                SettingRow("🚀", "Mit Windows starten", msg, trailing = {
                    NeonSwitch(s.autostart) { on -> msg = app.hooks.setAutostart(on); if (msg == null) upd { it.copy(autostart = on) } }
                })
            } else {
                SettingRow("🔋", "Im Hintergrund laufen", "Live-Puls, OSC, Abgleich und Erinnerungen", trailing = {
                    NeonSwitch(s.runInBackground) { on -> upd { it.copy(runInBackground = on) }; app.hooks.scheduleBackgroundWork(); app.hooks.refreshLiveService() }
                })
            }
            Divider()
            SettingRow("📤", "Daten exportieren", "kommt in einer späteren Version")
            Divider()
            SettingRow("ℹ️", "Über die App", onClick = { app.nav.go(Screen.About) })
        }
        Spacer(Modifier.height(40.dp))
    }
}

/** Abgleich: Passwort, WLAN, GitHub, Intervall. */
@Composable
fun SyncSettingsScreen(app: AppContainer) {
    val c = Neon.c
    val s by app.store.settings.collectAsState()
    val sync by app.sync.state.collectAsState()
    val scope = rememberCoroutineScope()
    val tick = rememberTicker(10_000)
    var pw by remember { mutableStateOf(s.syncPassword) }
    var pw2 by remember { mutableStateOf(s.syncPassword) }
    var host by remember { mutableStateOf(s.pcHost) }
    var owner by remember { mutableStateOf(s.githubOwner) }
    var repo by remember { mutableStateOf(s.githubRepo) }
    var token by remember { mutableStateOf(s.githubToken) }
    var info by remember { mutableStateOf("") }
    fun upd(block: (Settings) -> Settings) = app.store.updateSettings(block)

    Column {
        TopBar("Abgleich", onBack = { app.nav.back() })

        NeonCard(Modifier.fillMaxWidth()) {
            Label("Verschlüsselungs-Passwort")
            Sub("Muss auf Handy und PC gleich sein. Ohne dieses Passwort sind die Daten bei GitHub nicht lesbar – auch nicht für dich. Gut merken!", Modifier.padding(vertical = 6.dp))
            NeonField(pw, { pw = it }, "Passwort", password = true)
            Spacer(Modifier.height(8.dp))
            NeonField(pw2, { pw2 = it }, "Passwort wiederholen", password = true)
            Spacer(Modifier.height(10.dp))
            val ok = pw.length >= 8 && pw == pw2
            PrimaryButton("Passwort speichern", enabled = ok && pw != s.syncPassword) { upd { it.copy(syncPassword = pw) }; info = "Passwort gespeichert" }
            if (pw.isNotEmpty() && pw.length < 8) Sub("Mindestens 8 Zeichen.", color = c.warn)
            if (pw2.isNotEmpty() && pw != pw2) Sub("Die Passwörter stimmen nicht überein.", color = c.warn)
        }
        Spacer(Modifier.height(12.dp))

        NeonCard(Modifier.fillMaxWidth()) {
            Label("Im WLAN")
            if (app.isDesktop) {
                Sub("Die PC-App wartet im Heimnetz auf das Handy (Port ${NeonPorts.SYNC_HTTP}). Beim ersten Start fragt Windows evtl. nach einer Firewall-Freigabe – bitte für private Netzwerke erlauben.", Modifier.padding(top = 6.dp))
                val ips = remember { app.hooks.localAddresses() }
                if (ips.isNotEmpty()) Sub("Adresse dieses PCs: ${ips.joinToString(", ")}", Modifier.padding(top = 6.dp), color = c.accent)
            } else {
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Body("Direkt mit der PC-App abgleichen", Modifier.weight(1f))
                    NeonSwitch(s.lanEnabled) { on -> upd { it.copy(lanEnabled = on) } }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NeonField(host, { host = it.trim(); upd { st -> st.copy(pcHost = host) } }, "IP-Adresse des PCs", Modifier.weight(1f), placeholder = "leer = automatisch suchen")
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.width(92.dp)) {
                        GhostButton("Suchen") {
                            info = "Suche PC-App …"
                            scope.launch {
                                val f = withContext(Dispatchers.IO) { runCatching { de.neonhealth.sync.LanClient.discover() }.getOrNull() }
                                if (f != null) { host = f; upd { it.copy(pcHost = f) }; info = "PC-App gefunden: $f" } else info = "Keine PC-App im WLAN gefunden"
                            }
                        }
                    }
                }
            }
            if (s.lastLanSync > 0) Sub("Zuletzt abgeglichen ${ago(s.lastLanSync, tick)}", Modifier.padding(top = 6.dp))
        }
        Spacer(Modifier.height(12.dp))

        NeonCard(Modifier.fillMaxWidth()) {
            Label("Unterwegs über GitHub")
            Sub("Ein eigenes privates Repository nur für die verschlüsselten Daten. Token: GitHub → Settings → Developer settings → Fine-grained token mit „Contents: Read and write“ für dieses Repo (zum automatischen Anlegen zusätzlich „Administration“).", Modifier.padding(vertical = 6.dp))
            NeonField(owner, { owner = it.trim(); upd { st -> st.copy(githubOwner = owner) } }, "GitHub-Benutzername")
            Spacer(Modifier.height(8.dp))
            NeonField(repo, { repo = it.trim(); upd { st -> st.copy(githubRepo = repo) } }, "Repository", placeholder = "neonhealth-daten")
            Spacer(Modifier.height(8.dp))
            NeonField(token, { token = it.trim(); upd { st -> st.copy(githubToken = token) } }, "Zugriffs-Token", password = true)
            Spacer(Modifier.height(10.dp))
            GhostButton("Repository prüfen / anlegen") {
                info = "Prüfe GitHub …"
                scope.launch {
                    info = withContext(Dispatchers.IO) {
                        runCatching {
                            val gh = GitHubSync(owner, repo, token)
                            if (gh.repoExists()) "Repository gefunden ✓" else { gh.createRepo(); "Privates Repository „$repo“ angelegt ✓" }
                        }.getOrElse { it.message ?: "Fehler" }
                    }
                }
            }
            if (s.lastGitSync > 0) Sub("Zuletzt abgeglichen ${ago(s.lastGitSync, tick)}", Modifier.padding(top = 6.dp))
        }
        Spacer(Modifier.height(12.dp))

        NeonCard(Modifier.fillMaxWidth()) {
            Label("Intervall")
            Spacer(Modifier.height(8.dp))
            Segmented(listOf(5, 15, 30, 60), s.syncIntervalMin, { "$it min" }, { v -> upd { it.copy(syncIntervalMin = v) }; app.hooks.scheduleBackgroundWork() })
            if (!app.isDesktop) Sub("Android erlaubt Hintergrund-Abgleich frühestens alle 15 Minuten.", Modifier.padding(top = 6.dp))
        }
        Spacer(Modifier.height(16.dp))

        PrimaryButton(if (sync.running) "Abgleich läuft …" else "Jetzt synchronisieren", enabled = !sync.running) {
            scope.launch { info = app.sync.syncNow() }
        }
        val msg = info.ifBlank { sync.message }
        if (msg.isNotBlank()) Sub(msg, Modifier.padding(top = 8.dp))
        if (s.lastSyncError.isNotBlank()) Sub("⚠ ${s.lastSyncError}", Modifier.padding(top = 4.dp), color = c.bad)
        Spacer(Modifier.height(40.dp))
    }
}

/** Datenquellen: Health Connect und Band. */
@Composable
fun SourcesScreen(app: AppContainer) {
    val c = Neon.c
    val s by app.store.settings.collectAsState()
    val band by app.bandStatus.collectAsState()
    val results by app.hooks.scanResults.collectAsState()
    val live by app.live.collectAsState()
    val scope = rememberCoroutineScope()
    val tick = rememberTicker()
    var info by remember { mutableStateOf("") }
    var hasPerm by remember { mutableStateOf<Boolean?>(null) }
    // regelmäßig prüfen, damit die Anzeige nach dem Berechtigungsdialog stimmt
    LaunchedEffect(Unit) { while (true) { hasPerm = app.hooks.hasHealthPermissions(); kotlinx.coroutines.delay(2_000) } }

    Column {
        TopBar("Datenquellen", onBack = { app.nav.back() })
        if (app.isDesktop) {
            NeonCard(Modifier.fillMaxWidth()) {
                Body("Die PC-App bekommt alle Gesundheitsdaten vom Handy.", weight = FontWeight.SemiBold)
                Sub("Health Connect und das Band (Live-Puls) laufen über die Handy-App. Die Daten kommen per Abgleich (WLAN oder GitHub), der Live-Puls direkt im WLAN.", Modifier.padding(top = 6.dp))
            }
            return@Column
        }

        NeonCard(Modifier.fillMaxWidth()) {
            Label("Health Connect")
            Sub("Huawei Health → App „Health Sync“ → Health Connect → NeonHealth. In Health Sync Huawei Health als Quelle und Health Connect als Ziel wählen.", Modifier.padding(vertical = 6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Dot(if (hasPerm == true) c.good else c.warn)
                Spacer(Modifier.width(8.dp))
                Body(if (hasPerm == true) "Zugriff erlaubt" else "Zugriff noch nicht erlaubt")
            }
            if (s.lastHealthImport > 0) Sub("Zuletzt gelesen ${ago(s.lastHealthImport, tick)}", Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(10.dp))
            if (hasPerm != true) {
                PrimaryButton("Zugriff erlauben") { app.hooks.requestHealthPermissions() }
                Spacer(Modifier.height(8.dp))
            }
            GhostButton("Jetzt einlesen (30 Tage)") {
                info = "Lese Health Connect …"
                scope.launch { info = app.hooks.importHealth(30); hasPerm = app.hooks.hasHealthPermissions() }
            }
            if (info.isNotBlank()) Sub(info, Modifier.padding(top = 8.dp))
        }
        Spacer(Modifier.height(12.dp))

        NeonCard(Modifier.fillMaxWidth()) {
            Label("Band · Live-Puls per Bluetooth")
            Sub("Am Band: Einstellungen → Training → „Herzfrequenz-Datenübertragung“ einschalten. Je nach Firmware sendet das Band nur während eines laufenden Trainings (z. B. „Indoor-Training“).", Modifier.padding(vertical = 6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Dot(if (band == BandStatus.CONNECTED) c.good else if (band == BandStatus.OFF) c.muted else c.warn)
                Spacer(Modifier.width(8.dp))
                Body("${s.bandName.ifBlank { "Band" }}: ${band.text}", Modifier.weight(1f))
                live?.takeIf { tick - it.at < 10_000 }?.let { Num("${it.bpm} bpm", 14.sp, c.accent2) }
            }
            Spacer(Modifier.height(10.dp))
            if (app.hooks.canScanQr && band != BandStatus.CONNECTED) {
                val qr by app.hooks.qrStatus.collectAsState()
                PrimaryButton("📷 QR-Code am Band scannen") { app.hooks.scanBandQr() }
                Sub("Für Huawei-Bänder: Den Kopplungs-QR-Code am Band scannen – NeonHealth liest daraus die Adresse und verbindet sich.", Modifier.padding(top = 6.dp))
                if (qr.isNotBlank()) Sub(qr, Modifier.padding(top = 4.dp), color = c.accent)
                Spacer(Modifier.height(10.dp))
            }
            if (band == BandStatus.OFF) {
                if (s.bandAddress.isNotBlank()) {
                    PrimaryButton("Mit ${s.bandName.ifBlank { "Band" }} verbinden") {
                        app.hooks.connectBand(de.neonhealth.platform.BandDevice(s.bandName, s.bandAddress, true, 0))
                    }
                    Spacer(Modifier.height(8.dp))
                }
                GhostButton(if (results.isEmpty()) "Nach Geräten suchen" else "Erneut suchen") {
                    app.hooks.requestBluetoothPermissions(); app.hooks.startBandScan()
                }
            } else if (band == BandStatus.SCANNING) {
                GhostButton("Suche stoppen") { app.hooks.stopBandScan() }
            } else {
                GhostButton("Trennen", color = c.accent2) { app.hooks.disconnectBand() }
            }
            if (results.isNotEmpty() && band == BandStatus.SCANNING || results.isNotEmpty() && band == BandStatus.OFF) {
                Spacer(Modifier.height(8.dp))
                results.sortedWith(compareByDescending<de.neonhealth.platform.BandDevice> { it.hasHrService }.thenByDescending { it.rssi }).forEach { d ->
                    Row(Modifier.fillMaxWidth().clickable { app.hooks.connectBand(d) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Body(d.name.ifBlank { "Unbekanntes Gerät" })
                            Sub("${d.address}${if (d.hasHrService) " · sendet Puls ♥" else ""}")
                        }
                        Text("Verbinden ›", color = c.accent, fontSize = 13.sp)
                    }
                    Divider()
                }
            }
        }
        Spacer(Modifier.height(40.dp))
    }
}

/** Ziele. */
@Composable
fun GoalsScreen(app: AppContainer) {
    val data by app.store.data.collectAsState()
    val a = Analytics(data)
    Column {
        TopBar("Ziele", onBack = { app.nav.back() })
        GoalMetric.entries.forEach { m ->
            val cur = a.goal(m)
            var txt by remember(m, cur) { mutableStateOf(cur?.let { if (m == GoalMetric.WEIGHT_KG) Analytics.fmtDec(it) else it.toLong().toString() } ?: "") }
            NeonCard(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                Label(m.title)
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    NeonField(txt, { txt = it }, m.unit, Modifier.weight(1f), number = true, placeholder = "kein Ziel")
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.width(110.dp)) {
                        PrimaryButton("Speichern", enabled = txt.toDoubleDe() != cur) { app.store.setGoal(m, txt.toDoubleDe()) }
                    }
                }
                if (m == GoalMetric.SLEEP_MIN) Sub("480 min = 8 Stunden", Modifier.padding(top = 4.dp))
            }
        }
        Sub("Leeres Feld + Speichern entfernt ein Ziel.")
        Spacer(Modifier.height(40.dp))
    }
}

/** Erinnerungen. */
@Composable
fun RemindersScreen(app: AppContainer) {
    val c = Neon.c
    val data by app.store.data.collectAsState()
    var title by remember { mutableStateOf("") }
    var time by remember { mutableStateOf("14:00") }
    Column {
        TopBar("Erinnerungen", onBack = { app.nav.back() })
        NeonCard(Modifier.fillMaxWidth(), padding = 14.dp) {
            val list = data.reminders.filter { !it.deleted }.sortedBy { it.hour * 60 + it.minute }
            if (list.isEmpty()) Sub("Noch keine Erinnerungen.")
            list.forEachIndexed { i, r ->
                if (i > 0) Divider()
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Num("%02d:%02d".format(r.hour, r.minute), 16.sp)
                    Spacer(Modifier.width(12.dp))
                    Body(r.title, Modifier.weight(1f))
                    NeonSwitch(r.enabled) { on -> app.store.upsertReminder(r.copy(enabled = on)) }
                    Text("  ✕", color = c.muted, modifier = Modifier.clickable { app.store.deleteReminder(r.id) }.padding(4.dp))
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        NeonCard(Modifier.fillMaxWidth()) {
            Label("Neue Erinnerung")
            Spacer(Modifier.height(8.dp))
            NeonField(title, { title = it }, "Text, z. B. „Wasser trinken“")
            Spacer(Modifier.height(8.dp))
            NeonField(time, { time = it }, "Uhrzeit (HH:MM)")
            Spacer(Modifier.height(10.dp))
            val parsed = Regex("""^(\d{1,2}):(\d{2})$""").find(time.trim())?.let { m ->
                val h = m.groupValues[1].toInt(); val mi = m.groupValues[2].toInt()
                if (h in 0..23 && mi in 0..59) h to mi else null
            }
            PrimaryButton("Hinzufügen", enabled = title.isNotBlank() && parsed != null) {
                app.store.upsertReminder(Reminder(newId(), title.trim(), parsed!!.first, parsed.second, true, now()))
                title = ""
            }
            Sub(if (app.isDesktop) "Die PC-App zeigt Erinnerungen als Windows-Benachrichtigung." else "Erinnerungen kommen als Benachrichtigung (Genauigkeit ca. ±15 Minuten, damit der Akku geschont wird).", Modifier.padding(top = 8.dp))
        }
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
fun AppearanceScreen(app: AppContainer) {
    val s by app.store.settings.collectAsState()
    Column {
        TopBar("Darstellung", onBack = { app.nav.back() })
        NeonCard(Modifier.fillMaxWidth()) {
            Label("Farbschema")
            Spacer(Modifier.height(8.dp))
            Segmented(listOf(ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.SYSTEM), s.theme,
                { when (it) { ThemeMode.LIGHT -> "Hell"; ThemeMode.DARK -> "Dunkel"; ThemeMode.SYSTEM -> "System" } },
                { t -> app.store.updateSettings { it.copy(theme = t) } })
        }
    }
}

@Composable
fun AboutScreen(app: AppContainer) {
    val s by app.store.settings.collectAsState()
    Column {
        TopBar("Über die App", onBack = { app.nav.back() })
        NeonCard(Modifier.fillMaxWidth()) {
            Body("NeonHealth 1.0.0", weight = FontWeight.SemiBold)
            Sub("Eigene Gesundheits-App mit Auswertungen, Tagebuch, Abgleich (WLAN/GitHub, AES-256) und VRChat OSC (Pulsoid-kompatibel).", Modifier.padding(top = 6.dp))
            Sub("Geräte-ID: ${s.deviceId.take(8)}… · ${if (app.isDesktop) "Windows" else "Android"}", Modifier.padding(top = 10.dp))
            Sub("Alle Daten liegen lokal auf deinen Geräten. Bei GitHub nur verschlüsselt.", Modifier.padding(top = 6.dp))
        }
    }
}
