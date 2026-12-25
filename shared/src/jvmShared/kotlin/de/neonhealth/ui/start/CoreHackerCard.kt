package de.neonhealth.ui.start

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
        !connected -> "Huawei Band 8 · ${band.text}"
        else -> state.label
    }
    NeonCard(modifier) {
        Label("Zifferblatt · Band 8")
        Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            val shape = RoundedCornerShape(14.dp)
            val cyan = Color(0xFF39E4F6)
            Column(Modifier.width(75.dp).background(Color(0xFF051122), shape)
                .border(1.dp, cyan, shape).padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text("☀ 24°   FR", color = cyan, fontSize = 10.sp)
                Text("10:08", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 21.sp)
                Text("▰▰▰▱▱", color = cyan, fontSize = 11.sp)
                Text("♥ 97", color = Color(0xFFFF7199), fontSize = 12.sp)
                Text("80%   3,66", color = cyan, fontSize = 10.sp)
            }
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text("Core Hacker", color = Neon.c.text, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Sub("Stilvorschau · Beispieldaten")
                Sub(status, Modifier.padding(top = 6.dp))
            }
        }
        if (pc) {
            PrimaryButton(if (waiting) "Auftrag zurücknehmen" else "Über Handy aktivieren",
                Modifier.fillMaxWidth(), enabled = configured || waiting) {
                face.pendingUntil.value = if (waiting) 0 else tick + CoreHacker.TIMEOUT
            }
            Sub("Für zwei Minuten vorgemerkt. Nur für bereits installierte Zifferblätter.")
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
