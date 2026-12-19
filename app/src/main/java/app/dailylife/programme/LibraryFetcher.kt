package app.dailylife.programme

import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The only network call in the app: a plain GET of the public programme library. Nothing personal is sent. */
object LibraryFetcher {
    const val BASE = "https://raw.githubusercontent.com/Sayed5563/daily-life-app/main/app/src/main/assets/content/"

    private const val TIMEOUT_MS = 10_000
    private const val MAX_BYTES = 2_000_000

    /** The body of [url], or null on any failure or a status other than 200. */
    suspend fun get(url: String): String? = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                requestMethod = "GET"
                instanceFollowRedirects = false
                useCaches = false
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return@withContext null
            val bytes = connection.inputStream.use { it.readNBytes(MAX_BYTES + 1) }
            if (bytes.size > MAX_BYTES) null else String(bytes, Charsets.UTF_8)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        } finally {
            connection?.disconnect()
        }
    }
}
