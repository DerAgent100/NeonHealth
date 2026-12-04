package de.neonhealth.ui.eingabe

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.neonhealth.AppContainer
import de.neonhealth.data.newId
import de.neonhealth.data.now
import de.neonhealth.data.startMillis
import de.neonhealth.domain.Analytics
import de.neonhealth.model.DEFAULT_TAGS
import de.neonhealth.model.Entry
import de.neonhealth.model.EntryType
import de.neonhealth.model.GoalMetric
import de.neonhealth.ui.components.*
import de.neonhealth.ui.theme.Neon
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** Ausführlicher Tageseintrag (eine Seite für alles vom Tag). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun DayEntryScreen(app: AppContainer, wide: Boolean) {
    val c = Neon.c
    val data by app.store.data.collectAsState()
    val settings by app.store.settings.collectAsState()
    var date by remember { mutableStateOf(LocalDate.now()) }
    val a = Analytics(data)
    val moodId = "daymood-$date"
    val noteId = "daynote-$date"
    val existingMood = data.entries.firstOrNull { it.id == moodId && !it.deleted }
    val existingNote = data.entries.firstOrNull { it.id == noteId && !it.deleted }

    var mood by remember(date) { mutableStateOf(existingMood?.value?.toInt()) }
    var note by remember(date) { mutableStateOf(existingNote?.text ?: "") }
    var weight by remember(date) { mutableStateOf(a.weight(date)?.let { Analytics.fmtDec(it) } ?: "") }
    var mealName by remember { mutableStateOf("") }
    var mealKcal by remember { mutableStateOf("") }
    var customTag by remember { mutableStateOf("") }

    // Zeitpunkt für neue Einträge an diesem Tag
    fun stamp(): Long = if (date == LocalDate.now()) now() else date.startMillis() + 20 * 3_600_000L

    Column {
        TopBar("Tageseintrag · ${date.format(DateTimeFormatter.ofPattern("d. MMM", Locale.GERMAN))}", onBack = if (wide) null else ({ app.nav.back() })) {
            Text("‹", color = c.text, fontSize = 22.sp, modifier = Modifier.clickable { date = date.minusDays(1) }.padding(8.dp))
            Text("›", color = if (date < LocalDate.now()) c.text else c.track, fontSize = 22.sp,
                modifier = Modifier.clickable(enabled = date < LocalDate.now()) { date = date.plusDays(1) }.padding(8.dp))
        }

        NeonCard(Modifier.fillMaxWidth()) {
            Label("Wie geht's dir?")
            Spacer(Modifier.height(10.dp))
            MoodPicker(mood) { mood = it }
        }
        Spacer(Modifier.height(12.dp))

        NeonCard(Modifier.fillMaxWidth()) {
            Label("Was war heute?")
            val tags = data.entries.firstOrNull { it.id == "tags-$date" && !it.deleted }?.tags ?: emptyList()
            FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                (DEFAULT_TAGS + settings.customTags + tags.filter { it !in DEFAULT_TAGS && it !in settings.customTags }).distinct().forEach { t ->
                    Chip(t, t in tags) { app.store.toggleTag(date, t) }
                }
            }
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                NeonField(customTag, { customTag = it }, "Eigenes Stichwort", Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.width(56.dp)) {
                    PrimaryButton("+", enabled = customTag.isNotBlank()) {
                        val t = customTag.trim()
                        app.store.updateSettings { s -> s.copy(customTags = (s.customTags + t).distinct()) }
                        app.store.toggleTag(date, t)
                        customTag = ""
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        NeonCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Label("Wasser")
                    val goal = a.goal(GoalMetric.WATER_ML) ?: 2500.0
                    ValueRow(Analytics.fmtDec(a.waterMl(date) / 1000, 2), "/ ${Analytics.fmtDec(goal / 1000, 1)} L", 20.sp, Modifier.padding(top = 4.dp))
                }
                StepButton("−") { a.entriesOn(date, EntryType.WATER).lastOrNull()?.let { app.store.deleteEntry(it.id) } }
                Spacer(Modifier.width(8.dp))
                StepButton("+") { app.store.addEntry(EntryType.WATER, 250.0, time = stamp()) }
            }
        }
        Spacer(Modifier.height(12.dp))

        NeonCard(Modifier.fillMaxWidth()) {
            Label("Gewicht")
            Spacer(Modifier.height(8.dp))
            NeonField(weight, { weight = it }, "kg", number = true)
        }
        Spacer(Modifier.height(12.dp))

        NeonCard(Modifier.fillMaxWidth()) {
            val meals = a.entriesOn(date, EntryType.MEAL)
            Row {
                Label("Mahlzeiten", Modifier.weight(1f))
                Sub("${Analytics.fmtInt(meals.sumOf { it.value ?: 0.0 })} kcal")
            }
            meals.forEach { m ->
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Body("${Analytics.timeOf(m.time)} · ${m.text ?: "Mahlzeit"}", Modifier.weight(1f))
                    Num(m.value?.roundToInt()?.toString() ?: "–", 13.sp)
                    Text("  ✕", color = c.muted, modifier = Modifier.clickable { app.store.deleteEntry(m.id) }.padding(4.dp))
                }
            }
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                NeonField(mealName, { mealName = it }, "Mahlzeit", Modifier.weight(2f))
                Spacer(Modifier.width(6.dp))
                NeonField(mealKcal, { mealKcal = it }, "kcal", Modifier.weight(1f), number = true)
                Spacer(Modifier.width(6.dp))
                Box(Modifier.width(56.dp)) {
                    PrimaryButton("+", enabled = mealName.isNotBlank()) {
                        app.store.addEntry(EntryType.MEAL, mealKcal.toDoubleDe(), mealName.trim(), stamp())
                        mealName = ""; mealKcal = ""
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        NeonCard(Modifier.fillMaxWidth()) {
            Label("Notiz")
            Spacer(Modifier.height(8.dp))
            NeonField(note, { note = it }, "Wie war der Tag?", singleLine = false, minLines = 3)
        }
        Spacer(Modifier.height(16.dp))

        PrimaryButton("Speichern") {
            val t = stamp()
            mood?.let { app.store.upsertEntry(Entry(moodId, EntryType.MOOD, existingMood?.time ?: t, it.toDouble(), updatedAt = now())) }
            if (note.isNotBlank()) app.store.upsertEntry(Entry(noteId, EntryType.NOTE, existingNote?.time ?: t, text = note.trim(), updatedAt = now()))
            else if (existingNote != null) app.store.deleteEntry(noteId)
            val w = weight.toDoubleDe()
            if (w != null && w in 20.0..400.0 && w != a.weight(date)) app.store.upsertEntry(Entry(newId(), EntryType.WEIGHT, t, w, updatedAt = now()))
            if (!wide) app.nav.back() else app.nav.root(de.neonhealth.Screen.Timeline)
        }
        Spacer(Modifier.height(40.dp))
    }
}
