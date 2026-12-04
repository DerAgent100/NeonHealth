package de.neonhealth.platform

/** Ergebnis des QR-Codes am Band: Bluetooth-Adresse und (falls enthalten) Gerätename. */
data class BandQr(val address: String, val name: String?)

/**
 * Liest die Bluetooth-Adresse aus dem Kopplungs-QR-Code eines Huawei-Bands.
 * Erkennt "AA:BB:CC:DD:EE:FF", "AA-BB-…" und 12 Hex-Zeichen nach "mac=".
 */
fun parseBandQr(text: String): BandQr? {
    val decoded = runCatching { java.net.URLDecoder.decode(text, "UTF-8") }.getOrDefault(text)
    val withSep = Regex("""(?i)\b([0-9a-f]{2}[:-]){5}[0-9a-f]{2}\b""").find(decoded)?.value
    val plain = Regex("""(?i)mac[=:]([0-9a-f]{12})\b""").find(decoded)?.groupValues?.get(1)
    val raw = withSep ?: plain ?: return null
    val hex = raw.replace(":", "").replace("-", "").uppercase()
    val address = hex.chunked(2).joinToString(":")
    val name = Regex("""(?i)(?:^|[?&;])(?:n|name|devicename|dn)=([^&;]+)""").find(decoded)?.groupValues?.get(1)?.trim()
        ?: Regex("""(?i)(HUAWEI|HONOR) [^&;\n]+""").find(decoded)?.value?.trim()
    return BandQr(address, name)
}
