package app.faqyeah

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.util.concurrent.atomic.AtomicLong

val Context.prefs: SharedPreferences get() = getSharedPreferences("app", Context.MODE_PRIVATE)

/** A folder where the browser and share sheet leave things for the reader to pick up. Each item is a file plus a small ".meta". */
object Inbox {
    private val last = AtomicLong()
    fun dir(c: Context) = File(c.filesDir, "inbox").apply { mkdirs() }
    private fun name(ext: String) = last.updateAndGet { maxOf(it + 1, System.currentTimeMillis()) }.toString() + ext

    fun page(c: Context, body: JSONObject) = put(c, name(".json"), JSONObject().put("kind", "page")) { out -> out.write(body.toString().toByteArray()) }
    fun file(c: Context, title: String, mime: String?, game: String?, input: InputStream) =
        put(c, name(".bin"), JSONObject().put("kind", "file").put("name", title).put("mime", mime ?: "").put("game", game ?: "")) { out -> input.copyTo(out) }

    private fun put(c: Context, name: String, meta: JSONObject, write: (java.io.OutputStream) -> Unit) {
        val f = File(dir(c), name)
        try { f.outputStream().use(write) } catch (e: Exception) { f.delete(); throw e }
        // The meta file is written last, and the reader looks only for those, so it never sees half a download.
        val tmp = File(dir(c), "$name.tmp"); tmp.writeText(meta.put("file", name).toString()); tmp.renameTo(File(dir(c), "$name.meta"))
    }
    fun list(c: Context): String { val a = JSONArray(); dir(c).listFiles { f -> f.name.endsWith(".meta") }.orEmpty().sortedBy { it.name }.forEach { f -> runCatching { a.put(JSONObject(f.readText())) } }; return a.toString() }
    fun done(c: Context, name: String) { if (Regex("\\d+\\.(json|bin)").matches(name)) { File(dir(c), "$name.meta").delete(); File(dir(c), name).delete() } }
}
