package de.neonhealth.ui.start

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.neonhealth.AppContainer
import de.neonhealth.Screen
import de.neonhealth.data.now
import de.neonhealth.domain.Analytics
import de.neonhealth.domain.Metric
import de.neonhealth.model.EntryType
import de.neonhealth.model.GoalMetric
import de.neonhealth.model.HrPoint
import de.neonhealth.platform.LiveHr
import de.neonhealth.platform.BandStatus
import de.neonhealth.ui.components.*
import de.neonhealth.ui.theme.Neon
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.Instant
import java.time.ZoneId
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

val GermanDate: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMAN)
val MOODS = listOf("😣", "😕", "😐", "🙂", "😄")

/** Liefert alle [periodMs] die aktuelle Zeit, damit "live"-Anzeigen veralten können. */
@Composable
fun rememberTicker(periodMs: Long = 1_000): Long {
    val t by produceState(now()) { while (true) { delay(periodMs); value = now() } }
    return t
}

/** Kacheln in Zeilen anordnen; jede Kachel belegt [span] Spalten. */
@Composable
fun TileGrid(columns: Int, tiles: List<Pair<Int, @Composable (Modifier) -> Unit>>) {
    val rows = mutableListOf<MutableList<Pair<Int, @Composable (Modifier) -> Unit>>>()
    var cur = mutableListOf<Pair<Int, @Composable (Modifier) -> Unit>>(); var used = 0
    tiles.forEach { t ->
        val span = t.first.coerceAtMost(columns)
        if (used + span > columns) { rows += cur; cur = mutableListOf(); used = 0 }
        cur += span to t.second; used += span
    }
    if (cur.isNotEmpty()) rows += cur
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { (span, content) -> content(Modifier.weight(span.toFloat()).fillMaxHeight()) }
                val rest = columns - row.sumOf { it.first }
                if (rest > 0) Spacer(Modifier.weight(rest.toFloat()))
            }
        }
    }
}

fun LiveHr.freshAt(tick: Long) = tick - at in 0L until 10_000 && source != "Band (automatische Messung)"

fun displayedPulse(fresh: LiveHr?, samples: List<HrPoint>): HrPoint? =
    fresh?.let { HrPoint(it.at, it.bpm) } ?: samples.maxByOrNull { it.t }

@Composable
fun StartScreen(app: AppContainer, columns: Int) {
    val c = Neon.c
    val data by app.store.data.collectAsState()
    val settings by app.store.settings.collectAsState()
    val live by app.live.collectAsState()
    val history by app.liveHistory.collectAsState()
    val band by app.bandStatus.collectAsState()
    val vr by app.vr.status.collectAsState()
    val sync by app.sync.state.collectAsState()
    val tick = rememberTicker()
    val scope = rememberCoroutineScope()
    val a = remember(data) { Analytics(data) }
    val today = LocalDate.now()
    val d = a.day(today)
    val fresh = live?.takeIf { it.freshAt(tick) }
    val pulse = remember(fresh, d) { displayedPulse(fresh, d?.hrSamples.orEmpty()) }
    val storedTime = remember(pulse, fresh) {
        if (fresh == null && pulse != null) Instant.ofEpochMilli(pulse.t).atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("HH:mm")) else null
    }

    Column {
        // Kopf
        Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Sub(today.format(GermanDate))
                val h = LocalTime.now().hour
                Text(when { h < 11 -> "Guten Morgen"; h < 18 -> "Hallo"; else -> "Guten Abend" }, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = c.text)
            }
            RoundIcon(if (sync.running) "…" else "⟳") { scope.launch { app.sync.syncNow() } }
            if (!app.isDesktop) {
                Spacer(Modifier.width(8.dp))
                RoundIcon("⚙") { app.nav.go(Screen.Settings) }
            }
        }
        ConnectionBar(app, tick)
        if (sync.message.isNotBlank() && !sync.running) Sub(sync.message, Modifier.padding(bottom = 10.dp))

        val tiles = mutableListOf<Pair<Int, @Composable (Modifier) -> Unit>>()

        // Live-Puls
        tiles += 2 to { m ->
            NeonCard(m.then(if (c.dark) Modifier.shadow(12.dp, CardShape, ambientColor = c.accent2, spotColor = c.accent2) else Modifier),
                onClick = { app.nav.go(Screen.Detail(Metric.HEART)) }, borderColor = if (c.dark) c.accent2.copy(alpha = 0.6f) else null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Label(if (storedTime == null) "Live-Puls" else "Letzter Puls", Modifier.weight(1f))
                    when {
                        vr.active && tick - vr.lastAt < 5_000 -> StatusPill("OSC aktiv")
                        band == BandStatus.CONNECTED -> StatusPill("Band verbunden", c.good)
                        fresh != null -> StatusPill(if (app.isDesktop) "vom Handy" else "live", c.good)
                        else -> StatusPill(band.text, c.muted)
                    }
                }
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.Bottom) {
                    Text("♥︎ ", color = c.accent2, fontSize = 22.sp, modifier = Modifier.padding(bottom = 8.dp))
                    Num(pulse?.bpm?.toString() ?: "–", 52.sp)
                    Text(" bpm", fontSize = 13.sp, color = c.muted, modifier = Modifier.padding(bottom = 10.dp))
                }
                if (storedTime != null) Sub("Gespeicherter Wert · $storedTime Uhr")
                val line = if (history.size >= 3) history.map { it.bpm.toFloat() } else d?.hrSamples?.map { it.bpm.toFloat() } ?: emptyList()
                Sparkline(line, c.accent2)
                val parts = listOfNotNull(
                    settings.bandName.ifBlank { null }?.let { if (band == BandStatus.CONNECTED) "$it verbunden" else it },
                    d?.restingHr?.let { "Ruhepuls $it" },
                    d?.maxHr?.let { "Max heute $it" },
                )
                Sub(parts.joinToString(" · ").ifBlank { if (app.isDesktop) "Puls vom Band oder Handy" else "Band in den Einstellungen verbinden" }, Modifier.padding(top = 6.dp))
            }
        }

        tiles += 2 to { m -> CoreHackerCard(app, m, tick) }

        // Schritte
        tiles += 1 to { m ->
            val goal = a.goal(GoalMetric.STEPS) ?: 10_000.0
            val steps = d?.steps?.toDouble() ?: 0.0
            NeonCard(m, onClick = { app.nav.go(Screen.Detail(Metric.STEPS)) }) {
                Label("Schritte")
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Ring((steps / goal).toFloat(), 60.dp)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Num(Analytics.fmtInt(steps), 22.sp)
                        Sub("von ${Analytics.fmtInt(goal)}")
                    }
                }
            }
        }

        // Schlaf
        tiles += 1 to { m ->
            NeonCard(m, onClick = { app.nav.go(Screen.Detail(Metric.SLEEP)) }) {
                Label("Schlaf")
                val min = d?.sleepMin ?: 0
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.Bottom) {
                    if (min > 0) { Num("${min / 60}", 22.sp); UnitText("h "); Num("%02d".format(min % 60), 22.sp); UnitText("min") }
                    else Num("–", 22.sp)
                }
                Spacer(Modifier.height(10.dp))
                SleepBar(d?.sleepStages ?: emptyList())
                val sc = a.sleepScore(d)
                Sub(sc?.let { "Score $it · ${a.scoreLabel(it)}" } ?: "Noch keine Daten", Modifier.padding(top = 6.dp))
            }
        }

        // Vitalwerte
        tiles += 1 to { m ->
            NeonCard(m, onClick = { app.nav.go(Screen.Detail(Metric.HEART)) }) {
                Label("Vitalwerte")
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column { Num(d?.stress?.toString() ?: "–", 22.sp); Sub("Stress") }
                    Column { Row(verticalAlignment = Alignment.Bottom) { Num(d?.spo2?.let { "%.0f".format(it) } ?: "–", 22.sp); UnitText("%") }; Sub("SpO₂") }
                }
                Sub(d?.hrv?.let { "HRV ${"%.0f".format(it)} ms" } ?: "HRV –", Modifier.padding(top = 4.dp))
            }
        }

        // Training
        tiles += 1 to { m ->
            val w = a.latestWorkout()
            NeonCard(m, onClick = { app.nav.go(Screen.Detail(Metric.TRAINING)) }) {
                Label("Training")
                if (w == null) { Num("–", 22.sp); Sub("Noch kein Training") } else {
                    val mins = ((w.end - w.start) / 60_000).toInt()
                    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.Bottom) {
                        if (w.distanceM != null && w.distanceM > 100) { Num(Analytics.fmtDec(w.distanceM / 1000), 22.sp); UnitText("km") }
                        else { Num("$mins", 22.sp); UnitText("min") }
                    }
                    val wd = Analytics.dateOf(w.start)
                    val whenTxt = when (wd) { today -> "heute"; today.minusDays(1) -> "gestern"; else -> wd.format(DateTimeFormatter.ofPattern("d.M.")) }
                    Sub(listOfNotNull(w.type, "$mins min", w.avgHr?.let { "Ø $it bpm" }, whenTxt).joinToString(" · "), Modifier.padding(top = 4.dp))
                }
            }
        }

        // Gewicht
        tiles += 1 to { m ->
            val w = a.latestWeight()
            NeonCard(m, onClick = { app.nav.go(Screen.Detail(Metric.WEIGHT)) }) {
                Label("Gewicht")
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.Bottom) {
                    Num(w?.value?.let { Analytics.fmtDec(it) } ?: "–", 22.sp); UnitText("kg")
                }
                val prev = w?.let { a.previousWeight(it.time) }
                if (w?.value != null && prev?.value != null) {
                    val diff = w.value - prev.value
                    Sub("${if (diff <= 0) "▼" else "▲"} ${Analytics.fmtDec(kotlin.math.abs(diff))} kg zur Vorwoche", color = if (diff <= 0) c.good else c.warn)
                } else Sub("Tippe + zum Eintragen")
            }
        }

        // Wasser
        tiles += 1 to { m ->
            val goal = a.goal(GoalMetric.WATER_ML) ?: 2500.0
            val ml = a.waterMl(today)
            NeonCard(m, onClick = { app.nav.go(Screen.Detail(Metric.WATER)) }) {
                Label("Wasser")
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.Bottom) {
                    Num(Analytics.fmtDec(ml / 1000, 2), 22.sp); UnitText("/ ${Analytics.fmtDec(goal / 1000, 1)} L")
                }
                val total = (goal / 250).toInt().coerceIn(4, 14)
                val full = (ml / 250).toInt()
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(total) { i ->
                        Box(Modifier.size(width = 10.dp, height = 14.dp).clip(RoundedCornerShape(2.dp, 2.dp, 4.dp, 4.dp))
                            .border(2.dp, c.water, RoundedCornerShape(2.dp, 2.dp, 4.dp, 4.dp))
                            .background(if (i < full) c.water else androidx.compose.ui.graphics.Color.Transparent))
                    }
                }
            }
        }

        // Stimmung
        tiles += 1 to { m ->
            val moodEntry = a.entriesOn(today, EntryType.MOOD).lastOrNull()
            NeonCard(m, onClick = { app.nav.go(Screen.Timeline) }) {
                Label("Stimmung")
                Text(moodEntry?.value?.let { MOODS[(it.toInt() - 1).coerceIn(0, 4)] } ?: "·", fontSize = 26.sp, modifier = Modifier.padding(top = 4.dp))
                Sub(moodEntry?.text?.takeIf { it.isNotBlank() }?.let { "„$it“" } ?: if (moodEntry == null) "Tagebuch öffnen" else "", maxLines2 = true)
            }
        }

        // Ziele
        tiles += 1 to { m ->
            val goals = a.goalsToday(today)
            val reached = goals.count { it.reached }
            NeonCard(m, onClick = { app.nav.go(Screen.SettingsGoals) }) {
                Label("Ziele heute")
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.Bottom) { Num("$reached", 22.sp); UnitText("/ ${goals.size}") }
                Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(c.track)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(if (goals.isEmpty()) 0f else reached / goals.size.toFloat()).clip(RoundedCornerShape(3.dp)).background(c.accent))
                }
                val next = goals.firstOrNull { !it.reached }
                Sub(next?.let { "Nächstes: ${it.goal.metric.title}" } ?: if (goals.isEmpty()) "Keine Ziele" else "Alles geschafft 🎉", Modifier.padding(top = 6.dp))
            }
        }

        // PC: Schlaf der letzten 14 Nächte
        if (columns >= 4) {
            tiles += 4 to { m ->
                val dates = (13 downTo 0).map { today.minusDays(it.toLong()) }
                NeonCard(m, onClick = { app.nav.go(Screen.Detail(Metric.SLEEP)) }) {
                    Row { Label("Schlaf · letzte 14 Nächte", Modifier.weight(1f)); Sub(a.average(Metric.SLEEP, dates.first(), today)?.let { "Ø ${Analytics.fmtHm(it)} h" } ?: "") }
                    BarChart(dates.map { listOf(((a.value(Metric.SLEEP, it) ?: 0.0) / 60).toFloat()) }, listOf(c.deep),
                        Modifier.fillMaxWidth().height(90.dp).padding(top = 8.dp), highlightLast = true, highlightColor = c.accent)
                }
            }
        }

        // VRChat
        tiles += columns.coerceAtMost(4) to { m ->
            NeonCard(m, onClick = { app.nav.go(Screen.VrChat) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Label("VRChat OSC")
                        Sub(
                            when {
                                !settings.vrEnabled -> "Aus · tippen zum Einrichten"
                                app.isDesktop -> "Sendet an VRChat (127.0.0.1:${settings.oscPort})"
                                settings.oscRoute == de.neonhealth.model.OscRoute.VIA_PC -> "Sendet über PC-App" + if (settings.chatboxEnabled) " · Chatbox an" else ""
                                else -> "Sendet direkt an ${settings.pcHost.ifBlank { "?" }}" + if (settings.chatboxEnabled) " · Chatbox an" else ""
                            }, Modifier.padding(top = 4.dp),
                        )
                    }
                    if (settings.vrEnabled) StatusPill(if (tick - vr.lastAt < 5_000) "Verbunden" else "wartet", if (tick - vr.lastAt < 5_000) c.accent else c.muted)
                }
                if (vr.lastSent.isNotBlank()) Sub("Zuletzt gesendet: ${vr.lastSent}", Modifier.padding(top = 6.dp))
                if (vr.error.isNotBlank()) Sub(vr.error, Modifier.padding(top = 4.dp), color = c.bad)
            }
        }

        TileGrid(columns, tiles)
        Spacer(Modifier.height(90.dp))
    }
}

@Composable
private fun Sub(text: String, modifier: Modifier = Modifier, maxLines2: Boolean) {
    Text(text, modifier = modifier, fontSize = 12.sp, color = Neon.c.muted, maxLines = if (maxLines2) 2 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis)
}

@Composable
fun RoundIcon(icon: String, onClick: () -> Unit) {
    val c = Neon.c
    Box(Modifier.size(38.dp).clip(CircleShape).background(c.card).border(1.dp, c.border, CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center) { Text(icon, color = c.text, fontSize = 17.sp) }
}
