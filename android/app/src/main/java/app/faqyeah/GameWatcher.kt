package app.faqyeah

import android.content.Context
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/** While the reader is on screen, asks RetroArch and RetroAchievements what is being played. Both are optional. */
class GameWatcher(private val c: Context, private val tell: (String, Any) -> Unit) {
    private var pool: ScheduledExecutorService? = null
    private var said = mutableMapOf<String, String>()
    private var lastId = 0

    fun start() {
        if (pool != null) return
        pool = Executors.newScheduledThreadPool(2).apply {
            scheduleWithFixedDelay({ if (on()) runCatching { retroArch() } }, 1, 4, TimeUnit.SECONDS)
            scheduleWithFixedDelay({ if (on()) achievements() }, 2, 30, TimeUnit.SECONDS)
        }
    }
    fun stop() { pool?.shutdownNow(); pool = null }
    /** Say everything again: the page has just loaded and heard none of it. */
    @Synchronized fun repeat() { lastId = 0; said.clear() }
    fun signedIn() { repeat(); pool?.execute { achievements() } }
    private fun on() = c.prefs.getBoolean("follow", true)
    @Synchronized private fun once(type: String, key: String, value: String) { if (said[type + key] == value) return; said[type + key] = value; tell(type, if (key.isEmpty()) value else JSONObject().put(key, value)) }

    private fun retroArch() = DatagramSocket().use { s ->
        s.soTimeout = 700
        val q = "GET_STATUS".toByteArray(); s.send(DatagramPacket(q, q.size, InetAddress.getByName("127.0.0.1"), 55355))
        val p = DatagramPacket(ByteArray(4096), 4096)
        try {
            s.receive(p); val now = Logic.retroArch(String(p.data, 0, p.length))
            once("link", "retro", now?.let { "playing " + it.game } ?: "connected, no game open"); now?.let { once("game", "", it.game) }
        } catch (e: SocketTimeoutException) { once("link", "retro", "not found yet") }
    }

    private fun achievements() {
        val user = c.prefs.getString("raUser", "").orEmpty(); val key = c.prefs.getString("raKey", "").orEmpty(); if (user.isEmpty() || key.isEmpty()) return
        try {
            val (id, where) = Logic.profile(get("API_GetUserProfile.php", user, key))
            if (id != 0 && id != lastId) { val t = JSONObject(get("API_GetGame.php", user, key, id)).let { it.optString("Title", it.optString("GameTitle")) }; lastId = id; if (t.isNotEmpty()) once("game", "", t) }
            if (where.isNotEmpty()) once("place", "", where)
            once("link", "ra", "connected as $user")
        } catch (e: Denied) { once("link", "ra", "that username and key were not accepted") } catch (e: Exception) { once("link", "ra", "no connection right now") }
    }
    private class Denied : Exception()
    private fun get(call: String, user: String, key: String, game: Int = 0): String {
        val e = { s: String -> URLEncoder.encode(s, "UTF-8") }
        val h = URL("https://retroachievements.org/API/$call?u=${e(user)}&y=${e(key)}" + if (game != 0) "&i=$game" else "").openConnection() as HttpURLConnection
        h.connectTimeout = 8000; h.readTimeout = 12000; h.setRequestProperty("User-Agent", "FAQYeah/${BuildConfig.VERSION_NAME}")
        try { if (h.responseCode == 401 || h.responseCode == 403) throw Denied(); return h.inputStream.bufferedReader().readText() } finally { h.disconnect() }
    }
}
