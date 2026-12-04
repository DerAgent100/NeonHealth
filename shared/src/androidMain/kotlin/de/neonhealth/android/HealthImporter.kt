package de.neonhealth.android

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.*
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import de.neonhealth.data.Store
import de.neonhealth.data.now
import de.neonhealth.data.zone
import de.neonhealth.model.*
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import kotlin.math.roundToInt
import kotlin.reflect.KClass

/** Liest Gesundheitsdaten aus Health Connect (dort landen sie über die App „Health Sync“ aus Huawei Health). */
class HealthImporter(private val ctx: Context, private val store: Store) {

    private val recordTypes: List<KClass<out Record>> = listOf(
        StepsRecord::class, DistanceRecord::class, TotalCaloriesBurnedRecord::class, SleepSessionRecord::class,
        HeartRateRecord::class, RestingHeartRateRecord::class, HeartRateVariabilityRmssdRecord::class,
        OxygenSaturationRecord::class, ExerciseSessionRecord::class, WeightRecord::class,
    )

    /** Alle Berechtigungen, die angefragt werden. */
    val permissions: Set<String> = recordTypes.map { HealthPermission.getReadPermission(it) }.toSet() +
        setOf(HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND, HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY)

    private val corePermissions: Set<String> = recordTypes.map { HealthPermission.getReadPermission(it) }.toSet()

    fun isAvailable(): Boolean = HealthConnectClient.getSdkStatus(ctx) == HealthConnectClient.SDK_AVAILABLE

    private val client by lazy { HealthConnectClient.getOrCreate(ctx) }

    suspend fun granted(): Set<String> = if (!isAvailable()) emptySet() else client.permissionController.getGrantedPermissions()

    suspend fun hasPermissions(): Boolean = granted().containsAll(corePermissions)

    private suspend inline fun <reified T : Record> readAll(from: Instant, to: Instant): List<T> {
        val out = mutableListOf<T>()
        var token: String? = null
        do {
            val resp = client.readRecords(ReadRecordsRequest(T::class, TimeRangeFilter.between(from, to), pageSize = 5000, pageToken = token))
            out += resp.records
            token = resp.pageToken
        } while (!token.isNullOrEmpty())
        return out
    }

    /** Liest die letzten [days] Tage und speichert sie. Gibt eine Statusmeldung zurück. */
    suspend fun import(days: Int): String {
        if (!isAvailable()) return "Health Connect ist auf diesem Handy nicht verfügbar."
        val granted = granted()
        if (!granted.containsAll(corePermissions)) return "Zugriff auf Health Connect fehlt – bitte erlauben."

        val today = LocalDate.now()
        val firstDay = today.minusDays((days - 1).toLong())
        val from = firstDay.atStartOfDay(zone).toInstant()
        val to = Instant.now()
        val t = now()

        // Tagessummen
        val agg = client.aggregateGroupByPeriod(
            AggregateGroupByPeriodRequest(
                metrics = setOf(StepsRecord.COUNT_TOTAL, DistanceRecord.DISTANCE_TOTAL, TotalCaloriesBurnedRecord.ENERGY_TOTAL),
                timeRangeFilter = TimeRangeFilter.between(firstDay.atStartOfDay(), today.plusDays(1).atStartOfDay()),
                timeRangeSlicer = Period.ofDays(1),
            )
        ).associateBy { it.startTime.toLocalDate() }

        // Schlaf (ab Vorabend des ersten Tages)
        val sleeps = readAll<SleepSessionRecord>(from.minusSeconds(12 * 3600), to)
        val hr = readAll<HeartRateRecord>(from, to).flatMap { it.samples }
        val resting = readAll<RestingHeartRateRecord>(from, to)
        val hrv = readAll<HeartRateVariabilityRmssdRecord>(from, to)
        val spo2 = readAll<OxygenSaturationRecord>(from, to)
        val exercises = readAll<ExerciseSessionRecord>(from, to)
        val weights = readAll<WeightRecord>(from, to)

        fun dateOf(i: Instant): LocalDate = i.atZone(zone).toLocalDate()

        val hrByDate = hr.groupBy { dateOf(it.time) }
        val sleepByDate = sleeps.groupBy { dateOf(it.endTime) }

        val healthDays = generateSequence(firstDay) { it.plusDays(1) }.takeWhile { !it.isAfter(today) }.mapNotNull { date ->
            val a = agg[date]?.result
            val samples = hrByDate[date].orEmpty()
            val sessions = sleepByDate[date].orEmpty().sortedBy { it.startTime }
            val stages = sessions.flatMap { s ->
                if (s.stages.isEmpty()) listOf(SleepStage(s.startTime.toEpochMilli(), s.endTime.toEpochMilli(), 1))
                else s.stages.map { st ->
                    SleepStage(st.startTime.toEpochMilli(), st.endTime.toEpochMilli(), when (st.stage) {
                        SleepSessionRecord.STAGE_TYPE_AWAKE, SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED, SleepSessionRecord.STAGE_TYPE_OUT_OF_BED -> 0
                        SleepSessionRecord.STAGE_TYPE_DEEP -> 2
                        SleepSessionRecord.STAGE_TYPE_REM -> 3
                        else -> 1
                    })
                }
            }.sortedBy { it.start }
            fun minsOf(stage: Int) = stages.filter { it.stage == stage }.sumOf { (it.end - it.start) / 60_000 }.toInt()
            val hasStageDetail = sessions.any { it.stages.isNotEmpty() }
            val sleepTotal = sessions.sumOf { (it.endTime.toEpochMilli() - it.startTime.toEpochMilli()) / 60_000 }.toInt()
            val awake = if (hasStageDetail) minsOf(0) else 0

            // 5-Minuten-Mittel
            val buckets = samples.groupBy { it.time.toEpochMilli() / 300_000 }.toSortedMap().map { (k, v) ->
                HrPoint(k * 300_000, v.map { it.beatsPerMinute }.average().roundToInt())
            }
            val dayResting = resting.filter { dateOf(it.time) == date }.map { it.beatsPerMinute }.minOrNull()?.toInt()
            val dayHrv = hrv.filter { dateOf(it.time) == date }.map { it.heartRateVariabilityMillis }.takeIf { it.isNotEmpty() }?.average()
            val daySpo2 = spo2.filter { dateOf(it.time) == date }.map { it.percentage.value }.takeIf { it.isNotEmpty() }?.average()

            val steps = a?.get(StepsRecord.COUNT_TOTAL)
            val dist = a?.get(DistanceRecord.DISTANCE_TOTAL)?.inMeters
            val kcal = a?.get(TotalCaloriesBurnedRecord.ENERGY_TOTAL)?.inKilocalories
            if (steps == null && sessions.isEmpty() && samples.isEmpty() && dayResting == null && daySpo2 == null) return@mapNotNull null

            HealthDay(
                date = date.toString(),
                steps = steps, kcal = kcal, distanceM = dist,
                sleepStart = sessions.firstOrNull()?.startTime?.toEpochMilli(),
                sleepEnd = sessions.lastOrNull()?.endTime?.toEpochMilli(),
                sleepMin = (sleepTotal - awake).coerceAtLeast(0),
                deepMin = if (hasStageDetail) minsOf(2) else 0,
                lightMin = if (hasStageDetail) minsOf(1) else 0,
                remMin = if (hasStageDetail) minsOf(3) else 0,
                awakeMin = awake,
                sleepStages = stages,
                restingHr = dayResting,
                avgHr = samples.takeIf { it.isNotEmpty() }?.map { it.beatsPerMinute }?.average()?.roundToInt(),
                minHr = samples.minOfOrNull { it.beatsPerMinute }?.toInt(),
                maxHr = samples.maxOfOrNull { it.beatsPerMinute }?.toInt(),
                hrv = dayHrv, spo2 = daySpo2, stress = null,
                hrSamples = buckets,
                updatedAt = t,
            )
        }.toList()

        val workouts = exercises.map { ex ->
            val range = TimeRangeFilter.between(ex.startTime, ex.endTime)
            val extra = runCatching {
                client.aggregate(AggregateRequest(setOf(DistanceRecord.DISTANCE_TOTAL, TotalCaloriesBurnedRecord.ENERGY_TOTAL), range))
            }.getOrNull()
            val inside = hr.filter { !it.time.isBefore(ex.startTime) && !it.time.isAfter(ex.endTime) }
            Workout(
                id = "hc-" + ex.metadata.id,
                start = ex.startTime.toEpochMilli(), end = ex.endTime.toEpochMilli(),
                type = ex.title?.takeIf { it.isNotBlank() } ?: exerciseName(ex.exerciseType),
                distanceM = extra?.get(DistanceRecord.DISTANCE_TOTAL)?.inMeters,
                kcal = extra?.get(TotalCaloriesBurnedRecord.ENERGY_TOTAL)?.inKilocalories,
                avgHr = inside.takeIf { it.isNotEmpty() }?.map { it.beatsPerMinute }?.average()?.roundToInt(),
                updatedAt = t,
            )
        }

        val weightEntries = weights.map { w ->
            Entry("hc-weight-" + w.metadata.id, EntryType.WEIGHT, w.time.toEpochMilli(), w.weight.inKilograms, "aus Health Connect", updatedAt = t)
        }

        store.importHealth(healthDays, workouts, weightEntries)
        store.updateSettings { it.copy(lastHealthImport = now()) }
        return "${healthDays.size} Tage, ${workouts.size} Trainings, ${weightEntries.size} Gewichtswerte eingelesen."
    }

    private fun exerciseName(type: Int): String = when (type) {
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> "Laufen"
        ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> "Gehen"
        ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> "Wandern"
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING, ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> "Radfahren"
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL, ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> "Schwimmen"
        ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING, ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING -> "Krafttraining"
        ExerciseSessionRecord.EXERCISE_TYPE_YOGA -> "Yoga"
        ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL -> "Crosstrainer"
        ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING -> "HIIT"
        else -> "Training"
    }
}
