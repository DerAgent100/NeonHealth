package de.neonhealth.osc

import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.ByteBuffer

/** Minimaler OSC-1.0-Encoder (genug für VRChat). */
object Osc {
    fun message(address: String, vararg args: Any): ByteArray {
        val out = ByteArrayOutputStream()
        writeString(out, address)
        val tags = StringBuilder(",")
        for (a in args) tags.append(
            when (a) {
                is Int -> 'i'
                is Float, is Double -> 'f'
                is String -> 's'
                is Boolean -> if (a) 'T' else 'F'
                else -> error("Nicht unterstützter OSC-Typ: ${a::class}")
            }
        )
        writeString(out, tags.toString())
        for (a in args) when (a) {
            is Int -> out.write(ByteBuffer.allocate(4).putInt(a).array())
            is Float -> out.write(ByteBuffer.allocate(4).putFloat(a).array())
            is Double -> out.write(ByteBuffer.allocate(4).putFloat(a.toFloat()).array())
            is String -> writeString(out, a)
            is Boolean -> Unit
        }
        return out.toByteArray()
    }

    private fun writeString(out: ByteArrayOutputStream, s: String) {
        val b = s.toByteArray(Charsets.UTF_8)
        out.write(b)
        val pad = 4 - (b.size % 4)
        repeat(pad) { out.write(0) }
    }
}

/** Sendet UDP-Pakete (OSC oder Live-Relay). */
class UdpSender {
    private val socket by lazy { DatagramSocket() }

    fun send(host: String, port: Int, bytes: ByteArray) {
        val addr = InetAddress.getByName(host)
        socket.send(DatagramPacket(bytes, bytes.size, addr, port))
    }
}
