package de.neonhealth

import de.neonhealth.platform.BandFace
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.imageio.ImageIO
import kotlin.test.*

class CoreNeonTest {
    @Test
    fun packagedBandFileHasValidOffsetsAndPreview() {
        val bytes = checkNotNull(javaClass.getResourceAsStream("/watchfaces/core-neon.bin")).use { it.readBytes() }
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        fun word(offset: Int) = buffer.getShort(offset).toInt() and 0xffff
        assertEquals(2, word(0))
        val index = 16 + word(2)
        val images = index + word(4)
        assertEquals(bytes.size, images + buffer.getInt(8))
        assertEquals(0, word(4) % 8)
        val config = bytes.decodeToString(16, index)
        assertContains(config, "Core Neon")
        assertContains(config, "HWHD07")
        var next = 8
        for (offset in index until images step 8) {
            assertEquals(next, buffer.getInt(offset))
            val length = buffer.getInt(offset + 4)
            assertTrue(length >= 8 && length <= bytes.size - images - next)
            val width = word(images + next + 4)
            val height = word(images + next + 6)
            assertTrue(width in 1..194 && height in 1..368)
            if (offset == index) assertEquals(126 to 238, width to height)
            next += length
        }
        assertEquals(bytes.size, images + next)
        val preview = ImageIO.read(checkNotNull(javaClass.getResource("/watchfaces/core-neon.jpg")))
        assertEquals(506 to 960, preview.width to preview.height)
    }

    @Test
    fun onlyBundledFaceCanBeInstalledByPendingRequest() {
        for (id in listOf(BandFace.HACKER, BandFace.NEON)) {
            val face = BandFace(id)
            face.pendingUntil.value = 100
            assertNull(face.reply("probe", "SWITCHING", 10))
            assertEquals(if (id == BandFace.NEON) "neon:probe" else null, face.reply("probe", "MISSING", 20))
            assertNull(face.reply("probe", "MISSING", 21))
            face.pendingUntil.value = 100
            assertNull(face.reply("probe", "INSTALLED", 100))
        }
    }
}
