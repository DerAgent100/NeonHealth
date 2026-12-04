package de.neonhealth.data

import de.neonhealth.model.*
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** Beispieldaten für Vorschaubilder und Tests (werden nie automatisch in echte Daten geschrieben). */
object DemoData {
    fun build(days: Int = 75, seed: Int = 7): SyncData {
        val r = Random(seed)
        val today = LocalDate.now()
        val t = now()
        val healthDays = mutableListOf<HealthDay>()
        val workouts = mutableListOf<Workout>()
        val entries = mutableListOf<Entry>()
        for (i in days downTo 0) {
            val date = today.minusDays(i.toLong())
            val trained = r.nextInt(100) < 40
            val late = r.nextInt(100) < 30
            val bed = date.minusDays(1).startMillis() + ((if (late) 24.4 else 23.0) + r.nextDouble(0.0, 0.8)) * 3_600_000
            val sleepMin = (400 + r.nextInt(80) + (if (trained) 25 else 0) - (if (late) 35 else 0)).coerceAtMost(540)
            val stages = mutableListOf<SleepStage>()
            var cur = bed.toLong()
            val end = cur + sleepMin * 60_000L
            var deep = 0; var light = 0; var rem = 0; var awake = 0
            while (cur < end) {
                val st = listOf(1, 1, 2, 1, 3, 1, 2, 3, 0)[r.nextInt(9)]
                val len = (15 + r.nextInt(40)) * 60_000L
                val e = minOf(cur + len, end)
                stages += SleepStage(cur, e, st)
                val m = ((e - cur) / 60_000).toInt()
                when (st) { 0 -> awake += m; 1 -> light += m; 2 -> deep += m; else -> rem += m }
                cur = e
            }
            val hr = (0 until 24 * 12).map { k ->
                val time = date.startMillis() + k * 5 * 60_000L
                val base = 62 + 14 * sin((k / 288.0) * 2 * Math.PI - 1.6) + r.nextInt(-4, 5)
                HrPoint(time, base.roundToInt().coerceIn(48, 150))
            }.filter { i > 0 || it.t < t }
            healthDays += HealthDay(
                date = date.toString(),
                steps = (4000 + r.nextInt(9000) + if (trained) 3000 else 0).toLong(),
                kcal = 1900.0 + r.nextInt(900),
                distanceM = 3000.0 + r.nextInt(6000),
                sleepStart = bed.toLong(), sleepEnd = end, sleepMin = sleepMin,
                deepMin = deep, lightMin = light, remMin = rem, awakeMin = awake, sleepStages = stages,
                restingHr = 56 + r.nextInt(6) + (i / 30), avgHr = 71 + r.nextInt(8), minHr = 50 + r.nextInt(5), maxHr = 120 + r.nextInt(40),
                hrv = 38.0 + r.nextInt(20), spo2 = 95.0 + r.nextInt(4), stress = 20 + r.nextInt(45),
                hrSamples = if (i < 30) hr else emptyList(),
                updatedAt = t,
            )
            if (trained) {
                val s = date.startMillis() + (17 + r.nextInt(3)) * 3_600_000L
                workouts += Workout("demo-w-$i", s, s + (25 + r.nextInt(40)) * 60_000L, listOf("Laufen", "Radfahren", "Krafttraining")[r.nextInt(3)],
                    distanceM = 4000.0 + r.nextInt(5000), kcal = 250.0 + r.nextInt(300), avgHr = 135 + r.nextInt(20), updatedAt = t)
            }
            val tags = buildList {
                if (trained) add("🏃 Training")
                if (r.nextInt(100) < 25) add("☕ Kaffee nach 16 Uhr")
                if (r.nextInt(100) < 35) add(if (late) "🎮 VR nach 23 Uhr" else "🎮 VR")
                if (r.nextInt(100) < 10) add("🍷 Alkohol")
            }
            if (tags.isNotEmpty()) entries += Entry("tags-$date", EntryType.TAGS, date.startMillis() + 43_200_000, tags = tags, updatedAt = t)
            repeat(3 + r.nextInt(5)) { k -> entries += Entry(newId(), EntryType.WATER, date.startMillis() + (8 + k * 2) * 3_600_000L, 250.0, updatedAt = t) }
            if (i % 2 == 0) entries += Entry(newId(), EntryType.WEIGHT, date.startMillis() + 7 * 3_600_000L, 80.5 - (days - i) * 0.03 + r.nextDouble(-0.3, 0.3), updatedAt = t)
            entries += Entry(newId(), EntryType.MOOD, date.startMillis() + 20 * 3_600_000L, (2 + r.nextInt(4)).toDouble(), updatedAt = t)
            entries += Entry(newId(), EntryType.MEAL, date.startMillis() + 8 * 3_600_000L, 420.0, "Haferflocken", updatedAt = t)
            entries += Entry(newId(), EntryType.MEAL, date.startMillis() + 13 * 3_600_000L, 650.0 + r.nextInt(300), "Mittagessen", updatedAt = t)
        }
        return SyncData(entries, healthDays, workouts, listOf(
            Goal(newId(), GoalMetric.STEPS, 10_000.0, t), Goal(newId(), GoalMetric.WATER_ML, 2_500.0, t), Goal(newId(), GoalMetric.SLEEP_MIN, 480.0, t),
        ), listOf(Reminder(newId(), "Wasser trinken", 14, 0, true, t)))
    }
}
