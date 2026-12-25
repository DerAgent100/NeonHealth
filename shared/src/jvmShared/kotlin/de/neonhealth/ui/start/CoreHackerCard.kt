package de.neonhealth.ui.start

import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.ui.window.Dialog
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.neonhealth.AppContainer
import de.neonhealth.platform.BandStatus
import de.neonhealth.platform.CoreHacker
import de.neonhealth.ui.components.*
import de.neonhealth.ui.theme.Neon

@Composable
internal fun CoreHackerCard(app: AppContainer, modifier: Modifier, tick: Long) {
    val face = app.coreHacker
    val state by face.state.collectAsState()
    val deadline by face.pendingUntil.collectAsState()
    val report by face.reportedAt.collectAsState()
    val band by app.bandStatus.collectAsState()
    val infoFlow = remember(app) { app.hooks.bandInfo }
    val info by infoFlow.collectAsState()
    var expanded by remember { mutableStateOf(false) }
    val settings by app.store.settings.collectAsState()
    val pc = app.isDesktop
    val waiting = deadline > tick
    val configured = settings.syncPassword.isNotBlank()
    val connected = band == BandStatus.CONNECTED
    var error by remember { mutableStateOf(false) }
    val status = when {
        pc && !configured -> "WLAN-Abgleich in den Einstellungen einrichten"
        pc && waiting -> "Am Handy jetzt ⟳ antippen"
        pc && deadline != 0L -> "Auftrag abgelaufen"
        pc && report == 0L -> "Warte auf den ersten Handy-Abgleich"
        pc -> "Letzter Abgleich · ${state.label}"
        info.state == "ERROR" -> "Band-Anmeldung fehlgeschlagen · In Huawei Health prüfen"
        !connected -> "Huawei Band 8 · ${band.text}"
        else -> state.label
    }
    if (expanded) Dialog(onDismissRequest = { expanded = false }) {
        var demo by remember { mutableStateOf(false) }
        NeonCard(Modifier.widthIn(max = 370.dp)) {
            Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                Label("Core Hacker · " + if (demo) "Beispieldaten" else "Meine Daten")
                CoreHackerDial(app, tick, Modifier.width(196.dp).padding(vertical = 8.dp), demo)
                Sub("Huawei-ID ${CoreHacker.ID} · Version 2.1.1 · 0,33 MB")
                Sub("App-Nachbildung · Puls aus der letzten Messung. Fehlende Werte erscheinen als Strich.")
                GhostButton(if (demo) "Meine Daten anzeigen" else "Beispiel wie im Store") { demo = !demo }
                PrimaryButton("Schließen") { expanded = false }
            }
        }
    }
    NeonCard(modifier) {
        Label("Zifferblatt · Band 8")
        Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            CoreHackerDial(app, tick, Modifier.width(80.dp).clickable { expanded = true })
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text("Core Hacker", color = Neon.c.text, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text("Ansicht vergrößern ↗", color = Neon.c.accent, modifier = Modifier.clickable { expanded = true }.padding(vertical = 6.dp))
                Sub(status, Modifier.padding(top = 6.dp))
            }
        }
        if (pc) {
            PrimaryButton(if (waiting) "Auftrag zurücknehmen" else "Über Handy aktivieren",
                Modifier.fillMaxWidth(), enabled = configured || waiting) {
                face.pendingUntil.value = if (waiting) 0 else tick + CoreHacker.TIMEOUT
            }
            Sub("Der Auftrag gilt zwei Minuten. Das Zifferblatt muss installiert sein.")
        } else {
            val switch = state == CoreHacker.State.INSTALLED
            PrimaryButton(if (switch) "Core Hacker aktivieren" else "Bandstatus prüfen",
                Modifier.fillMaxWidth(), enabled = connected && state != CoreHacker.State.SWITCHING) {
                if (switch) app.hooks.activateCoreHacker() else app.hooks.refreshWatchfaces()
            }
            GhostButton("Huawei Health öffnen", Modifier.fillMaxWidth()) {
                error = !app.hooks.openHuaweiHealth()
            }
            if (error) Sub("Huawei Health nicht verfügbar oder Übertragung läuft.")
        }
    }
}
