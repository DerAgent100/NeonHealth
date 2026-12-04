package de.neonhealth.ui.eingabe

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.neonhealth.AppContainer
import de.neonhealth.Screen
import de.neonhealth.domain.Analytics
import de.neonhealth.model.EntryType
import de.neonhealth.model.GoalMetric
import de.neonhealth.ui.components.*
import de.neonhealth.ui.start.MOODS
import de.neonhealth.ui.theme.Neon
import java.time.LocalDate

enum class QuickKind(val icon: String, val title: String) {
    WATER("💧", "Wasser"), WEIGHT("⚖️", "Gewicht"), MEAL("🍽️", "Essen"), MOOD("🙂", "Stimmung"),
    NOTE("📝", "Notiz"), GOAL("🎯", "Ziel"), DAY("📖", "Tageseintrag"), TIMELINE("🕒", "Zeitstrahl"),
}

fun String.toDoubleDe(): Double? = trim().replace(',', '.').toDoubleOrNull()

/** Schnellmenü (fährt von unten hoch). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickEntrySheet(app: AppContainer, initial: QuickKind = QuickKind.WATER, onDismiss: () -> Unit) {
    val c = Neon.c
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var kind by remember { mutableStateOf(initial) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = c.card, contentColor = c.text) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Label("Was möchtest du eintragen?")
            Spacer(Modifier.height(12.dp))
            QuickKind.entries.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { k ->
                        val sel = k == kind
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(c.card2)
                                .border(if (sel) 2.dp else 1.dp, if (sel) c.accent else c.border, RoundedCornerShape(12.dp))
                                .clickable {
                                    when (k) {
                                        QuickKind.GOAL -> { onDismiss(); app.nav.go(Screen.SettingsGoals) }
                                        QuickKind.DAY -> { onDismiss(); app.nav.go(Screen.DayEntry) }
                                        QuickKind.TIMELINE -> { onDismiss(); app.nav.go(Screen.Timeline) }
                                        else -> kind = k
                                    }
                                }.padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(k.icon, fontSize = 20.sp)
                            Spacer(Modifier.height(4.dp))
                            Text(k.title, fontSize = 11.sp, color = c.text, textAlign = TextAlign.Center, maxLines = 1)
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            when (kind) {
                QuickKind.WATER -> WaterPanel(app, onDismiss)
                QuickKind.WEIGHT -> WeightPanel(app, onDismiss)
                QuickKind.MEAL -> MealPanel(app, onDismiss)
                QuickKind.MOOD -> MoodPanel(app, onDismiss)
                QuickKind.NOTE -> NotePanel(app, onDismiss)
                else -> Unit
            }
        }
    }
}

@Composable
private fun WaterPanel(app: AppContainer, done: () -> Unit) {
    val c = Neon.c
    var ml by remember { mutableStateOf(250) }
    val data by app.store.data.collectAsState()
    val a = Analytics(data)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.card2).border(1.dp, c.border, RoundedCornerShape(12.dp)).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StepButton("−") { ml = (ml - 50).coerceAtLeast(50) }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { ValueRow("$ml", "ml", 30.sp) }
        StepButton("+") { ml += 50 }
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(150, 250, 330, 500).forEach { p ->
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).border(1.dp, if (p == ml) c.accent else c.border, RoundedCornerShape(8.dp))
                    .clickable { ml = p }.padding(vertical = 8.dp), contentAlignment = Alignment.Center,
            ) { Text("$p", fontSize = 12.sp, color = if (p == ml) c.accent else c.muted) }
        }
    }
    PrimaryButton("Eintragen") { app.store.addEntry(EntryType.WATER, ml.toDouble()); done() }
    val goal = a.goal(GoalMetric.WATER_ML) ?: 2500.0
    Sub("Heute: ${Analytics.fmtDec(a.waterMl(LocalDate.now()) / 1000, 2)} von ${Analytics.fmtDec(goal / 1000, 1)} L",
        Modifier.fillMaxWidth().padding(top = 8.dp), align = TextAlign.Center)
}

@Composable
fun StepButton(text: String, onClick: () -> Unit) {
    val c = Neon.c
    Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(c.card).border(1.dp, c.border, RoundedCornerShape(10.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center) { Text(text, fontSize = 20.sp, color = c.text) }
}

@Composable
private fun WeightPanel(app: AppContainer, done: () -> Unit) {
    val last = Analytics(app.store.data.value).latestWeight()?.value
    var txt by remember { mutableStateOf(last?.let { Analytics.fmtDec(it) } ?: "") }
    NeonField(txt, { txt = it }, "Gewicht in kg", number = true)
    Spacer(Modifier.height(12.dp))
    val v = txt.toDoubleDe()
    PrimaryButton("Eintragen", enabled = v != null && v in 20.0..400.0) { app.store.addEntry(EntryType.WEIGHT, v); done() }
    last?.let { Sub("Letzter Wert: ${Analytics.fmtDec(it)} kg", Modifier.padding(top = 8.dp)) }
}

@Composable
private fun MealPanel(app: AppContainer, done: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var kcal by remember { mutableStateOf("") }
    NeonField(name, { name = it }, "Was hast du gegessen?")
    Spacer(Modifier.height(8.dp))
    NeonField(kcal, { kcal = it }, "Kalorien (kcal, optional)", number = true)
    Spacer(Modifier.height(12.dp))
    PrimaryButton("Eintragen", enabled = name.isNotBlank()) {
        app.store.addEntry(EntryType.MEAL, kcal.toDoubleDe(), name.trim()); done()
    }
}

@Composable
fun MoodPicker(selected: Int?, onSelect: (Int) -> Unit) {
    val c = Neon.c
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        MOODS.forEachIndexed { i, m ->
            val on = selected == i + 1
            Box(
                Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(c.card2)
                    .border(if (on) 2.dp else 1.dp, if (on) c.accent2 else c.border, RoundedCornerShape(12.dp))
                    .clickable { onSelect(i + 1) }, contentAlignment = Alignment.Center,
            ) { Text(m, fontSize = 24.sp) }
        }
    }
}

@Composable
private fun MoodPanel(app: AppContainer, done: () -> Unit) {
    var mood by remember { mutableStateOf<Int?>(null) }
    var note by remember { mutableStateOf("") }
    MoodPicker(mood) { mood = it }
    Spacer(Modifier.height(12.dp))
    NeonField(note, { note = it }, "Kommentar (optional)")
    Spacer(Modifier.height(12.dp))
    PrimaryButton("Eintragen", enabled = mood != null) {
        app.store.addEntry(EntryType.MOOD, mood!!.toDouble(), note.trim().ifBlank { null }); done()
    }
}

@Composable
private fun NotePanel(app: AppContainer, done: () -> Unit) {
    var note by remember { mutableStateOf("") }
    NeonField(note, { note = it }, "Notiz", singleLine = false, minLines = 3)
    Spacer(Modifier.height(12.dp))
    PrimaryButton("Eintragen", enabled = note.isNotBlank()) { app.store.addEntry(EntryType.NOTE, text = note.trim()); done() }
}

@Suppress("unused")
private val transparent = Color.Transparent
