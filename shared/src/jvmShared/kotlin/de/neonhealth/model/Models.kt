package de.neonhealth.model

import kotlinx.serialization.Serializable

/** Art eines selbst erfassten Eintrags. */
@Serializable
enum class EntryType { WATER, WEIGHT, MEAL, MOOD, NOTE, TAGS }

/**
 * Selbst erfasster Eintrag (Wasser, Gewicht, Mahlzeit, Stimmung, Notiz, Tages-Stichworte).
 * - WATER: value = ml
 * - WEIGHT: value = kg
 * - MEAL: value = kcal, text = Name
 * - MOOD: value = 1..5, text = optionaler Kommentar
 * - NOTE: text
 * - TAGS: tags = Stichworte des Tages (ein Eintrag pro Tag, id = "tags-<Datum>")
 */
@Serializable
data class Entry(
    val id: String,
    val type: EntryType,
    val time: Long,
    val value: Double? = null,
    val text: String? = null,
    val tags: List<String> = emptyList(),
    val updatedAt: Long,
    val deleted: Boolean = false,
)

/** Schlafphase: 0 = wach, 1 = leicht, 2 = tief, 3 = REM. */
@Serializable
data class SleepStage(val start: Long, val end: Long, val stage: Int)

/** Pulswert (5-Minuten-Mittel). */
@Serializable
data class HrPoint(val t: Long, val bpm: Int)

/** Tageswerte aus Health Connect. Schlaf zählt zum Tag des Aufwachens. */
@Serializable
data class HealthDay(
    val date: String,
    val steps: Long? = null,
    val kcal: Double? = null,
    val distanceM: Double? = null,
    val sleepStart: Long? = null,
    val sleepEnd: Long? = null,
    val sleepMin: Int = 0,
    val deepMin: Int = 0,
    val lightMin: Int = 0,
    val remMin: Int = 0,
    val awakeMin: Int = 0,
    val sleepStages: List<SleepStage> = emptyList(),
    val restingHr: Int? = null,
    val avgHr: Int? = null,
    val minHr: Int? = null,
    val maxHr: Int? = null,
    val hrv: Double? = null,
    val spo2: Double? = null,
    val stress: Int? = null,
    val hrSamples: List<HrPoint> = emptyList(),
    val updatedAt: Long,
)

@Serializable
data class Workout(
    val id: String,
    val start: Long,
    val end: Long,
    val type: String,
    val distanceM: Double? = null,
    val kcal: Double? = null,
    val avgHr: Int? = null,
    val updatedAt: Long,
    val deleted: Boolean = false,
)

@Serializable
enum class GoalMetric(val title: String, val unit: String) {
    STEPS("Schritte", "Schritte"),
    WATER_ML("Wasser", "ml"),
    SLEEP_MIN("Schlaf", "min"),
    WEIGHT_KG("Zielgewicht", "kg"),
    KCAL_IN_MAX("Kalorien (max. gegessen)", "kcal"),
}

@Serializable
data class Goal(
    val id: String,
    val metric: GoalMetric,
    val target: Double,
    val updatedAt: Long,
    val deleted: Boolean = false,
)

@Serializable
data class Reminder(
    val id: String,
    val title: String,
    val hour: Int,
    val minute: Int,
    val enabled: Boolean = true,
    val updatedAt: Long,
    val deleted: Boolean = false,
)

/** Alles, was zwischen Handy und PC abgeglichen wird. */
@Serializable
data class SyncData(
    val entries: List<Entry> = emptyList(),
    val healthDays: List<HealthDay> = emptyList(),
    val workouts: List<Workout> = emptyList(),
    val goals: List<Goal> = emptyList(),
    val reminders: List<Reminder> = emptyList(),
    // Nur im verschlüsselten WLAN-Transport. Vor dem Zusammenführen entfernen.
    val faceChallenge: String? = null,
    val faceStatus: String? = null,
    val faceReply: String? = null,
    val neonStatus: String? = null,
    val link: de.neonhealth.sync.Link? = null,
)

@Serializable
enum class ThemeMode { SYSTEM, DARK, LIGHT }

@Serializable
enum class OscRoute { DIRECT, VIA_PC }

/** Gerätebezogene Einstellungen (werden NICHT abgeglichen). */
@Serializable
data class Settings(
    val deviceId: String = "",
    val deviceName: String = "",
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val runInBackground: Boolean = true,
    val autostart: Boolean = false,
    // Abgleich
    val syncPassword: String = "",
    val pcHost: String = "",
    val lanEnabled: Boolean = true,
    val route: de.neonhealth.sync.Route = de.neonhealth.sync.Route.AUTO,
    val vpnHost: String = "",
    val syncIntervalMin: Int = 15,
    val lastLanSync: Long = 0,
    val lastSyncError: String = "",
    // Datenquellen
    val bandAddress: String = "",
    /** Soll das Band verbunden bleiben (Hintergrunddienst)? */
    val bandActive: Boolean = false,
    val bandName: String = "",
    val lastHealthImport: Long = 0,
    // Band-Einstellungen (werden ans Band geschickt)
    val bandHrAuto: Boolean = true,
    val bandSpo2Auto: Boolean = true,
    val bandStressAuto: Boolean = false,
    val bandTruSleep: Boolean = true,
    val bandLiftWrist: Boolean = true,
    val bandWearLeft: Boolean = true,
    val bandDndEnabled: Boolean = false,
    val bandDndStart: String = "23:00",
    val bandDndEnd: String = "07:00",
    // Benachrichtigungen ans Band
    val notifyCalls: Boolean = true,
    val notifyApps: List<String> = emptyList(),
    /** Letzter Datenabruf direkt vom Huawei-Band. */
    val bandLastSync: Long = 0,
    // Band-Display: zeigt Live-Werte als Benachrichtigungstext am Band (gleiche Vorlage wie VRChat-Chatbox)
    val bandDisplayEnabled: Boolean = false,
    val bandDisplayTemplate: String = "♥ {hr} bpm\n👣 {steps} Schritte",
    val bandDisplayIntervalSec: Int = 30,
    // VRChat
    val vrEnabled: Boolean = false,
    val oscRoute: OscRoute = OscRoute.VIA_PC,
    val oscPort: Int = 9000,
    val chatboxEnabled: Boolean = true,
    val chatboxTemplate: String = "♥ {hr} bpm\n👣 {steps} Schritte · 😴 {sleep_score}",
    val chatboxIntervalSec: Int = 5,
    val paramPulsoid: Boolean = true,
    val paramSteps: Boolean = true,
    val paramSleepScore: Boolean = false,
    val paramSpo2: Boolean = false,
    val paramStress: Boolean = false,
    // Tagebuch
    val customTags: List<String> = emptyList(),
    // Erinnerungen: id -> zuletzt ausgelöst (Datum)
    val reminderFired: Map<String, String> = emptyMap(),
)

/** Standard-Stichworte für das Tagebuch. */
val DEFAULT_TAGS = listOf(
    "🏃 Training", "☕ Kaffee nach 16 Uhr", "🍷 Alkohol", "🎮 VR",
    "🎮 VR nach 23 Uhr", "🤒 Krank", "😰 Stress", "💊 Medikament",
)
