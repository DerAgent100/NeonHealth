package de.neonhealth.ui.start

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.neonhealth.AppContainer
import de.neonhealth.Screen
import de.neonhealth.platform.BandStatus
import de.neonhealth.sync.*
import kotlinx.coroutines.launch

@Composable
fun ConnectionBar(app: AppContainer, tick: Long, settingsLink: Boolean = true) {
    val s by app.store.settings.collectAsState()
    val contact by app.connections.contact.collectAsState()
    val band by app.bandStatus.collectAsState()
    val detail by app.connections.bluetoothStatus.collectAsState()
    val scope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf(false) }
    val current = contact?.takeIf { tick - it.at < ConnectionManager.FRESH && s.route in listOf(Route.AUTO, it.route) }
    val connected = band == BandStatus.CONNECTED
    val direct = connected && current == null && s.route in listOf(Route.AUTO, Route.BLUETOOTH)
    val label = when {
        !app.isDesktop && detail.isNotBlank() -> detail
        current != null -> (if (current.band) "Band 8" else if (app.isDesktop) "Handy" else "PC") + " · ${current.route.label}"
        direct -> "Band 8 · Bluetooth"
        s.route == Route.BLUETOOTH && detail.isNotBlank() -> detail
        else -> "Offline · ${s.route.label}"
    }
    Box(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        Row(Modifier.fillMaxWidth().background(Color(0xff080d0c), RoundedCornerShape(12.dp))
            .clickable { expanded = true }.heightIn(min = 46.dp).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("●", color = if (current != null || direct) Color(0xff53f7a3) else Color(0xffb7bdbc))
            Text(label, color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 10.dp))
            Text(if (s.route == Route.AUTO) "Auto ▾" else "Auswahl ▾", fontFamily = FontFamily.Monospace,
                color = Color(0xff80ebbb), fontSize = 13.sp)
        }
        DropdownMenu(expanded, { expanded = false }) {
            Route.entries.forEach { route ->
                DropdownMenuItem(text = { Text((if (s.route == route) "✓  " else "    ") + route.label) }, onClick = {
                    expanded = false
                    if (route == Route.BLUETOOTH && !app.isDesktop) app.hooks.handoffToPC(false)
                    app.connections.bluetoothStatus.value = ""
                    app.connections.releaseConfirmed = 0
                    if (route != Route.BLUETOOTH || !app.isDesktop) app.connections.contact.value = null
                    app.store.updateSettings { it.copy(route = route) }
                    if (!app.isDesktop && route != Route.BLUETOOTH) scope.launch { app.sync.syncNow() }
                })
            }
            if (settingsLink) DropdownMenuItem(text = { Text("Verbindungen einrichten") },
                onClick = { expanded = false; app.nav.go(Screen.SettingsSync) })
        }
    }
}
