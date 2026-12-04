package de.neonhealth.data

import de.neonhealth.model.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

val NeonJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

fun now(): Long = System.currentTimeMillis()
fun newId(): String = UUID.randomUUID().toString()
val zone: ZoneId get() = ZoneId.systemDefault()
fun Long.toDate(): LocalDate = java.time.Instant.ofEpochMilli(this).atZone(zone).toLocalDate()
fun LocalDate.startMillis(): Long = atStartOfDay(zone).toInstant().toEpochMilli()

/**
 * Lokale Datenablage: zwei JSON-Dateien im App-Ordner.
 * - data.json: abgeglichene Daten (Einträge, Tageswerte, Trainings, Ziele, Erinnerungen)
 * - settings.json: Einstellungen dieses Geräts
 * Geschrieben wird atomar (temporäre Datei + Umbenennen).
 */
class Store(private val dir: File) {
    private val dataFile = File(dir, "data.json")
    private val settingsFile = File(dir, "settings.json")
    private val lock = Any()

    private val _data = MutableStateFlow(load(dataFile) { NeonJson.decodeFromString<SyncData>(it) } ?: SyncData())
    val data: StateFlow<SyncData> = _data.asStateFlow()

    private val _settings = MutableStateFlow(initSettings())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    init {
        dir.mkdirs()
        if (_data.value.goals.isEmpty()) {
            updateData { it.copy(goals = defaultGoals()) }
        }
    }

    private fun initSettings(): Settings {
        val s = load(settingsFile) { NeonJson.decodeFromString<Settings>(it) } ?: Settings()
        return if (s.deviceId.isBlank()) {
            s.copy(deviceId = newId(), deviceName = defaultDeviceName()).also { write(settingsFile, NeonJson.encodeToString(Settings.serializer(), it)) }
        } else s
    }

    private fun defaultDeviceName(): String =
        runCatching { System.getProperty("os.name") ?: "Gerät" }.getOrDefault("Gerät")

    private fun defaultGoals(): List<Goal> {
        val t = now()
        return listOf(
            Goal(newId(), GoalMetric.STEPS, 10_000.0, t),
            Goal(newId(), GoalMetric.WATER_ML, 2_500.0, t),
            Goal(newId(), GoalMetric.SLEEP_MIN, 480.0, t),
        )
    }

    private fun <T> load(file: File, parse: (String) -> T): T? =
        runCatching { if (file.exists()) parse(file.readText()) else null }.getOrNull()

    private fun write(file: File, text: String) {
        synchronized(lock) {
            dir.mkdirs()
            val tmp = File(dir, file.name + ".tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(file)) {
                file.delete()
                tmp.renameTo(file)
            }
        }
    }

    fun updateData(block: (SyncData) -> SyncData) {
        synchronized(lock) {
            val next = block(_data.value)
            _data.value = next
            write(dataFile, NeonJson.encodeToString(SyncData.serializer(), next))
        }
    }

    fun updateSettings(block: (Settings) -> Settings) {
        synchronized(lock) {
            val next = block(_settings.value)
            _settings.value = next
            write(settingsFile, NeonJson.encodeToString(Settings.serializer(), next))
        }
    }

    // ---------- Einträge ----------

    fun addEntry(type: EntryType, value: Double? = null, text: String? = null, time: Long = now()) {
        val e = Entry(newId(), type, time, value, text, updatedAt = now())
        updateData { it.copy(entries = it.entries + e) }
    }

    fun upsertEntry(e: Entry) {
        val stamped = e.copy(updatedAt = now())
        updateData { d -> d.copy(entries = d.entries.filterNot { it.id == e.id } + stamped) }
    }

    fun deleteEntry(id: String) {
        updateData { d -> d.copy(entries = d.entries.map { if (it.id == id) it.copy(deleted = true, updatedAt = now()) else it }) }
    }

    fun restoreEntry(id: String) {
        updateData { d -> d.copy(entries = d.entries.map { if (it.id == id) it.copy(deleted = false, updatedAt = now()) else it }) }
    }

    fun tagsFor(date: LocalDate): List<String> =
        data.value.entries.firstOrNull { it.id == "tags-$date" && !it.deleted }?.tags ?: emptyList()

    fun setTags(date: LocalDate, tags: List<String>) {
        upsertEntry(Entry("tags-$date", EntryType.TAGS, date.startMillis() + 12 * 3_600_000L, tags = tags, updatedAt = now()))
    }

    fun toggleTag(date: LocalDate, tag: String) {
        val cur = tagsFor(date)
        setTags(date, if (tag in cur) cur - tag else cur + tag)
    }

    // ---------- Ziele & Erinnerungen ----------

    fun setGoal(metric: GoalMetric, target: Double?) {
        updateData { d ->
            val rest = d.goals.filterNot { it.metric == metric && !it.deleted }
            val old = d.goals.firstOrNull { it.metric == metric && !it.deleted }
            val next = if (target == null) {
                old?.let { listOf(it.copy(deleted = true, updatedAt = now())) } ?: emptyList()
            } else listOf(Goal(old?.id ?: newId(), metric, target, now()))
            d.copy(goals = rest + next)
        }
    }

    fun upsertReminder(r: Reminder) {
        val stamped = r.copy(updatedAt = now())
        updateData { d -> d.copy(reminders = d.reminders.filterNot { it.id == r.id } + stamped) }
    }

    fun deleteReminder(id: String) {
        updateData { d -> d.copy(reminders = d.reminders.map { if (it.id == id) it.copy(deleted = true, updatedAt = now()) else it }) }
    }

    // ---------- Health-Connect-Import ----------

    fun importHealth(days: List<HealthDay>, workouts: List<Workout>, weights: List<Entry>) {
        val cutoff = now() - 45L * 24 * 3_600_000
        updateData { d ->
            val dayMap = d.healthDays.associateBy { it.date }.toMutableMap()
            days.forEach { dayMap[it.date] = it }
            val pruned = dayMap.values.map { day ->
                if (day.hrSamples.isNotEmpty() && day.hrSamples.last().t < cutoff) day.copy(hrSamples = emptyList()) else day
            }.sortedBy { it.date }
            val wMap = d.workouts.associateBy { it.id }.toMutableMap()
            workouts.forEach { wMap[it.id] = it }
            val eMap = d.entries.associateBy { it.id }.toMutableMap()
            weights.forEach { w -> if (eMap[w.id]?.deleted != true) eMap[w.id] = w }
            d.copy(healthDays = pruned, workouts = wMap.values.sortedBy { it.start }, entries = eMap.values.toList())
        }
    }

    /** Fremde Daten (vom PC/Handy/GitHub) einmischen. Neuere Änderung gewinnt. */
    fun merge(other: SyncData) {
        updateData { Merge.merge(it, other) }
    }
}

object Merge {
    fun merge(a: SyncData, b: SyncData): SyncData = SyncData(
        entries = lww(a.entries, b.entries, { it.id }, { it.updatedAt }),
        healthDays = lww(a.healthDays, b.healthDays, { it.date }, { it.updatedAt }).sortedBy { it.date },
        workouts = lww(a.workouts, b.workouts, { it.id }, { it.updatedAt }).sortedBy { it.start },
        goals = lww(a.goals, b.goals, { it.id }, { it.updatedAt }),
        reminders = lww(a.reminders, b.reminders, { it.id }, { it.updatedAt }),
    )

    private fun <T> lww(a: List<T>, b: List<T>, key: (T) -> String, stamp: (T) -> Long): List<T> {
        val map = LinkedHashMap<String, T>()
        for (x in a) map[key(x)] = x
        for (y in b) {
            val k = key(y)
            val cur = map[k]
            if (cur == null || stamp(y) > stamp(cur)) map[k] = y
        }
        return map.values.toList()
    }
}
