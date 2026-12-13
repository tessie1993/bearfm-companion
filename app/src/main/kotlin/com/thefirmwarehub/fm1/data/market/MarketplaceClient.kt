package com.thefirmwarehub.fm1.data.market

import com.thefirmwarehub.fm1.BuildConfig
import com.thefirmwarehub.fm1.domain.model.Firmware
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Our own marketplace hosting: the API the hub (and this app's own server)
 * serves. Deliberately plain HttpURLConnection — no client dependency to keep
 * the protocol auditable.
 *
 *   GET  catalog/fm1.json      -> the firmware catalogue
 *   GET  <firmware.url>        -> a .fwsc package (DownloadWorker)
 *   POST publish/recipe        -> a Workbench build, for our own firmware
 */
@Serializable
data class CatalogFile(
    @SerialName("catalogVersion") val version: String = "",
    val firmwares: List<Firmware> = emptyList(),
)

class MarketplaceClient(private val json: Json) {

    private val defaultUrl = BuildConfig.MARKETPLACE_URL

    suspend fun catalog(baseUrl: String = defaultUrl): Result<List<Firmware>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = URL(join(baseUrl, "catalog/fm1.json"))
                val body = httpGet(url) ?: error("empty response")
                json.decodeFromString(CatalogFile.serializer(), body).firmwares
            }
        }

    suspend fun publishRecipe(baseUrl: String = defaultUrl, fileName: String, body: String): Result<Boolean> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = URL(join(baseUrl, "publish/recipe"))
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("X-Package-Name", fileName)
                    connectTimeout = 20_000
                    readTimeout = 60_000
                }
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val ok = conn.responseCode in 200..299
                conn.disconnect()
                ok
            }
        }

    /** Downloads [url] to [target], reporting bytes for progress. Returns the byte count. */
    suspend fun download(url: String, target: File, progress: suspend (Long, Long) -> Unit): Long =
        withContext(Dispatchers.IO) {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 60_000
            }
            conn.inputStream.use { input ->
                target.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        total += n
                        progress(total, conn.contentLengthLong.coerceAtLeast(-1))
                    }
                    out.flush()
                    total
                }
            }.also { conn.disconnect() }
        }

    private fun httpGet(url: URL): String? {
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 30_000
        }
        return try {
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        fun join(base: String, path: String): String =
            base.trimEnd('/') + "/" + path.trimStart('/')
    }
}