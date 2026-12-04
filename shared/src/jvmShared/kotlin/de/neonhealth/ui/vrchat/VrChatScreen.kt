package de.neonhealth.ui.vrchat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.neonhealth.AppContainer
import de.neonhealth.model.OscRoute
import de.neonhealth.osc.VrChatController
import de.neonhealth.ui.components.*
import de.neonhealth.ui.start.rememberTicker
import de.neonhealth.ui.theme.Neon
import de.neonhealth.ui.theme.NumFont
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** VRChat-Bereich im Stil "Chatbox-Designer". */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun VrChatScreen(app: AppContainer, wide: Boolean) {
    val c = Neon.c
    val s by app.store.settings.collectAsState()
    val status by app.vr.status.collectAsState()
    val live by app.live.collectAsState()
    val data by app.store.data.collectAsState()
    val tick = rememberTicker()
    val scope = rememberCoroutineScope()
    var template by remember { mutableStateOf(s.chatboxTemplate) }
    var host by remember { mutableStateOf(s.pcHost) }
    var searching by remember { mutableStateOf(false) }
    fun upd(block: (de.neonhealth.model.Settings) -> de.neonhealth.model.Settings) = app.store.updateSettings(block)

    Column {
        TopBar("VRChat", onBack = if (wide) null else ({ app.nav.back() })) {
            NeonSwitch(s.vrEnabled) { on -> upd { it.copy(vrEnabled = on) }; app.hooks.refreshLiveService() }
        }

        // Vorschau
        NeonCard(Modifier.fillMaxWidth()) {
            Label("So sehen es andere")
            Box(
                Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF1B1033), Color(0xFF0B2230))))
                    .padding(start = 18.dp, end = 18.dp, top = 24.dp, bottom = 18.dp),
            ) {
                Text("VORSCHAU", fontSize = 11.sp, color = Color(0xFFB9B9D6), modifier = Modifier.offset(y = (-16).dp))
                val preview = remember(template, live, data, tick / 2000) { app.vr.renderTemplate(template, live?.bpm ?: 96) }
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xEB14141E))
                        .border(1.dp, Color(0xFF333333), RoundedCornerShape(12.dp)).padding(12.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(preview, color = Color.White, fontSize = 15.sp, textAlign = TextAlign.Center, lineHeight = 21.sp) }
            }
            Spacer(Modifier.height(10.dp))
            NeonField(template, { template = it; upd { st -> st.copy(chatboxTemplate = it) } }, "Text-Vorlage", singleLine = false, minLines = 2)
            FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                VrChatController.VARIABLES.forEach { v ->
                    Box(Modifier.clip(RoundedCornerShape(6.dp)).border(1.dp, c.border, RoundedCornerShape(6.dp)).clickable {
                        template += v; upd { st -> st.copy(chatboxTemplate = template) }
                    }.padding(horizontal = 8.dp, vertical = 5.dp)) { Text(v, fontSize = 12.sp, fontFamily = NumFont, color = c.muted) }
                }
            }
            Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Body("Chatbox senden", Modifier.weight(1f))
                NeonSwitch(s.chatboxEnabled) { on -> upd { it.copy(chatboxEnabled = on) } }
            }
        }
        Spacer(Modifier.height(12.dp))

        // Intervall
        NeonCard(Modifier.fillMaxWidth()) {
            Row { Label("Aktualisieren alle", Modifier.weight(1f)); Num("${s.chatboxIntervalSec} s", 16.sp) }
            Slider(
                value = s.chatboxIntervalSec.toFloat(), onValueChange = { v -> upd { it.copy(chatboxIntervalSec = v.toInt()) } },
                valueRange = 2f..30f, steps = 27,
                colors = SliderDefaults.colors(thumbColor = c.text, activeTrackColor = c.accent, inactiveTrackColor = c.track, activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
            )
            Sub("VRChat erlaubt ca. alle 1,5 s eine Chatbox-Nachricht.")
        }
        Spacer(Modifier.height(12.dp))

        // Parameter
        NeonCard(Modifier.fillMaxWidth(), padding = 14.dp) {
            ParamRow("Avatar-Parameter (Pulsoid)", "HR (int) · isHRBeat (bool)", s.paramPulsoid) { on -> upd { it.copy(paramPulsoid = on) } }
            Divider()
            ParamRow("Schritte", "/avatar/parameters/Steps", s.paramSteps) { on -> upd { it.copy(paramSteps = on) } }
            Divider()
            ParamRow("Schlaf-Score", "/avatar/parameters/SleepScore", s.paramSleepScore) { on -> upd { it.copy(paramSleepScore = on) } }
            Divider()
            ParamRow("SpO₂", "/avatar/parameters/SpO2 · wenn verfügbar", s.paramSpo2) { on -> upd { it.copy(paramSpo2 = on) } }
            Divider()
            ParamRow("Stress", "/avatar/parameters/Stress · wenn verfügbar", s.paramStress) { on -> upd { it.copy(paramStress = on) } }
        }
        Spacer(Modifier.height(12.dp))

        // Senden über
        NeonCard(Modifier.fillMaxWidth()) {
            Label("Senden über")
            Spacer(Modifier.height(8.dp))
            if (app.isDesktop) {
                Sub("Die PC-App sendet an VRChat auf diesem PC (127.0.0.1:${s.oscPort}). Den Live-Puls bekommt sie vom Handy im WLAN – dort unter VRChat „PC-App“ wählen.")
            } else {
                Segmented(listOf(OscRoute.DIRECT, OscRoute.VIA_PC), s.oscRoute, { if (it == OscRoute.DIRECT) "Handy direkt" else "PC-App" }, { r -> upd { it.copy(oscRoute = r) } })
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NeonField(host, { host = it.trim(); upd { st -> st.copy(pcHost = host) } }, "IP-Adresse des PCs", Modifier.weight(1f), placeholder = "z. B. 192.168.178.24")
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.width(92.dp)) {
                        GhostButton(if (searching) "…" else "Suchen") {
                            searching = true
                            scope.launch {
                                val found = withContext(Dispatchers.IO) { runCatching { de.neonhealth.sync.LanClient.discover() }.getOrNull() }
                                if (found != null) { host = found; upd { it.copy(pcHost = found) } }
                                searching = false
                            }
                        }
                    }
                }
                Sub(if (s.oscRoute == OscRoute.DIRECT) "Das Handy sendet OSC direkt an VRChat auf dem PC (Port ${s.oscPort}). In VRChat muss OSC aktiviert sein."
                    else "Das Handy schickt nur den Puls an die PC-App. Die PC-App sendet Chatbox und Parameter – dort VRChat ebenfalls einschalten.", Modifier.padding(top = 8.dp))
            }
        }
        Spacer(Modifier.height(12.dp))

        // Status
        NeonCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Label("Status", Modifier.weight(1f))
                val ok = s.vrEnabled && tick - status.lastAt < 5_000
                StatusPill(if (!s.vrEnabled) "aus" else if (ok) "sendet" else "wartet", if (ok) c.accent else c.muted)
            }
            val fresh = live?.takeIf { tick - it.at < 10_000 }
            Sub("Live-Puls: ${fresh?.let { "${it.bpm} bpm (${it.source})" } ?: "keine Daten"}", Modifier.padding(top = 6.dp))
            if (status.target.isNotBlank()) Sub("Ziel: ${status.target}")
            if (status.lastSent.isNotBlank()) Sub("Zuletzt: ${status.lastSent}")
            if (status.error.isNotBlank()) Sub(status.error, color = c.bad)
        }
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun ParamRow(title: String, sub: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Body(title)
            Text(sub, fontSize = 12.sp, fontFamily = NumFont, color = Neon.c.muted)
        }
        NeonSwitch(on, onChange)
    }
}
