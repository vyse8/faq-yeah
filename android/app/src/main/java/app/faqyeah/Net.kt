package app.faqyeah

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** The app's own requests, as opposed to the browser's. Always says who it is. */
object Net {
    class Status(val code: Int, val body: String) : IOException("HTTP $code")
    val AGENT = "FAQYeah/${BuildConfig.VERSION_NAME} (https://github.com/vyse8/faq-yeah)"
    fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    fun bytes(url: String, max: Int = 12_000_000): ByteArray = open(url).run { try { check(); inputStream.use { it.readUpTo(max) } } finally { disconnect() } }
    fun text(url: String): String = String(bytes(url))
    fun post(url: String, json: String, headers: Map<String, String>): String = open(url).run {
        try { requestMethod = "POST"; doOutput = true; readTimeout = 90_000; setRequestProperty("Content-Type", "application/json"); headers.forEach { (k, v) -> setRequestProperty(k, v) }
            outputStream.use { it.write(json.toByteArray()) }; check(); inputStream.use { String(it.readUpTo(4_000_000)) } } finally { disconnect() }
    }
    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = 10_000; readTimeout = 25_000; setRequestProperty("User-Agent", AGENT) }
    private fun HttpURLConnection.check() { val c = responseCode; if (c !in 200..299) throw Status(c, runCatching { errorStream?.use { String(it.readUpTo(20_000)) } }.getOrNull().orEmpty()) }
    private fun java.io.InputStream.readUpTo(max: Int): ByteArray { val o = java.io.ByteArrayOutputStream(); val b = ByteArray(16384); while (true) { val n = read(b); if (n < 0) break; o.write(b, 0, n); if (o.size() > max) throw IOException("too large") }; return o.toByteArray() }
}
