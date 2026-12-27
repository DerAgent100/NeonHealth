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
import de.neonhealth.platform.BandFace
import androidx.compose.foundation.Image
import de.neonhealth.ui.components.*
import de.neonhealth.ui.theme.Neon

@Composable
internal fun CoreHackerCard(app: AppContainer, modifier: Modifier, tick: Long) {
    var neon by remember { mutableStateOf(true) }
    key(neon) {
        FaceCard(app, modifier, tick, neon) { neon = !neon }
    }
}

@Composable
private fun FaceCard(app: AppContainer, modifier: Modifier, tick: Long, neon: Boolean, change: () -> Unit) {
    val face = if (neon) app.coreNeon else app.coreHacker
    val title = if (neon) "Core Neon ${BandFace.NEON_VERSION}" else "Core Hacker"
    val preview = remember(app) { if (neon) app.hooks.coreNeonPreview() else null }
    val transfer by remember(app) { app.hooks.watchfaceUpload }.collectAsState()
    val state by face.state.collectAsState()
    val deadline by face.pendingUntil.collectAsState()
    val report by face.reportedAt.collectAsState()
    val band by app.bandStatus.collectAsState()
    val infoFlow = remember(app) { app.hooks.bandInfo }
    val info by infoFlow.collectAsState()
    var expanded by remember { mutableStateOf(false) }
    val settings by app.store.settings.collectAsState()
    val pc = app.isDesktop && band != BandStatus.CONNECTED && settings.route != de.neonhealth.sync.Route.BLUETOOTH
    val waiting = deadline > tick
    val configured = settings.syncPassword.isNotBlank()
    val connected = band == BandStatus.CONNECTED
    var error by remember { mutableStateOf(false) }
    val status = when {
        pc && !configured -> "Abgleich in den Einstellungen einrichten"
        pc && waiting -> "Warte auf das Handy …"
        pc && deadline != 0L -> "Auftrag abgelaufen"
        pc && report == 0L -> "Warte auf den ersten Handy-Abgleich"
        pc -> "Letzter Abgleich · ${state.label}"
        app.isDesktop && !connected -> "Bluetooth · ${info.detail.ifBlank { band.text }}"
        info.state == "ERROR" -> "Anmeldung fehlgeschlagen. Zum erneuten Koppeln am Band bestätigen."
        info.state == "AUTHENTICATING" && info.detail == "Erstkopplung" -> "Bitte Kopplung am Band bestätigen"
        !connected -> "Huawei Band 8 · ${band.text}"
        transfer.running -> "${transfer.message} · ${transfer.progress} %"
        else -> state.label
    }
    @Composable
    fun Dial(mod: Modifier, demo: Boolean = false) {
        if (neon && preview != null) Image(preview, "Core Neon · Vorschau", mod.aspectRatio(506f / 960f))
        else if (!neon) CoreHackerDial(app, tick, mod, demo)
    }
    if (expanded) Dialog(onDismissRequest = { expanded = false }) {
        var demo by remember { mutableStateOf(false) }
        NeonCard(Modifier.widthIn(max = 370.dp)) {
            Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                Label("$title · " + if (neon || demo) "Beispieldaten" else "Meine Daten")
                Dial(Modifier.width(196.dp).padding(vertical = 8.dp), demo)
                if (neon) Sub("Band 8 · 194 × 368 · Version ${BandFace.NEON_VERSION}") else {
                    Sub("Huawei-ID ${BandFace.HACKER} · Version 2.1.1 · 0,33 MB")
                    Sub("App-Nachbildung · Puls aus der letzten Messung. Fehlende Werte erscheinen als Strich.")
                    GhostButton(if (demo) "Meine Daten anzeigen" else "Beispiel wie im Store") { demo = !demo }
                }
                PrimaryButton("Schließen") { expanded = false }
            }
        }
    }
    NeonCard(modifier) {
        Label("Zifferblatt · Band 8")
        Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Dial(Modifier.width(80.dp).clickable { expanded = true })
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(title, color = Neon.c.text, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text("Ansicht vergrößern ↗", color = Neon.c.accent, modifier = Modifier.clickable { expanded = true }.padding(vertical = 6.dp))
                Sub(status, Modifier.padding(top = 6.dp))
            }
        }
        if (pc) {
            PrimaryButton(if (waiting) "Auftrag zurücknehmen" else if (neon) "Über Handy installieren oder aktivieren" else "Über Handy aktivieren",
                Modifier.fillMaxWidth(), enabled = configured || waiting) {
                app.coreHacker.pendingUntil.value = 0
                app.coreNeon.pendingUntil.value = 0
                face.pendingUntil.value = if (waiting) 0 else tick + BandFace.TIMEOUT
            }
            Sub(if (neon) "Handy-App binnen zwei Minuten öffnen. Fehlt Core Neon, wird es installiert."
                else "Der Auftrag gilt zwei Minuten. Das Zifferblatt muss installiert sein.")
        } else {
            if (!app.isDesktop && (info.state == "ERROR" || info.state == "RECONNECTING")) {
                PrimaryButton("Band erneut koppeln", Modifier.fillMaxWidth()) { app.hooks.pairBandAgain() }
            }
            val install = neon && state == BandFace.State.MISSING
            val switch = state == BandFace.State.INSTALLED
            val action = when {
                install -> "Core Neon installieren"
                switch -> "$title aktivieren"
                else -> "Bandstatus prüfen"
            }
            PrimaryButton(action, Modifier.fillMaxWidth(),
                enabled = connected && !transfer.running && state != BandFace.State.SWITCHING) {
                when {
                    neon && (install || switch) -> app.hooks.useCoreNeon()
                    switch -> app.hooks.activateCoreHacker()
                    else -> app.hooks.refreshWatchfaces()
                }
            }
            if (!transfer.running && transfer.message.isNotBlank() && transfer.progress != 100) Sub(transfer.message)
            if (!app.isDesktop) GhostButton("Huawei Health öffnen", Modifier.fillMaxWidth()) {
                error = !app.hooks.openHuaweiHealth()
            }
            if (error) Sub("Huawei Health nicht verfügbar oder Übertragung läuft.")
        }
        GhostButton(if (neon) "Core Hacker ansehen" else "Core Neon ansehen", Modifier.fillMaxWidth(), onClick = change)
    }
}
