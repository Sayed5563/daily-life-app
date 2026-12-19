package app.dailylife.programme

import java.io.ByteArrayOutputStream
import java.io.InputStream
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
            connection.inputStream.use { readBounded(it, MAX_BYTES) }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        } finally {
            connection?.disconnect()
        }
    }

    /** Reads [input] as UTF-8 text; null if it holds more than [maxBytes] bytes. Avoids API 33 stream helpers. */
    internal fun readBounded(input: InputStream, maxBytes: Int): String? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            total += n
            if (total > maxBytes) return null
            out.write(buffer, 0, n)
        }
        return String(out.toByteArray(), Charsets.UTF_8)
    }
}
