package de.neonhealth.domain

import de.neonhealth.data.startMillis
import de.neonhealth.data.toDate
import de.neonhealth.model.*
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Bereiche mit eigener Detailansicht. */
enum class Metric(val title: String, val icon: String) {
    SLEEP("Schlaf", "☾"),
    STEPS("Aktivität", "👣"),
    HEART("Herz & Vital", "♥"),
    TRAINING("Training", "🏃"),
    WEIGHT("Gewicht", "⚖"),
    WATER("Wasser", "💧"),
    MOOD("Stimmung", "🙂"),
    NUTRITION("Ernährung", "🍽"),
}

enum class Period(val title: String) { DAY("Tag"), WEEK("Woche"), MONTH("Monat"), YEAR("Jahr") }

data class Insight(val icon: String, val title: String, val text: String, val kind: Int) // kind: 1 gut, -1 schlecht, 0 neutral

data class TagEffect(val tag: String, val diff: Double, val label: String)

/** Alle Berechnungen auf Basis der abgeglichenen Daten. */
class Analytics(private val d: SyncData) {

    private val days: Map<String, HealthDay> = d.healthDays.associateBy { it.date }
    private val entries = d.entries.filter { !it.deleted }
    private val workouts = d.workouts.filter { !it.deleted }

    fun day(date: LocalDate): HealthDay? = days[date.toString()]

    fun goal(metric: GoalMetric): Double? = d.goals.firstOrNull { it.metric == metric && !it.deleted }?.target

    // ---------- Schlaf ----------

    /** Eigener Schlaf-Score 0–100 aus Dauer, Tief-/REM-Anteil und Wachphasen. */
    fun sleepScore(h: HealthDay?): Int? {
        if (h == null || h.sleepMin <= 0) return null
        val dur = (h.sleepMin / 480.0).coerceAtMost(1.0) * 50
        val hasStages = h.deepMin + h.remMin + h.lightMin > 0
        val deep = if (hasStages) (h.deepMin / (h.sleepMin * 0.2)).coerceAtMost(1.0) * 20 else 14.0
        val rem = if (hasStages) (h.remMin / (h.sleepMin * 0.22)).coerceAtMost(1.0) * 20 else 14.0
        val awake = 10 - (h.awakeMin / 6.0).coerceAtMost(10.0)
        return (dur + deep + rem + awake).roundToInt().coerceIn(0, 100)
    }

    fun sleepScore(date: LocalDate): Int? = sleepScore(day(date))

    fun scoreLabel(score: Int): String = when {
        score >= 85 -> "sehr gut"
        score >= 75 -> "gut"
        score >= 60 -> "ok"
        else -> "schwach"
    }

    // ---------- Tageswerte je Bereich ----------

    fun waterMl(date: LocalDate): Double = entriesOn(date, EntryType.WATER).sumOf { it.value ?: 0.0 }
    fun mealsKcal(date: LocalDate): Double = entriesOn(date, EntryType.MEAL).sumOf { it.value ?: 0.0 }
    fun mood(date: LocalDate): Double? = entriesOn(date, EntryType.MOOD).mapNotNull { it.value }.averageOrNull()
    fun weight(date: LocalDate): Double? = entriesOn(date, EntryType.WEIGHT).maxByOrNull { it.time }?.value
    fun trainingMin(date: LocalDate): Double = workoutsOn(date).sumOf { (it.end - it.start) / 60_000.0 }

    fun entriesOn(date: LocalDate, type: EntryType? = null): List<Entry> {
        val s = date.startMillis(); val e = date.plusDays(1).startMillis()
        return entries.filter { it.time in s until e && (type == null || it.type == type) }.sortedBy { it.time }
    }

    fun workoutsOn(date: LocalDate): List<Workout> {
        val s = date.startMillis(); val e = date.plusDays(1).startMillis()
        return workouts.filter { it.start in s until e }.sortedBy { it.start }
    }

    fun workoutsBetween(from: LocalDate, to: LocalDate): List<Workout> {
        val s = from.startMillis(); val e = to.plusDays(1).startMillis()
        return workouts.filter { it.start in s until e }.sortedByDescending { it.start }
    }

    fun latestWorkout(): Workout? = workouts.maxByOrNull { it.start }

    fun latestWeight(): Entry? = entries.filter { it.type == EntryType.WEIGHT }.maxByOrNull { it.time }
    fun previousWeight(before: Long, minAgeDays: Int = 6): Entry? =
        entries.filter { it.type == EntryType.WEIGHT && it.time < before - minAgeDays * 86_400_000L }.maxByOrNull { it.time }

    /** Tageswert eines Bereichs (für Balken, Vergleiche, Stichwort-Einfluss). */
    fun value(metric: Metric, date: LocalDate): Double? = when (metric) {
        Metric.SLEEP -> day(date)?.sleepMin?.takeIf { it > 0 }?.toDouble()
        Metric.STEPS -> day(date)?.steps?.toDouble()
        Metric.HEART -> day(date)?.restingHr?.toDouble() ?: day(date)?.avgHr?.toDouble()
        Metric.TRAINING -> trainingMin(date).takeIf { it > 0 }
        Metric.WEIGHT -> weight(date)
        Metric.WATER -> waterMl(date).takeIf { it > 0 }
        Metric.MOOD -> mood(date)
        Metric.NUTRITION -> mealsKcal(date).takeIf { it > 0 }
    }

    // ---------- Zeiträume ----------

    fun range(period: Period, ref: LocalDate): Pair<LocalDate, LocalDate> = when (period) {
        Period.DAY -> ref to ref
        Period.WEEK -> ref.minusDays(6) to ref
        Period.MONTH -> ref.withDayOfMonth(1) to ref.withDayOfMonth(ref.lengthOfMonth())
        Period.YEAR -> ref.withDayOfYear(1) to ref.withDayOfYear(ref.lengthOfYear())
    }

    fun previousRef(period: Period, ref: LocalDate): LocalDate = when (period) {
        Period.DAY -> ref.minusDays(1)
        Period.WEEK -> ref.minusDays(7)
        Period.MONTH -> ref.minusMonths(1)
        Period.YEAR -> ref.minusYears(1)
    }

    fun datesIn(from: LocalDate, to: LocalDate): List<LocalDate> =
        generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.toList()

    fun average(metric: Metric, from: LocalDate, to: LocalDate): Double? =
        datesIn(from, to).mapNotNull { value(metric, it) }.averageOrNull()

    fun sum(metric: Metric, from: LocalDate, to: LocalDate): Double =
        datesIn(from, to).sumOf { value(metric, it) ?: 0.0 }

    /** Monatsdurchschnitte eines Jahres (12 Werte, null = keine Daten). */
    fun monthlyAverages(metric: Metric, year: Int): List<Double?> = (1..12).map { m ->
        val ym = YearMonth.of(year, m)
        average(metric, ym.atDay(1), ym.atEndOfMonth())
    }

    fun avgSleepStage(from: LocalDate, to: LocalDate, sel: (HealthDay) -> Int): Double? =
        datesIn(from, to).mapNotNull { day(it) }.filter { it.sleepMin > 0 }.map { sel(it).toDouble() }.averageOrNull()

    /** Durchschnittliche Einschlafzeit als Minuten nach 18:00 (damit Mitternacht kein Problem ist). */
    fun avgBedtime(from: LocalDate, to: LocalDate): LocalTime? {
        val mins = datesIn(from, to).mapNotNull { day(it)?.sleepStart }.map { minutesAfter18(it) }
        if (mins.isEmpty()) return null
        val avg = mins.average().roundToInt()
        return LocalTime.of(18, 0).plusMinutes(avg.toLong())
    }

    private fun minutesAfter18(t: Long): Int {
        val lt = java.time.Instant.ofEpochMilli(t).atZone(de.neonhealth.data.zone).toLocalTime()
        val m = lt.hour * 60 + lt.minute
        return if (m >= 18 * 60) m - 18 * 60 else m + 6 * 60
    }

    // ---------- Erkenntnisse ----------

    fun insights(metric: Metric, today: LocalDate): List<Insight> {
        val out = mutableListOf<Insight>()
        val from = today.minusDays(59)
        val dates = datesIn(from, today)
        when (metric) {
            Metric.SLEEP -> {
                // Sport am Vortag -> Schlaf
                val withT = mutableListOf<Double>(); val withoutT = mutableListOf<Double>()
                dates.forEach { dt ->
                    val s = value(Metric.SLEEP, dt) ?: return@forEach
                    if (trainingMin(dt.minusDays(1)) > 0) withT += s else withoutT += s
                }
                if (withT.size >= 3 && withoutT.size >= 3) {
                    val diff = withT.average() - withoutT.average()
                    if (abs(diff) >= 5) out += Insight(
                        if (diff > 0) "↑" else "↓",
                        if (diff > 0) "Sport hilft dir beim Schlafen" else "Nach Training schläfst du kürzer",
                        "Nach Trainingstagen schläfst du im Schnitt ${fmtMin(abs(diff))} ${if (diff > 0) "länger" else "kürzer"}.",
                        if (diff > 0) 1 else -1,
                    )
                }
                // Spät ins Bett -> Score
                val late = mutableListOf<Int>(); val early = mutableListOf<Int>()
                dates.forEach { dt ->
                    val h = day(dt) ?: return@forEach
                    val sc = sleepScore(h) ?: return@forEach
                    val st = h.sleepStart ?: return@forEach
                    if (minutesAfter18(st) > 330) late += sc else early += sc
                }
                if (late.size >= 3 && early.size >= 3) {
                    val diff = early.average() - late.average()
                    if (diff >= 3) out += Insight("☾", "Spät ins Bett kostet Punkte",
                        "Nach 23:30 eingeschlafen: Score im Schnitt ${diff.roundToInt()} Punkte niedriger.", -1)
                }
                restingTrend(today)?.let { out += it }
            }
            Metric.HEART -> restingTrend(today)?.let { out += it }
            Metric.STEPS -> {
                val goal = goal(GoalMetric.STEPS)
                val last7 = datesIn(today.minusDays(6), today).mapNotNull { value(Metric.STEPS, it) }
                val prev7 = datesIn(today.minusDays(13), today.minusDays(7)).mapNotNull { value(Metric.STEPS, it) }
                if (last7.isNotEmpty() && prev7.isNotEmpty()) {
                    val diff = last7.average() - prev7.average()
                    out += Insight(if (diff >= 0) "↑" else "↓", if (diff >= 0) "Mehr Bewegung als letzte Woche" else "Weniger Bewegung als letzte Woche",
                        "Im Schnitt ${fmtInt(abs(diff))} Schritte ${if (diff >= 0) "mehr" else "weniger"} pro Tag.", if (diff >= 0) 1 else -1)
                }
                if (goal != null && last7.isNotEmpty()) {
                    val hit = last7.count { it >= goal }
                    out += Insight("🎯", "Ziel an $hit von ${last7.size} Tagen erreicht", "Dein Tagesziel liegt bei ${fmtInt(goal)} Schritten.", if (hit >= 4) 1 else 0)
                }
            }
            Metric.MOOD -> {
                val good = mutableListOf<Double>(); val bad = mutableListOf<Double>()
                dates.forEach { dt ->
                    val m = mood(dt) ?: return@forEach
                    val sc = sleepScore(dt) ?: return@forEach
                    if (sc >= 75) good += m else bad += m
                }
                if (good.size >= 3 && bad.size >= 3) {
                    val diff = good.average() - bad.average()
                    if (abs(diff) >= 0.3) out += Insight("☾", "Schlaf beeinflusst deine Stimmung",
                        "Nach guten Nächten ist deine Stimmung im Schnitt ${"%.1f".format(abs(diff))} Punkte ${if (diff > 0) "besser" else "schlechter"}.", if (diff > 0) 1 else 0)
                }
            }
            else -> Unit
        }
        return out
    }

    private fun restingTrend(today: LocalDate): Insight? {
        val cur = datesIn(today.minusDays(13), today).mapNotNull { day(it)?.restingHr?.toDouble() }
        val prev = datesIn(today.minusDays(27), today.minusDays(14)).mapNotNull { day(it)?.restingHr?.toDouble() }
        if (cur.size < 3 || prev.size < 3) return null
        val diff = cur.average() - prev.average()
        if (abs(diff) < 1) return null
        return Insight("♥", if (diff < 0) "Ruhepuls sinkt" else "Ruhepuls steigt",
            "${cur.average().roundToInt()} bpm, ${abs(diff).roundToInt()} ${if (diff < 0) "weniger" else "mehr"} als in den zwei Wochen davor.",
            if (diff < 0) 1 else -1)
    }

    // ---------- Einfluss aus dem Tagebuch ----------

    /**
     * Wie verändert sich ein Bereich an Tagen mit einem Stichwort?
     * Beim Schlaf zählt die Nacht NACH dem Tag mit dem Stichwort.
     */
    fun tagEffects(metric: Metric, today: LocalDate): List<TagEffect> {
        val dates = datesIn(today.minusDays(89), today)
        val tagsByDate = entries.filter { it.type == EntryType.TAGS }.associate { it.id.removePrefix("tags-") to it.tags }
        val allTags = tagsByDate.values.flatten().distinct()
        return allTags.mapNotNull { tag ->
            val with = mutableListOf<Double>(); val without = mutableListOf<Double>()
            dates.forEach { dt ->
                val target = if (metric == Metric.SLEEP) dt.plusDays(1) else dt
                val v = value(metric, target) ?: return@forEach
                if (tag in (tagsByDate[dt.toString()] ?: emptyList())) with += v else without += v
            }
            if (with.size < 2 || without.size < 2) return@mapNotNull null
            val diff = with.average() - without.average()
            TagEffect(tag, diff, formatDiff(metric, diff))
        }.sortedByDescending { abs(it.diff) }.take(6)
    }

    fun formatDiff(metric: Metric, diff: Double): String {
        val sign = if (diff >= 0) "+" else "−"
        val a = abs(diff)
        return when (metric) {
            Metric.SLEEP, Metric.TRAINING -> sign + fmtHm(a)
            Metric.STEPS -> sign + fmtInt(a)
            Metric.HEART -> "$sign${a.roundToInt()} bpm"
            Metric.WEIGHT -> "$sign${"%.1f".format(a)} kg"
            Metric.WATER -> "$sign${a.roundToInt()} ml"
            Metric.MOOD -> "$sign${"%.1f".format(a)}"
            Metric.NUTRITION -> "$sign${a.roundToInt()} kcal"
        }
    }

    // ---------- Vergleich zweier Bereiche ----------

    fun series(metric: Metric, dates: List<LocalDate>): List<Double?> = dates.map { value(metric, it) }

    /** Pearson-Korrelation zweier Reihen (nur Tage mit beiden Werten). */
    fun correlation(a: List<Double?>, b: List<Double?>): Double? {
        val pairs = a.zip(b).mapNotNull { (x, y) -> if (x != null && y != null) x to y else null }
        if (pairs.size < 5) return null
        val mx = pairs.map { it.first }.average(); val my = pairs.map { it.second }.average()
        var num = 0.0; var dx = 0.0; var dy = 0.0
        pairs.forEach { (x, y) -> num += (x - mx) * (y - my); dx += (x - mx) * (x - mx); dy += (y - my) * (y - my) }
        if (dx == 0.0 || dy == 0.0) return null
        return num / sqrt(dx * dy)
    }

    fun compareText(a: Metric, b: Metric, r: Double?): String = when {
        r == null -> "Noch zu wenige gemeinsame Tage für einen Vergleich."
        abs(r) < 0.2 -> "Kein deutlicher Zusammenhang zwischen ${a.title} und ${b.title}."
        r > 0 -> "Deutlicher Zusammenhang: Wenn ${b.title} steigt, steigt meist auch ${a.title} (r = ${"%.2f".format(r)})."
        else -> "Gegenläufig: Wenn ${b.title} steigt, sinkt meist ${a.title} (r = ${"%.2f".format(r)})."
    }

    // ---------- Ziele heute ----------

    data class GoalStatus(val goal: Goal, val current: Double, val reached: Boolean)

    fun goalsToday(today: LocalDate): List<GoalStatus> = d.goals.filter { !it.deleted }.map { g ->
        val cur = when (g.metric) {
            GoalMetric.STEPS -> day(today)?.steps?.toDouble() ?: 0.0
            GoalMetric.WATER_ML -> waterMl(today)
            GoalMetric.SLEEP_MIN -> day(today)?.sleepMin?.toDouble() ?: 0.0
            GoalMetric.WEIGHT_KG -> latestWeight()?.value ?: 0.0
            GoalMetric.KCAL_IN_MAX -> mealsKcal(today)
        }
        val reached = when (g.metric) {
            GoalMetric.WEIGHT_KG -> cur > 0 && cur <= g.target
            GoalMetric.KCAL_IN_MAX -> cur in 1.0..g.target
            else -> cur >= g.target
        }
        GoalStatus(g, cur, reached)
    }

    companion object {
        fun fmtHm(min: Double): String {
            val m = min.roundToInt()
            return "${m / 60}:${(m % 60).toString().padStart(2, '0')}"
        }
        fun fmtMin(min: Double): String {
            val m = min.roundToInt()
            return if (m >= 60) "${m / 60} h ${m % 60} min" else "$m min"
        }
        fun fmtInt(v: Double): String = "%,d".format(v.roundToInt()).replace(',', '.')
        fun fmtDec(v: Double, digits: Int = 1): String = "%.${digits}f".format(v).replace('.', ',')
        fun timeOf(t: Long): String = java.time.Instant.ofEpochMilli(t).atZone(de.neonhealth.data.zone).toLocalTime().let {
            "%02d:%02d".format(it.hour, it.minute)
        }
        fun dateOf(t: Long): LocalDate = t.toDate()
    }
}

fun List<Double>.averageOrNull(): Double? = if (isEmpty()) null else average()
