package de.neonhealth.sync

import de.neonhealth.data.NeonJson
import de.neonhealth.model.SyncData
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class WrongPasswordException : Exception("Falsches Passwort oder beschädigte Daten")

/**
 * Ende-zu-Ende-Verschlüsselung für den Abgleich.
 * Format: "NH1" | Salt (16) | IV (12) | AES-256-GCM(gzip(JSON))
 * Schlüssel: PBKDF2-HMAC-SHA256, 120.000 Runden.
 */
object Crypto {
    private val MAGIC = "NH1".toByteArray()
    private const val ITERATIONS = 120_000
    private val random = SecureRandom()
    private val keyCache = HashMap<String, ByteArray>()

    private fun key(password: String, salt: ByteArray): ByteArray {
        val cacheKey = password.hashCode().toString() + ":" + salt.joinToString("") { "%02x".format(it) }
        synchronized(keyCache) { keyCache[cacheKey]?.let { return it } }
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, 256)
        val k = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        synchronized(keyCache) { keyCache[cacheKey] = k }
        return k
    }

    fun encrypt(plain: ByteArray, password: String): ByteArray {
        val salt = ByteArray(16).also { random.nextBytes(it) }
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key(password, salt), "AES"), GCMParameterSpec(128, iv))
        val ct = cipher.doFinal(gzip(plain))
        return MAGIC + salt + iv + ct
    }

    fun decrypt(blob: ByteArray, password: String): ByteArray {
        if (blob.size < 3 + 16 + 12 + 16 || !blob.copyOfRange(0, 3).contentEquals(MAGIC)) throw WrongPasswordException()
        val salt = blob.copyOfRange(3, 19)
        val iv = blob.copyOfRange(19, 31)
        val ct = blob.copyOfRange(31, blob.size)
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key(password, salt), "AES"), GCMParameterSpec(128, iv))
            gunzip(cipher.doFinal(ct))
        } catch (e: Exception) {
            throw WrongPasswordException()
        }
    }

    fun pack(data: SyncData, password: String): ByteArray =
        encrypt(NeonJson.encodeToString(SyncData.serializer(), data).toByteArray(Charsets.UTF_8), password)

    fun unpack(blob: ByteArray, password: String): SyncData =
        NeonJson.decodeFromString(SyncData.serializer(), decrypt(blob, password).toString(Charsets.UTF_8))

    private fun gzip(b: ByteArray): ByteArray = ByteArrayOutputStream().also { o -> GZIPOutputStream(o).use { it.write(b) } }.toByteArray()
    private fun gunzip(b: ByteArray): ByteArray = GZIPInputStream(ByteArrayInputStream(b)).use { it.readBytes() }
}
