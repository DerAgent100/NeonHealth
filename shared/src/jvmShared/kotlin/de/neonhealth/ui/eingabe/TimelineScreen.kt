package de.neonhealth.ui.eingabe

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.neonhealth.AppContainer
import de.neonhealth.Screen
import de.neonhealth.data.newId
import de.neonhealth.data.now
import de.neonhealth.data.startMillis
import de.neonhealth.domain.Analytics
import de.neonhealth.model.Entry
import de.neonhealth.model.EntryType
import de.neonhealth.ui.components.*
import de.neonhealth.ui.start.MOODS
import de.neonhealth.ui.theme.Neon
import de.neonhealth.ui.theme.NumFont
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private data class TimelineItem(val time: Long, val icon: String, val title: String, val sub: String?, val value: String?, val auto: Boolean, val entryId: String?, val color: Color?)

/**
 * Freitext in Einträge umwandeln, z. B. "0,5 L Wasser", "300 ml", "78,4 kg", "2 Kaffee".
 * Was nicht erkannt wird, wird als Notiz gespeichert.
 */
fun parseQuickText(text: String): List<Pair<EntryType, Pair<Double?, String?>>> {
    val out = mutableListOf<Pair<EntryType, Pair<Double?, String?>>>()
    val t = text.lowercase()
    Regex("""(\d+(?:[.,]\d+)?)\s*(l|liter|ml)\b""").find(t)?.let { m ->
        val v = m.groupValues[1].replace(',', '.').toDouble()
        out += EntryType.WATER to ((if (m.groupValues[2] == "ml") v else v * 1000) to null)
    }
    Regex("""(\d+(?:[.,]\d+)?)\s*kg\b""").find(t)?.let { m ->
        out += EntryType.WEIGHT to (m.groupValues[1].replace(',', '.').toDouble() to null)
    }
    if (out.isEmpty()) out += EntryType.NOTE to (null to text.trim())
    return out
}

/** Tag als Zeitstrahl mit Ein-Tipp-Leiste. */
@Composable
fun TimelineScreen(app: AppContainer, wide: Boolean) {
    val c = Neon.c
    val data by app.store.data.collectAsState()
    var date by remember { mutableStateOf(LocalDate.now()) }
    var undo by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    var input by remember { mutableStateOf("") }
    var sheet by remember { mutableStateOf<QuickKind?>(null) }
    val a = Analytics(data)

    LaunchedEffect(undo) { if (undo != null) { delay(5_000); undo = null } }

    fun stamp(): Long = if (date == LocalDate.now()) now() else date.startMillis() + 20 * 3_600_000L
    fun add(type: EntryType, value: Double?, text: String?, label: String) {
        val e = Entry(newId(), type, stamp(), value, text, updatedAt = now())
        app.store.upsertEntry(e)
        undo = label to { app.store.deleteEntry(e.id) }
    }
    fun tag(t: String) {
        val had = t in app.store.tagsFor(date)
        app.store.toggleTag(date, t)
        undo = (if (had) "$t entfernt" else "$t markiert") to { app.store.toggleTag(date, t) }
    }

    Column {
        TopBar(if (date == LocalDate.now()) "Heute" else date.format(DateTimeFormatter.ofPattern("EE, d. MMM", Locale.GERMAN)), onBack = if (wide) null else ({ app.nav.back() })) {
            Text("‹", color = c.text, fontSize = 22.sp, modifier = Modifier.clickable { date = date.minusDays(1) }.padding(8.dp))
            Text("›", color = if (date < LocalDate.now()) c.text else c.track, fontSize = 22.sp,
                modifier = Modifier.clickable(enabled = date < LocalDate.now()) { date = date.plusDays(1) }.padding(8.dp))
        }

        // Ein-Tipp-Leiste
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val hour = LocalTime.now().hour
            QuickChip("💧 +250 ml", hot = true) { add(EntryType.WATER, 250.0, null, "💧 250 ml eingetragen") }
            QuickChip("☕ Kaffee") { tag(if (hour >= 16) "☕ Kaffee nach 16 Uhr" else "☕ Kaffee") }
            QuickChip("⚖️ Gewicht") { sheet = QuickKind.WEIGHT }
            QuickChip("🙂 Stimmung") { sheet = QuickKind.MOOD }
            QuickChip("🍽️ Essen") { sheet = QuickKind.MEAL }
            QuickChip("🎮 VR-Session") { tag(if (hour >= 23 || hour < 4) "🎮 VR nach 23 Uhr" else "🎮 VR") }
            QuickChip("🏃 Training") { tag("🏃 Training") }
            QuickChip("📖 Tageseintrag") { app.nav.go(Screen.DayEntry) }
        }

        undo?.let { (label, action) ->
            Row(
                Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(10.dp)).background(c.card2)
                    .border(1.dp, c.accent, RoundedCornerShape(10.dp)).padding(horizontal = 14.dp, vertical = 11.dp),
            ) {
                Text(label, fontSize = 13.sp, color = c.text, modifier = Modifier.weight(1f))
                Text("Rückgängig", fontSize = 13.sp, color = c.accent, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { action(); undo = null })
            }
        }

        // Stichworte des Tages
        val tags = data.entries.firstOrNull { it.id == "tags-$date" && !it.deleted }?.tags ?: emptyList()
        if (tags.isNotEmpty()) {
            NeonCard(Modifier.fillMaxWidth().padding(bottom = 12.dp), padding = 12.dp) {
                Label("Stichworte")
                Sub(tags.joinToString("  ·  "), Modifier.padding(top = 4.dp))
            }
        }

        // Zeitstrahl
        val items = buildList {
            a.entriesOn(date).filter { it.type != EntryType.TAGS }.forEach { e ->
                add(when (e.type) {
                    EntryType.WATER -> TimelineItem(e.time, "💧", "Wasser ${(e.value ?: 0.0).roundToInt()} ml", null, null, false, e.id, c.accent)
                    EntryType.WEIGHT -> TimelineItem(e.time, "⚖️", "${Analytics.fmtDec(e.value ?: 0.0)} kg", null, null, false, e.id, c.accent)
                    EntryType.MEAL -> TimelineItem(e.time, "🍽️", e.text ?: "Mahlzeit", null, e.value?.let { "${it.roundToInt()} kcal" }, false, e.id, c.accent)
                    EntryType.MOOD -> TimelineItem(e.time, MOODS[((e.value ?: 3.0).toInt() - 1).coerceIn(0, 4)], "Stimmung", e.text?.let { "„$it“" }, null, false, e.id, c.accent2)
                    EntryType.NOTE -> TimelineItem(e.time, "📝", "Notiz", e.text, null, false, e.id, c.accent2)
                    EntryType.TAGS -> error("unreachable")
                })
            }
            a.day(date)?.let { d ->
                if (d.sleepEnd != null && d.sleepMin > 0) add(TimelineItem(d.sleepEnd, "☾", "Aufgewacht · ${Analytics.fmtHm(d.sleepMin.toDouble())} h", "vom Band", a.sleepScore(d)?.let { "Score $it" }, true, null, null))
            }
            a.workoutsOn(date).forEach { w ->
                add(TimelineItem(w.start, "🏃", "${w.type} · ${(w.end - w.start) / 60_000} min", "vom Band", w.distanceM?.takeIf { it > 100 }?.let { Analytics.fmtDec(it / 1000) + " km" }, true, null, null))
            }
        }.sortedByDescending { it.time }

        if (items.isEmpty()) Sub("Noch keine Einträge an diesem Tag. Tippe oben auf eine Schnell-Aktion oder schreibe unten eine Notiz.", Modifier.padding(vertical = 8.dp))

        items.forEach { item ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                Box(Modifier.width(22.dp).fillMaxHeight()) {
                    Box(Modifier.width(2.dp).fillMaxHeight().align(Alignment.TopCenter).background(c.track))
                    Box(Modifier.padding(top = 16.dp).size(12.dp).align(Alignment.TopCenter).clip(CircleShape).background(c.bg)
                        .border(2.dp, item.color ?: c.muted, CircleShape))
                }
                Spacer(Modifier.width(6.dp))
                NeonCard(Modifier.weight(1f).padding(bottom = 10.dp), padding = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(Analytics.timeOf(item.time) + (if (item.auto) " · vom Band" else ""), fontSize = 12.sp, fontFamily = NumFont, color = c.muted)
                            Text("${item.icon} ${item.title}", fontSize = 14.sp, color = c.text, fontWeight = FontWeight.SemiBold)
                            item.sub?.takeIf { !item.auto }?.let { Sub(it) }
                        }
                        item.value?.let { Sub(it) }
                        item.entryId?.let { id ->
                            Text("  ✕", color = c.muted, fontSize = 13.sp, modifier = Modifier.clickable {
                                app.store.deleteEntry(id); undo = "Eintrag gelöscht" to { app.store.restoreEntry(id) }
                            }.padding(4.dp))
                        }
                    }
                }
            }
        }

        // Eingabezeile
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            NeonField(input, { input = it }, "Notiz oder z. B. „0,5 L Wasser“", Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Box(Modifier.width(56.dp)) {
                PrimaryButton("↑", enabled = input.isNotBlank()) {
                    parseQuickText(input).forEach { (type, v) ->
                        val label = when (type) {
                            EntryType.WATER -> "💧 ${(v.first ?: 0.0).roundToInt()} ml eingetragen"
                            EntryType.WEIGHT -> "⚖️ ${Analytics.fmtDec(v.first ?: 0.0)} kg eingetragen"
                            else -> "📝 Notiz gespeichert"
                        }
                        add(type, v.first, v.second, label)
                    }
                    input = ""
                }
            }
        }
        Spacer(Modifier.height(60.dp))
    }
    sheet?.let { k -> QuickEntrySheet(app, k) { sheet = null } }
}

@Composable
private fun QuickChip(text: String, hot: Boolean = false, onClick: () -> Unit) {
    val c = Neon.c
    Box(
        Modifier.clip(RoundedCornerShape(10.dp)).background(c.card).border(1.dp, if (hot) c.accent else c.border, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 9.dp),
    ) { Text(text, fontSize = 13.sp, color = if (hot) c.accent else c.text) }
}
