package app.faqyeah

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Process
import android.provider.DocumentsContract
import org.json.JSONObject
import java.io.FileInputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/** While the reader is on screen, works out what is being played: RetroArch, ES-DE, RetroAchievements and Android itself. All optional. */
class GameWatcher(private val c: Context, private val tell: (String, Any) -> Unit) {
    private var pool: ScheduledExecutorService? = null
    private var said = mutableMapOf<String, String>()
    private var lastId = 0

    fun start() {
        if (pool != null) return
        pool = Executors.newScheduledThreadPool(3).apply {
            scheduleWithFixedDelay({ if (on()) runCatching { retroArch() } }, 1, 4, TimeUnit.SECONDS)
            scheduleWithFixedDelay({ if (on()) { runCatching { esde() }; runCatching { androidGame() } } }, 1, 3, TimeUnit.SECONDS)
            scheduleWithFixedDelay({ if (on()) achievements() }, 2, 30, TimeUnit.SECONDS)
        }
    }
    fun stop() { pool?.shutdownNow(); pool = null }
    /** Say everything again: the page has just loaded and heard none of it. */
    @Synchronized fun repeat() { lastId = 0; said.clear() }
    fun signedIn() { repeat(); pool?.execute { achievements() } }
    private fun on() = c.prefs.getBoolean("follow", true)
    @Synchronized private fun once(type: String, key: String, value: String) { if (said[type + key] == value) return; said[type + key] = value; tell(type, if (key.isEmpty()) value else JSONObject().put(key, value)) }

    /** The last source to see a new game wins. Hearing the same game again from the same source says nothing. */
    @Synchronized private fun game(name: String, via: String) { if (said["game$via"] == name) return; said["game$via"] = name; tell("game", JSONObject().put("name", name).put("via", via)) }

    /** Reads the end of ES-DE's log through the folder the person chose. No broad storage permission is needed. */
    private fun esde() {
        val tree = Uri.parse(c.prefs.getString("esde", null) ?: return); val root = DocumentsContract.getTreeDocumentId(tree)
        val text = listOf("/logs/es_log.txt", "/es_log.txt", "/ES-DE/logs/es_log.txt").firstNotNullOfOrNull { path -> runCatching { c.contentResolver.openFileDescriptor(DocumentsContract.buildDocumentUriUsingTree(tree, root.trimEnd('/') + path), "r")?.use { fd -> FileInputStream(fd.fileDescriptor).use { f -> val n = f.channel.size(); f.channel.position(maxOf(0, n - 200_000)); String(f.readBytes()) } } }.getOrNull() }
        if (text == null) { once("link", "esde", "no log found in that folder"); return }
        val g = Logic.esde(text); once("link", "esde", when { g != null -> "playing $g"; "Scripting::fireEvent" in text -> "connected, no game open"; else -> "connected, but Debug Mode or Custom Event Scripts is off in ES-DE" })
        if (g != null) game(g, "ES-DE") else synchronized(this) { said.remove("gameES-DE") }
    }

    private var seenTo = 0L
    /** The Android game in front, for games installed as apps. */
    private fun androidGame() {
        if (!usageAllowed(c)) return
        val now = System.currentTimeMillis(); val ev = (c.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager).queryEvents(if (seenTo == 0L) now - 3_600_000 else seenTo - 2000, now); seenTo = now
        var pkg: String? = null; val e = UsageEvents.Event()
        while (ev.getNextEvent(e)) @Suppress("DEPRECATION") if (e.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND && e.packageName != c.packageName) pkg = e.packageName
        val app = runCatching { c.packageManager.getApplicationInfo(pkg ?: return, 0) }.getOrNull() ?: return
        @Suppress("DEPRECATION") if (app.category != ApplicationInfo.CATEGORY_GAME && app.flags and ApplicationInfo.FLAG_IS_GAME == 0) return
        val label = c.packageManager.getApplicationLabel(app).toString(); if (!Logic.isPlayer(app.packageName, label)) game(label, "Android")
    }

    /** Goals for the last game played, for the Goals tab. */
    fun goals() = pool?.execute {
        val user = c.prefs.getString("raUser", "").orEmpty(); val key = c.prefs.getString("raKey", "").orEmpty(); if (user.isEmpty() || key.isEmpty()) return@execute
        runCatching { val (id, _) = Logic.profile(get("API_GetUserProfile.php", user, key)); if (id != 0) tell("ach", Logic.goals(get("API_GetGameInfoAndUserProgress.php", user, key, id, "g"))) }.onFailure { tell("toast", "RetroAchievements could not be reached.") }
    }

    private fun retroArch() = DatagramSocket().use { s ->
        s.soTimeout = 700
        val q = "GET_STATUS".toByteArray(); s.send(DatagramPacket(q, q.size, InetAddress.getByName("127.0.0.1"), 55355))
        val p = DatagramPacket(ByteArray(4096), 4096)
        try {
            s.receive(p); val now = Logic.retroArch(String(p.data, 0, p.length))
            once("link", "retro", now?.let { "playing " + it.game } ?: "connected, no game open"); now?.let { game(it.game, "RetroArch") }
        } catch (e: SocketTimeoutException) { once("link", "retro", "not found yet") }
    }

    private fun achievements() {
        val user = c.prefs.getString("raUser", "").orEmpty(); val key = c.prefs.getString("raKey", "").orEmpty(); if (user.isEmpty() || key.isEmpty()) return
        try {
            val (id, where) = Logic.profile(get("API_GetUserProfile.php", user, key))
            if (id != 0 && id != lastId) { val t = JSONObject(get("API_GetGame.php", user, key, id)).let { it.optString("Title", it.optString("GameTitle")) }; lastId = id; if (t.isNotEmpty()) game(t, "RetroAchievements") }
            if (where.isNotEmpty()) once("place", "", where)
            once("link", "ra", "connected as $user")
        } catch (e: Denied) { once("link", "ra", "that username and key were not accepted") } catch (e: Exception) { once("link", "ra", "no connection right now") }
    }
    private class Denied : Exception()
    private fun get(call: String, user: String, key: String, game: Int = 0, param: String = "i"): String {
        try { return Net.text("https://retroachievements.org/API/$call?u=${Net.enc(user)}&y=${Net.enc(key)}" + if (game != 0) "&$param=$game" else "") }
        catch (e: Net.Status) { if (e.code == 401 || e.code == 403) throw Denied(); throw e }
    }

    companion object {
        fun usageAllowed(c: Context): Boolean { val o = c.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            @Suppress("DEPRECATION") return o.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName) == AppOpsManager.MODE_ALLOWED }
    }
}
