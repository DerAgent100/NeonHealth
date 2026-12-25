package de.neonhealth

import de.neonhealth.data.DemoData
import de.neonhealth.data.Merge
import de.neonhealth.data.Store
import de.neonhealth.domain.Analytics
import de.neonhealth.domain.Metric
import de.neonhealth.model.*
import de.neonhealth.osc.Osc
import de.neonhealth.sync.Crypto
import de.neonhealth.sync.WrongPasswordException
import de.neonhealth.ui.eingabe.parseQuickText
import de.neonhealth.ui.start.freshAt
import java.nio.ByteBuffer
import java.nio.file.Files
import java.time.LocalDate
import kotlin.test.*

class PulseTileTest {
    @Test
    fun lastStoredPulseSurvivesWithoutLiveStream() {
        val samples = listOf(HrPoint(2000, 73), HrPoint(1000, 99))
        assertEquals(samples.first(), de.neonhealth.ui.start.displayedPulse(null, samples))
        val live = de.neonhealth.platform.LiveHr(82, 3000, "BLE")
        assertTrue(live.freshAt(12_999))
        assertFalse(live.freshAt(13_000))
        assertFalse(live.copy(source = "Band (automatische Messung)").freshAt(3001))
        assertEquals(HrPoint(3000, 82), de.neonhealth.ui.start.displayedPulse(live, samples))
        assertNull(de.neonhealth.ui.start.displayedPulse(null, emptyList()))
    }
}

class CryptoTest {
    @Test
    fun roundtrip() {
        val data = DemoData.build(days = 10)
        val blob = Crypto.pack(data, "geheimes-passwort")
        assertEquals(data, Crypto.unpack(blob, "geheimes-passwort"))
    }

    @Test
    fun wrongPasswordFails() {
        val blob = Crypto.pack(SyncData(), "richtig123")
        assertFailsWith<WrongPasswordException> { Crypto.unpack(blob, "falsch1234") }
    }

    @Test
    fun ciphertextDiffersEachTime() {
        val a = Crypto.pack(SyncData(), "pw123456")
        val b = Crypto.pack(SyncData(), "pw123456")
        assertFalse(a.contentEquals(b), "Salt/IV müssen zufällig sein")
    }
}

class MergeTest {
    private fun e(id: String, v: Double, at: Long, deleted: Boolean = false) =
        Entry(id, EntryType.WATER, 0, v, updatedAt = at, deleted = deleted)

    @Test
    fun newerWins() {
        val a = SyncData(entries = listOf(e("1", 100.0, 10), e("2", 200.0, 50)))
        val b = SyncData(entries = listOf(e("1", 999.0, 20), e("2", 0.0, 40), e("3", 300.0, 5)))
        val m = Merge.merge(a, b).entries.associateBy { it.id }
        assertEquals(999.0, m["1"]!!.value)
        assertEquals(200.0, m["2"]!!.value)
        assertEquals(300.0, m["3"]!!.value)
    }

    @Test
    fun deletionSpreads() {
        val a = SyncData(entries = listOf(e("1", 100.0, 10)))
        val b = SyncData(entries = listOf(e("1", 100.0, 30, deleted = true)))
        assertTrue(Merge.merge(a, b).entries.single().deleted)
        assertTrue(Merge.merge(b, a).entries.single().deleted)
    }

    @Test
    fun mergeIsSymmetricForIds() {
        val x = DemoData.build(5, seed = 1)
        val y = DemoData.build(5, seed = 2)
        assertEquals(Merge.merge(x, y).entries.map { it.id }.toSet(), Merge.merge(y, x).entries.map { it.id }.toSet())
    }
}

class StoreTest {
    @Test
    fun persistsAndReloads() {
        val dir = Files.createTempDirectory("neon-test").toFile()
        val s1 = Store(dir)
        s1.addEntry(EntryType.WATER, 250.0)
        s1.toggleTag(LocalDate.now(), "🎮 VR")
        val s2 = Store(dir)
        assertEquals(1, s2.data.value.entries.count { it.type == EntryType.WATER })
        assertEquals(listOf("🎮 VR"), s2.tagsFor(LocalDate.now()))
        assertEquals(s1.settings.value.deviceId, s2.settings.value.deviceId)
        assertTrue(s2.data.value.goals.isNotEmpty(), "Standard-Ziele vorhanden")
        dir.deleteRecursively()
    }
}

class OscTest {
    @Test
    fun intMessageLayout() {
        val b = Osc.message("/avatar/parameters/HR", 96)
        // Adresse (21 Zeichen + Null -> 24), ",i" + 2 Null -> 4, Int -> 4
        assertEquals(32, b.size)
        assertEquals("/avatar/parameters/HR", String(b, 0, 21))
        assertEquals(",i", String(b, 24, 2))
        assertEquals(96, ByteBuffer.wrap(b, 28, 4).int)
    }

    @Test
    fun boolHasNoPayload() {
        val t = Osc.message("/avatar/parameters/isHRBeat", true)
        val f = Osc.message("/avatar/parameters/isHRBeat", false)
        assertEquals(t.size, f.size)
        assertTrue(String(t).contains(",T"))
        assertTrue(String(f).contains(",F"))
        assertEquals(0, t.size % 4)
    }

    @Test
    fun chatboxMessage() {
        val b = Osc.message("/chatbox/input", "♥ 96 bpm", true, false)
        assertEquals(0, b.size % 4)
        assertTrue(String(b, Charsets.UTF_8).contains(",sTF"))
    }
}

class AnalyticsTest {
    @Test
    fun sleepScoreRange() {
        val a = Analytics(SyncData())
        val perfect = HealthDay("2026-01-01", sleepMin = 480, deepMin = 100, remMin = 110, lightMin = 270, awakeMin = 0, updatedAt = 0)
        val bad = HealthDay("2026-01-02", sleepMin = 240, deepMin = 10, remMin = 10, lightMin = 220, awakeMin = 60, updatedAt = 0)
        assertEquals(100, a.sleepScore(perfect))
        assertTrue(a.sleepScore(bad)!! < 50)
        assertNull(a.sleepScore(HealthDay("x", updatedAt = 0)))
    }

    @Test
    fun demoDataProducesInsightsAndEffects() {
        val a = Analytics(DemoData.build())
        val today = LocalDate.now()
        assertNotNull(a.average(Metric.SLEEP, today.minusDays(6), today))
        assertTrue(a.tagEffects(Metric.SLEEP, today).isNotEmpty())
        assertEquals(12, a.monthlyAverages(Metric.STEPS, today.year).size)
    }

    @Test
    fun correlationOfIdenticalSeriesIsOne() {
        val a = Analytics(SyncData())
        val s = listOf(1.0, 2.0, 3.0, 4.0, 5.0, null, 7.0)
        assertEquals(1.0, a.correlation(s, s)!!, 1e-9)
    }
}

class QuickTextTest {
    @Test
    fun parsesWaterAndWeight() {
        assertEquals(EntryType.WATER to (500.0 to null), parseQuickText("0,5 L Wasser").single())
        assertEquals(EntryType.WATER to (300.0 to null), parseQuickText("300 ml").single())
        assertEquals(EntryType.WEIGHT to (78.4 to null), parseQuickText("heute 78,4 kg").single())
        assertEquals(EntryType.NOTE, parseQuickText("Gut geschlafen").single().first)
    }
}

class BandQrTest {
    @Test
    fun parsesCommonFormats() {
        val a = de.neonhealth.platform.parseBandQr("https://example.invalid/pair?mac=AA:BB:CC:DD:12:35&n=HUAWEI%20Band%208-235")!!
        assertEquals("AA:BB:CC:DD:12:35", a.address)
        assertEquals("HUAWEI Band 8-235", a.name)
        assertEquals("A1:B2:C3:D4:E5:F6", de.neonhealth.platform.parseBandQr("x;mac=a1b2c3d4e5f6;y")!!.address)
        assertEquals("01:02:03:04:05:06", de.neonhealth.platform.parseBandQr("01-02-03-04-05-06")!!.address)
        assertNull(de.neonhealth.platform.parseBandQr("kein code"))
    }
}
