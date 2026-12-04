package de.neonhealth.sync

import kotlinx.serialization.json.*
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64

class SyncException(message: String) : Exception(message)

/**
 * Abgleich über ein privates GitHub-Repository.
 * Jedes Gerät schreibt nur seine eigene Datei "devices/<geräte-id>.bin" (verschlüsselt),
 * liest die Dateien der anderen Geräte und mischt sie ein. So gibt es keine Schreibkonflikte.
 */
class GitHubSync(private val owner: String, private val repo: String, private val token: String) {

    private data class RemoteFile(val name: String, val sha: String)

    private val base get() = "https://api.github.com/repos/$owner/$repo"

    private fun request(method: String, url: String, body: String? = null, accept: String = "application/vnd.github+json"): Pair<Int, ByteArray> {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 15_000
        c.readTimeout = 30_000
        c.setRequestProperty("Authorization", "Bearer $token")
        c.setRequestProperty("Accept", accept)
        c.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        c.setRequestProperty("User-Agent", "NeonHealth")
        if (body != null) {
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(body.toByteArray()) }
        }
        val code = c.responseCode
        val bytes = (if (code in 200..299) c.inputStream else c.errorStream)?.use { it.readBytes() } ?: ByteArray(0)
        c.disconnect()
        return code to bytes
    }

    private fun check(code: Int, what: String) {
        when {
            code in 200..299 -> Unit
            code == 401 -> throw SyncException("GitHub: Token ungültig oder abgelaufen")
            code == 403 -> throw SyncException("GitHub: Zugriff verweigert ($what) – Token-Rechte prüfen")
            code == 404 -> throw SyncException("GitHub: Repository $owner/$repo nicht gefunden")
            else -> throw SyncException("GitHub: Fehler $code bei $what")
        }
    }

    /** Prüft, ob das Repository existiert. */
    fun repoExists(): Boolean {
        val (code, _) = request("GET", base)
        if (code == 401) throw SyncException("GitHub: Token ungültig oder abgelaufen")
        return code == 200
    }

    /** Legt das Daten-Repository als privates Repo an. */
    fun createRepo() {
        val body = buildJsonObject {
            put("name", repo)
            put("private", true)
            put("description", "NeonHealth – verschlüsselte Gesundheitsdaten (Abgleich)")
            put("auto_init", true)
        }.toString()
        val (code, _) = request("POST", "https://api.github.com/user/repos", body)
        if (code == 422) return // existiert schon
        check(code, "Repo anlegen")
    }

    private fun listDevices(): List<RemoteFile> {
        val (code, bytes) = request("GET", "$base/contents/devices")
        if (code == 404) {
            // Ordner fehlt noch (oder Repo fehlt)
            if (!repoExists()) throw SyncException("GitHub: Repository $owner/$repo nicht gefunden")
            return emptyList()
        }
        check(code, "Dateiliste")
        return Json.parseToJsonElement(bytes.toString(Charsets.UTF_8)).jsonArray.mapNotNull { el ->
            val o = el.jsonObject
            val name = o["name"]?.jsonPrimitive?.content ?: return@mapNotNull null
            if (!name.endsWith(".bin")) return@mapNotNull null
            RemoteFile(name, o["sha"]?.jsonPrimitive?.content ?: "")
        }
    }

    private fun download(name: String): ByteArray {
        val (code, bytes) = request("GET", "$base/contents/devices/$name", accept = "application/vnd.github.raw")
        check(code, "Download $name")
        return bytes
    }

    private fun upload(name: String, content: ByteArray, sha: String?, deviceName: String) {
        val body = buildJsonObject {
            put("message", "Abgleich von $deviceName")
            put("content", Base64.getEncoder().encodeToString(content))
            if (sha != null) put("sha", sha)
        }.toString()
        val (code, _) = request("PUT", "$base/contents/devices/$name", body)
        check(code, "Upload")
    }

    /**
     * Ein kompletter Abgleich.
     * @param ownId Geräte-ID dieses Geräts
     * @param readOthers liefert die entschlüsselten Fremddaten zum Einmischen
     * @param ownBlob liefert die (nach dem Einmischen) verschlüsselten eigenen Daten
     * @return Anzahl der eingemischten anderen Geräte
     */
    fun sync(ownId: String, deviceName: String, readOthers: (ByteArray) -> Unit, ownBlob: () -> ByteArray): Int {
        val files = listDevices()
        val own = "$ownId.bin"
        var merged = 0
        files.filter { it.name != own }.forEach { f ->
            readOthers(download(f.name))
            merged++
        }
        upload(own, ownBlob(), files.firstOrNull { it.name == own }?.sha, deviceName)
        return merged
    }
}
