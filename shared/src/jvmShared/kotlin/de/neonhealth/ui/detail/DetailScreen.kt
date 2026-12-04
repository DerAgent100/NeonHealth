package de.neonhealth.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import de.neonhealth.domain.Analytics
import de.neonhealth.domain.Metric
import de.neonhealth.domain.Period
import de.neonhealth.domain.averageOrNull
import de.neonhealth.model.EntryType
import de.neonhealth.model.GoalMetric
import de.neonhealth.ui.components.*
import de.neonhealth.ui.start.TileGrid
import de.neonhealth.ui.theme.Neon
import de.neonhealth.ui.theme.NumFont
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val dShort = DateTimeFormatter.ofPattern("d. MMM", Locale.GERMAN)
private val dDay = DateTimeFormatter.ofPattern("EE, d. MMM", Locale.GERMAN)
private val dMonth = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.GERMAN)

/** Zahl + Einheit für den Hauptwert eines Bereichs. */
fun fmtValue(metric: Metric, v: Double?): Pair<String, String> {
    if (v == null) return "–" to ""
    return when (metric) {
        Metric.SLEEP, Metric.TRAINING -> {
            val m = v.roundToInt()
            if (m >= 60) "${m / 60}:${"%02d".format(m % 60)}" to "h" else "$m" to "min"
        }
        Metric.STEPS -> Analytics.fmtInt(v) to "Schritte"
        Metric.HEART -> "${v.roundToInt()}" to "bpm"
        Metric.WEIGHT -> Analytics.fmtDec(v) to "kg"
        Metric.WATER -> Analytics.fmtDec(v / 1000, 2) to "L"
        Metric.MOOD -> Analytics.fmtDec(v) to "/ 5"
        Metric.NUTRITION -> Analytics.fmtInt(v) to "kcal"
    }
}

/** Bereiche, bei denen ein Durchschnitt (statt Summe/Balken) sinnvoll ist. */
private fun isLevel(m: Metric) = m == Metric.HEART || m == Metric.WEIGHT || m == Metric.MOOD

@Composable
fun DetailScreen(app: AppContainer, metric: Metric, wide: Boolean) {
    val c = Neon.c
    val data by app.store.data.collectAsState()
    val a = remember(data) { Analytics(data) }
    var period by remember(metric) { mutableStateOf(Period.WEEK) }
    var ref by remember(metric) { mutableStateOf(LocalDate.now()) }
    val today = LocalDate.now()
    val (from, to) = a.range(period, ref)
    val dates = a.datesIn(from, minOf(to, today))

    Column {
        TopBar(metric.title, onBack = if (wide) null else ({ app.nav.back() }))
        Segmented(Period.entries, period, { it.title }, { period = it; ref = today })
        Spacer(Modifier.height(10.dp))

        // Zeitraum vor/zurück
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("‹", color = c.text, fontSize = 22.sp, modifier = Modifier.clickable { ref = a.previousRef(period, ref) }.padding(horizontal = 10.dp))
            Text(
                when (period) {
                    Period.DAY -> ref.format(dDay)
                    Period.WEEK -> "${from.format(dShort)} – ${to.format(dShort)}"
                    Period.MONTH -> ref.format(dMonth)
                    Period.YEAR -> "${ref.year}"
                }, Modifier.weight(1f), color = c.muted, fontSize = 13.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            val canNext = to.isBefore(today)
            Text("›", color = if (canNext) c.text else c.track, fontSize = 22.sp, modifier = Modifier.clickable(enabled = canNext) {
                ref = when (period) { Period.DAY -> ref.plusDays(1); Period.WEEK -> ref.plusDays(7); Period.MONTH -> ref.plusMonths(1); Period.YEAR -> ref.plusYears(1) }
                if (ref.isAfter(today)) ref = today
            }.padding(horizontal = 10.dp))
        }

        // ---------- Hauptkarte ----------
        NeonCard(Modifier.fillMaxWidth()) {
            val main = mainValue(a, metric, period, dates)
            val (pf, pt) = a.range(period, a.previousRef(period, ref))
            val prev = mainValue(a, metric, period, a.datesIn(pf, pt))
            Row {
                Column(Modifier.weight(1f)) {
                    Label(mainLabel(metric, period))
                    val (v, u) = fmtValue(metric, main)
                    ValueRow(v, u, 34.sp, Modifier.padding(top = 6.dp))
                    if (main != null && prev != null && abs(main - prev) > 0.0001) {
                        val diff = main - prev
                        val good = if (metric == Metric.HEART || metric == Metric.WEIGHT || metric == Metric.NUTRITION) diff < 0 else diff > 0
                        Row(Modifier.padding(top = 4.dp)) {
                            Text((if (diff > 0) "▲ " else "▼ ") + a.formatDiff(metric, abs(diff)).removePrefix("+"), color = if (good) c.good else c.bad, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text(" zu ${prevName(period)}", color = c.muted, fontSize = 12.sp)
                        }
                    }
                }
                when (metric) {
                    Metric.SLEEP -> {
                        val sc = dates.mapNotNull { a.sleepScore(it)?.toDouble() }.averageOrNull()?.roundToInt()
                        if (sc != null) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Ring(sc / 100f, 60.dp) { Num("$sc", 15.sp) }
                            Sub("Score")
                        }
                    }
                    Metric.STEPS -> {
                        val goal = a.goal(GoalMetric.STEPS)
                        if (goal != null && main != null) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Ring((main / goal).toFloat(), 60.dp) { Num("${(main / goal * 100).roundToInt()}%", 13.sp) }
                            Sub("vom Ziel")
                        }
                    }
                    else -> Unit
                }
            }
            Spacer(Modifier.height(12.dp))
            MainChart(a, metric, period, ref, from, to)
        }

        Spacer(Modifier.height(12.dp))
        TileGrid(if (wide) 4 else 2, stats(a, metric, from, minOf(to, today)).map { (l, v) ->
            1 to @Composable { m: Modifier -> NeonCard(m) { Label(l); Spacer(Modifier.height(6.dp)); Num(v, 20.sp) } }
        })

        // ---------- Erkenntnisse ----------
        val insights = remember(data, metric) { a.insights(metric, today) }
        if (insights.isNotEmpty()) {
            SectionTitle("Erkenntnisse")
            insights.forEach { ins ->
                NeonCard(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                    Row {
                        IconBox(ins.icon, when (ins.kind) { 1 -> c.good; -1 -> c.accent2; else -> c.accent })
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Body(ins.title, weight = FontWeight.SemiBold)
                            Sub(ins.text, Modifier.padding(top = 2.dp))
                        }
                    }
                }
            }
        }

        // ---------- Zusammenhänge ----------
        if (metric != Metric.TRAINING) {
            SectionTitle("Zusammenhänge")
            CompareCard(a, metric, today)
            Spacer(Modifier.height(12.dp))
            NeonCard(Modifier.fillMaxWidth()) {
                Label("Einfluss aus dem Tagebuch")
                val effects = remember(data, metric) { a.tagEffects(metric, today) }
                if (effects.isEmpty()) Sub("Noch zu wenige Tagebuch-Einträge. Markiere im Tageseintrag Stichworte wie Training, Kaffee oder VR – nach ein paar Tagen erscheint hier ihr Einfluss.", Modifier.padding(top = 8.dp))
                else Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    effects.forEach { e ->
                        val good = if (metric == Metric.HEART || metric == Metric.WEIGHT || metric == Metric.NUTRITION) e.diff < 0 else e.diff > 0
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(c.track).padding(horizontal = 11.dp, vertical = 9.dp)) {
                            Text(e.tag, fontSize = 13.sp, color = c.text, modifier = Modifier.weight(1f))
                            Text(e.label, fontSize = 12.sp, fontFamily = NumFont, fontWeight = FontWeight.Bold, color = if (good) c.good else c.bad)
                        }
                    }
                }
            }
        }

        // ---------- Liste ----------
        SectionTitle(listTitle(metric))
        NeonCard(Modifier.fillMaxWidth(), padding = 14.dp) {
            ItemList(app, a, metric, from, minOf(to, today)) { date -> period = Period.DAY; ref = date }
        }
        Spacer(Modifier.height(40.dp))
    }
}

private fun prevName(p: Period) = when (p) { Period.DAY -> "Vortag"; Period.WEEK -> "Vorwoche"; Period.MONTH -> "Vormonat"; Period.YEAR -> "Vorjahr" }

private fun mainLabel(m: Metric, p: Period): String = when {
    p == Period.DAY -> when (m) { Metric.SLEEP -> "Letzte Nacht"; Metric.TRAINING -> "Training an diesem Tag"; else -> "Dieser Tag" }
    m == Metric.TRAINING -> "Trainingszeit gesamt"
    m == Metric.SLEEP -> "Ø pro Nacht"
    m == Metric.WEIGHT -> "Letzter Wert"
    m == Metric.HEART -> "Ø Ruhepuls"
    else -> "Ø pro Tag"
}

private fun mainValue(a: Analytics, m: Metric, p: Period, dates: List<LocalDate>): Double? = when {
    dates.isEmpty() -> null
    m == Metric.TRAINING -> dates.sumOf { a.value(m, it) ?: 0.0 }.takeIf { it > 0 }
    m == Metric.WEIGHT -> dates.reversed().firstNotNullOfOrNull { a.value(m, it) }
    p == Period.DAY -> a.value(m, dates.last())
    else -> dates.mapNotNull { a.value(m, it) }.averageOrNull()
}

private fun listTitle(m: Metric) = when (m) {
    Metric.SLEEP -> "Nächte"
    Metric.TRAINING -> "Trainings"
    Metric.WEIGHT, Metric.WATER, Metric.MOOD, Metric.NUTRITION -> "Einträge"
    else -> "Tage"
}

@Composable
private fun MainChart(a: Analytics, metric: Metric, period: Period, ref: LocalDate, from: LocalDate, to: LocalDate) {
    val c = Neon.c
    val today = LocalDate.now()
    when (period) {
        Period.DAY -> {
            val d = a.day(ref)
            when {
                metric == Metric.SLEEP && d != null && d.sleepStages.isNotEmpty() -> {
                    Hypnogram(d.sleepStages)
                    EdgeLabels(Analytics.timeOf(d.sleepStages.first().start), Analytics.timeOf(d.sleepStages.last().end))
                    Sub("Tief ${Analytics.fmtHm(d.deepMin.toDouble())} · REM ${Analytics.fmtHm(d.remMin.toDouble())} · Leicht ${Analytics.fmtHm(d.lightMin.toDouble())} · Wach ${d.awakeMin} min", Modifier.padding(top = 8.dp))
                }
                metric == Metric.HEART && d != null && d.hrSamples.size > 2 -> {
                    Sparkline(d.hrSamples.map { it.bpm.toFloat() }, c.accent2, Modifier.fillMaxWidth().height(150.dp))
                    EdgeLabels(Analytics.timeOf(d.hrSamples.first().t), Analytics.timeOf(d.hrSamples.last().t))
                    Sub(listOfNotNull(d.minHr?.let { "Min $it" }, d.avgHr?.let { "Ø $it" }, d.maxHr?.let { "Max $it" }).joinToString(" · "), Modifier.padding(top = 8.dp))
                }
                else -> Sub(if (a.value(metric, ref) == null) "Für diesen Tag gibt es keine Daten." else "Einzelwerte siehe Liste unten.")
            }
        }
        Period.WEEK, Period.MONTH -> {
            val dates = a.datesIn(from, to)
            if (metric == Metric.SLEEP && period == Period.MONTH) {
                CalendarHeat(YearMonth.from(ref)) { if (it.isAfter(today)) null else a.sleepScore(it) }
            } else if (isLevel(metric)) {
                Sparkline(dates.map { if (it.isAfter(today)) null else a.value(metric, it)?.toFloat() }, if (metric == Metric.HEART) c.accent2 else c.accent, Modifier.fillMaxWidth().height(150.dp))
                EdgeLabels(from.format(dShort), to.format(dShort))
            } else {
                val goal = when (metric) {
                    Metric.SLEEP -> a.goal(GoalMetric.SLEEP_MIN)?.div(60)
                    Metric.STEPS -> a.goal(GoalMetric.STEPS)
                    Metric.WATER -> a.goal(GoalMetric.WATER_ML)
                    Metric.NUTRITION -> a.goal(GoalMetric.KCAL_IN_MAX)
                    else -> null
                }?.toFloat()
                if (metric == Metric.SLEEP) {
                    BarChart(dates.map { dt ->
                        val d = a.day(dt)
                        if (d == null || d.sleepMin == 0) listOf(0f)
                        else if (d.deepMin + d.lightMin + d.remMin == 0) listOf(d.sleepMin / 60f)
                        else listOf(d.deepMin / 60f, d.lightMin / 60f, d.remMin / 60f, d.awakeMin / 60f)
                    }, listOf(c.deep, c.light, c.rem, c.wake), goal = goal)
                    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        LegendItem(c.deep, "Tief"); LegendItem(c.light, "Leicht"); LegendItem(c.rem, "REM"); LegendItem(c.wake, "Wach")
                    }
                } else {
                    BarChart(dates.map { listOf((a.value(metric, it) ?: 0.0).toFloat()) }, listOf(if (metric == Metric.WATER) c.water else c.accent), goal = goal)
                }
                if (period == Period.WEEK) AxisLabels(dates.map { it.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.GERMAN).take(2) })
                else EdgeLabels(from.format(dShort), to.format(dShort))
            }
        }
        Period.YEAR -> {
            val months = a.monthlyAverages(metric, ref.year)
            if (isLevel(metric)) {
                Sparkline(months.map { it?.toFloat() }, c.accent, Modifier.fillMaxWidth().height(150.dp))
            } else {
                BarChart(months.map { listOf(((it ?: 0.0) / if (metric == Metric.SLEEP) 60.0 else 1.0).toFloat()) }, listOf(c.accent),
                    highlightLast = false)
            }
            AxisLabels(listOf("J", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D"))
        }
    }
}

private fun stats(a: Analytics, m: Metric, from: LocalDate, to: LocalDate): List<Pair<String, String>> {
    val dates = a.datesIn(from, to)
    fun hm(v: Double?) = v?.let { Analytics.fmtHm(it) } ?: "–"
    return when (m) {
        Metric.SLEEP -> listOf(
            "Ø Tiefschlaf" to hm(a.avgSleepStage(from, to) { it.deepMin }),
            "Ø REM" to hm(a.avgSleepStage(from, to) { it.remMin }),
            "Ø Einschlafen" to (a.avgBedtime(from, to)?.let { "%02d:%02d".format(it.hour, it.minute) } ?: "–"),
            "Ø Ruhepuls" to (dates.mapNotNull { a.day(it)?.restingHr?.toDouble() }.averageOrNull()?.roundToInt()?.toString() ?: "–"),
        )
        Metric.STEPS -> {
            val v = dates.mapNotNull { a.value(m, it) }
            val goal = a.goal(GoalMetric.STEPS)
            listOf(
                "Ø Schritte" to (v.averageOrNull()?.let { Analytics.fmtInt(it) } ?: "–"),
                "Bester Tag" to (v.maxOrNull()?.let { Analytics.fmtInt(it) } ?: "–"),
                "Ziel erreicht" to (goal?.let { g -> "${v.count { it >= g }} Tage" } ?: "–"),
                "Ø Distanz" to (dates.mapNotNull { a.day(it)?.distanceM }.averageOrNull()?.let { Analytics.fmtDec(it / 1000) + " km" } ?: "–"),
            )
        }
        Metric.HEART -> listOf(
            "Ø Ruhepuls" to (dates.mapNotNull { a.day(it)?.restingHr?.toDouble() }.averageOrNull()?.roundToInt()?.toString() ?: "–"),
            "Max" to (dates.mapNotNull { a.day(it)?.maxHr }.maxOrNull()?.toString() ?: "–"),
            "Ø HRV" to (dates.mapNotNull { a.day(it)?.hrv }.averageOrNull()?.let { "${it.roundToInt()} ms" } ?: "–"),
            "Ø SpO₂" to (dates.mapNotNull { a.day(it)?.spo2 }.averageOrNull()?.let { "${it.roundToInt()} %" } ?: "–"),
        )
        Metric.TRAINING -> {
            val w = a.workoutsBetween(from, to)
            listOf(
                "Einheiten" to "${w.size}",
                "Gesamtzeit" to hm(w.sumOf { (it.end - it.start) / 60_000.0 }.takeIf { it > 0 }),
                "Distanz" to (w.mapNotNull { it.distanceM }.sum().takeIf { it > 0 }?.let { Analytics.fmtDec(it / 1000) + " km" } ?: "–"),
                "Kalorien" to (w.mapNotNull { it.kcal }.sum().takeIf { it > 0 }?.let { Analytics.fmtInt(it) } ?: "–"),
            )
        }
        Metric.WEIGHT -> {
            val v = dates.mapNotNull { a.value(m, it) }
            listOf(
                "Aktuell" to (v.lastOrNull()?.let { Analytics.fmtDec(it) + " kg" } ?: "–"),
                "Minimum" to (v.minOrNull()?.let { Analytics.fmtDec(it) + " kg" } ?: "–"),
                "Maximum" to (v.maxOrNull()?.let { Analytics.fmtDec(it) + " kg" } ?: "–"),
                "Veränderung" to (if (v.size >= 2) (v.last() - v.first()).let { (if (it > 0) "+" else "") + Analytics.fmtDec(it) + " kg" } else "–"),
            )
        }
        Metric.WATER -> {
            val v = dates.map { a.waterMl(it) }
            val goal = a.goal(GoalMetric.WATER_ML)
            listOf(
                "Ø pro Tag" to Analytics.fmtDec(v.average() / 1000, 2) + " L",
                "Ziel erreicht" to (goal?.let { g -> "${v.count { it >= g }} Tage" } ?: "–"),
                "Gesamt" to Analytics.fmtDec(v.sum() / 1000, 1) + " L",
                "Bester Tag" to Analytics.fmtDec((v.maxOrNull() ?: 0.0) / 1000, 2) + " L",
            )
        }
        Metric.MOOD -> {
            val v = dates.mapNotNull { a.mood(it) }
            listOf(
                "Ø Stimmung" to (v.averageOrNull()?.let { Analytics.fmtDec(it) } ?: "–"),
                "Beste" to (v.maxOrNull()?.let { Analytics.fmtDec(it) } ?: "–"),
                "Schwächste" to (v.minOrNull()?.let { Analytics.fmtDec(it) } ?: "–"),
                "Tage erfasst" to "${v.size}",
            )
        }
        Metric.NUTRITION -> {
            val v = dates.map { a.mealsKcal(it) }.filter { it > 0 }
            listOf(
                "Ø kcal" to (v.averageOrNull()?.let { Analytics.fmtInt(it) } ?: "–"),
                "Maximum" to (v.maxOrNull()?.let { Analytics.fmtInt(it) } ?: "–"),
                "Mahlzeiten" to "${dates.sumOf { a.entriesOn(it, EntryType.MEAL).size }}",
                "Ziel (max.)" to (a.goal(GoalMetric.KCAL_IN_MAX)?.let { Analytics.fmtInt(it) } ?: "–"),
            )
        }
    }
}

@Composable
private fun CompareCard(a: Analytics, metric: Metric, today: LocalDate) {
    val c = Neon.c
    val others = Metric.entries.filter { it != metric }
    var other by remember(metric) { mutableStateOf(if (metric == Metric.SLEEP) Metric.STEPS else Metric.SLEEP) }
    var open by remember { mutableStateOf(false) }
    val dates = a.datesIn(today.minusDays(29), today)
    val sa = a.series(metric, dates)
    val sb = a.series(other, dates)
    NeonCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label("Vergleich · 30 Tage", Modifier.weight(1f))
            Box(Modifier.clip(RoundedCornerShape(8.dp)).background(c.accent2.copy(alpha = 0.08f)).clickable { open = !open }.padding(horizontal = 10.dp, vertical = 5.dp)) {
                Text("${metric.title} ✕ ${other.title} ▾", fontSize = 12.sp, color = c.accent2)
            }
        }
        if (open) {
            Row(Modifier.padding(top = 10.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                others.take(4).forEach { o -> Chip(o.title, o == other) { other = o; open = false } }
            }
            Row(Modifier.padding(top = 6.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                others.drop(4).forEach { o -> Chip(o.title, o == other) { other = o; open = false } }
            }
        }
        CompareChart(sa.map { it?.toFloat() }, sb.map { it?.toFloat() }, c.accent, c.accent2, Modifier.fillMaxWidth().height(130.dp).padding(top = 10.dp))
        EdgeLabels(dates.first().format(dShort), dates.last().format(dShort))
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LegendItem(c.accent, metric.title); LegendItem(c.accent2, other.title)
        }
        Sub(a.compareText(metric, other, a.correlation(sa, sb)), Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun ItemList(app: AppContainer, a: Analytics, metric: Metric, from: LocalDate, to: LocalDate, onDay: (LocalDate) -> Unit) {
    val c = Neon.c
    val rows = mutableListOf<@Composable () -> Unit>()
    val dates = a.datesIn(from, to).reversed()
    when (metric) {
        Metric.SLEEP -> dates.forEach { dt ->
            val d = a.day(dt) ?: return@forEach
            if (d.sleepMin == 0) return@forEach
            rows += { ListRow(dt.format(dDay), "${d.sleepStart?.let { Analytics.timeOf(it) } ?: "?"} – ${d.sleepEnd?.let { Analytics.timeOf(it) } ?: "?"}", a.sleepScore(d)?.toString() ?: "–") { onDay(dt) } }
        }
        Metric.STEPS -> dates.forEach { dt ->
            val s = a.day(dt)?.steps ?: return@forEach
            rows += { ListRow(dt.format(dDay), a.day(dt)?.distanceM?.let { Analytics.fmtDec(it / 1000) + " km" } ?: "", Analytics.fmtInt(s.toDouble())) { onDay(dt) } }
        }
        Metric.HEART -> dates.forEach { dt ->
            val d = a.day(dt) ?: return@forEach
            if (d.restingHr == null && d.avgHr == null) return@forEach
            rows += { ListRow(dt.format(dDay), listOfNotNull(d.avgHr?.let { "Ø $it" }, d.maxHr?.let { "Max $it" }).joinToString(" · "), d.restingHr?.let { "$it" } ?: "–") { onDay(dt) } }
        }
        Metric.TRAINING -> a.workoutsBetween(from, to).forEach { w ->
            rows += {
                ListRow("${w.type} · ${Analytics.dateOf(w.start).format(dShort)}",
                    listOfNotNull("${(w.end - w.start) / 60_000} min", w.distanceM?.takeIf { it > 100 }?.let { Analytics.fmtDec(it / 1000) + " km" }, w.avgHr?.let { "Ø $it bpm" }).joinToString(" · "),
                    w.kcal?.let { "${it.roundToInt()} kcal" } ?: "") { onDay(Analytics.dateOf(w.start)) }
            }
        }
        else -> {
            val type = when (metric) { Metric.WEIGHT -> EntryType.WEIGHT; Metric.WATER -> EntryType.WATER; Metric.MOOD -> EntryType.MOOD; else -> EntryType.MEAL }
            dates.flatMap { a.entriesOn(it, type).reversed() }.take(60).forEach { e ->
                rows += {
                    val v = when (type) {
                        EntryType.WEIGHT -> Analytics.fmtDec(e.value ?: 0.0) + " kg"
                        EntryType.WATER -> "${(e.value ?: 0.0).roundToInt()} ml"
                        EntryType.MOOD -> de.neonhealth.ui.start.MOODS[((e.value ?: 3.0).toInt() - 1).coerceIn(0, 4)]
                        else -> "${(e.value ?: 0.0).roundToInt()} kcal"
                    }
                    ListRow("${Analytics.dateOf(e.time).format(dShort)} · ${Analytics.timeOf(e.time)}", e.text ?: "", v, onDelete = { app.store.deleteEntry(e.id) }) {}
                }
            }
        }
    }
    if (rows.isEmpty()) Sub("Keine Daten in diesem Zeitraum.")
    rows.forEachIndexed { i, r -> if (i > 0) Divider(); r() }
}

@Composable
private fun ListRow(title: String, sub: String, value: String, onDelete: (() -> Unit)? = null, onClick: () -> Unit) {
    val c = Neon.c
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 13.sp, color = c.text)
            if (sub.isNotBlank()) Sub(sub)
        }
        Box(Modifier.clip(RoundedCornerShape(6.dp)).background(c.track).padding(horizontal = 8.dp, vertical = 3.dp)) {
            Text(value, fontSize = 12.sp, fontFamily = NumFont, color = c.text)
        }
        if (onDelete != null) {
            Spacer(Modifier.width(8.dp))
            Text("✕", color = c.muted, fontSize = 14.sp, modifier = Modifier.clickable(onClick = onDelete).padding(6.dp))
        }
    }
}
