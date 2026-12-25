package de.neonhealth.desktop

import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import de.neonhealth.App
import de.neonhealth.AppContainer
import de.neonhealth.data.now
import de.neonhealth.ui.start.displayedPulse
import de.neonhealth.ui.start.freshAt
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Neon-Herz als Symbol für Fenster und Infobereich. */
object HeartIcon : Painter() {
    override val intrinsicSize = Size(64f, 64f)
    override fun DrawScope.onDraw() {
        val w = size.width; val h = size.height
        drawRoundRect(Color(0xFF07070D), cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.22f))
        val p = Path().apply {
            moveTo(w * 0.5f, h * 0.80f)
            cubicTo(w * 0.10f, h * 0.55f, w * 0.12f, h * 0.20f, w * 0.34f, h * 0.22f)
            cubicTo(w * 0.44f, h * 0.23f, w * 0.49f, h * 0.30f, w * 0.5f, h * 0.36f)
            cubicTo(w * 0.51f, h * 0.30f, w * 0.56f, h * 0.23f, w * 0.66f, h * 0.22f)
            cubicTo(w * 0.88f, h * 0.20f, w * 0.90f, h * 0.55f, w * 0.5f, h * 0.80f)
            close()
        }
        drawPath(p, Color(0xFFF472B6))
        drawLine(Color(0xFF22D3EE), Offset(w * 0.18f, h * 0.50f), Offset(w * 0.40f, h * 0.50f), strokeWidth = w * 0.06f)
        drawLine(Color(0xFF22D3EE), Offset(w * 0.40f, h * 0.50f), Offset(w * 0.47f, h * 0.38f), strokeWidth = w * 0.06f)
        drawLine(Color(0xFF22D3EE), Offset(w * 0.47f, h * 0.38f), Offset(w * 0.55f, h * 0.62f), strokeWidth = w * 0.06f)
        drawLine(Color(0xFF22D3EE), Offset(w * 0.55f, h * 0.62f), Offset(w * 0.62f, h * 0.50f), strokeWidth = w * 0.06f)
        drawLine(Color(0xFF22D3EE), Offset(w * 0.62f, h * 0.50f), Offset(w * 0.82f, h * 0.50f), strokeWidth = w * 0.06f)
    }
}

fun main(args: Array<String>) {
    val hooks = DesktopHooks()
    val app = AppContainer(DesktopHooks.dataDir(), hooks)
    AppContainer.instance = app
    val lan = LanServer(app)
    lan.start()
    app.sync.startPeriodic(app.scope)
    app.scope.launch {
        while (true) { runCatching { app.checkReminders() }; delay(60_000) }
    }
    val startMinimized = args.contains("--minimized")

    application {
        var visible by remember { mutableStateOf(!startMinimized) }
        val trayState = rememberTrayState()
        val settings by app.store.settings.collectAsState()
        val live by app.live.collectAsState()
        val vr by app.vr.status.collectAsState()
        var tick by remember { mutableStateOf(now()) }
        LaunchedEffect(Unit) { while (true) { delay(2_000); tick = now() } }
        LaunchedEffect(Unit) {
            hooks.notifier = { title, text -> trayState.sendNotification(Notification(title, text, Notification.Type.Info)) }
        }

        val data by app.store.data.collectAsState()
        val today = LocalDate.now().toString()
        val samples = remember(data, today) { data.healthDays.lastOrNull { it.date == today }?.hrSamples.orEmpty() }
        val fresh = live?.takeIf { it.freshAt(tick) }
        val pulse = remember(fresh, samples) { displayedPulse(fresh, samples) }
        val clock = remember { DateTimeFormatter.ofPattern("HH:mm") }
        val headline = buildString {
            append(pulse?.let { "♥ ${it.bpm} bpm" } ?: "♥ –")
            if (pulse != null && fresh == null) {
                append(" · zuletzt ")
                append(clock.format(Instant.ofEpochMilli(pulse.t).atZone(ZoneId.systemDefault())))
            }
            if (settings.vrEnabled) append(if (tick - vr.lastAt < 5_000) " · OSC aktiv" else " · OSC wartet")
        }

        Tray(
            icon = HeartIcon,
            state = trayState,
            tooltip = "NeonHealth – $headline",
            onAction = { visible = true },
            menu = {
                Item(headline, enabled = false, onClick = {})
                Separator()
                Item("Fenster öffnen", onClick = { visible = true })
                Item(if (settings.vrEnabled) "VRChat-Senden stoppen" else "VRChat-Senden starten", onClick = {
                    app.store.updateSettings { it.copy(vrEnabled = !it.vrEnabled) }
                })
                Item("Jetzt synchronisieren", onClick = { app.scope.launch { app.sync.syncNow() } })
                Separator()
                CheckboxItem("Mit Windows starten", checked = settings.autostart, onCheckedChange = { on ->
                    val err = hooks.setAutostart(on)
                    if (err == null) app.store.updateSettings { it.copy(autostart = on) }
                    else trayState.sendNotification(Notification("NeonHealth", err, Notification.Type.Warning))
                })
                Item("Beenden", onClick = { lan.stop(); exitApplication() })
            },
        )

        Window(
            onCloseRequest = { visible = false },
            visible = visible,
            title = "NeonHealth",
            icon = HeartIcon,
            state = rememberWindowState(size = DpSize(1240.dp, 820.dp)),
        ) {
            App(app)
        }
    }
}
