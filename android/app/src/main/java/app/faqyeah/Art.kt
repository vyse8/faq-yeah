package app.faqyeah

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONObject
import java.io.File
import java.io.InputStream

/**
 * Box art, fetched once and then kept on the device. Known games come from libretro's public thumbnail library on
 * GitHub, the collection RetroArch uses and the one covers.txt lists. Anything else is looked up on Wikipedia, whose API is open to apps that say who they are.
 */
class Art(private val c: Context, private val covers: String = "https://raw.githubusercontent.com/libretro-thumbnails", private val wiki: String = "https://en.wikipedia.org") {
    /** Path is "art/<console>/<file>" or "wiki/<game>", as made by covers.js. Null means there is no picture to be had. */
    fun get(path: String): InputStream? {
        val dir = File(c.filesDir, "covers").apply { mkdirs() }; val f = File(dir, hash(path) + ".jpg")
        if (!f.exists()) {
            val none = File(dir, hash(path) + ".none"); if (none.exists() && System.currentTimeMillis() - none.lastModified() < 7 * 86_400_000L) return null
            val b = try { synchronized(lock(path)) { if (f.exists()) return f.inputStream(); load(path) } } catch (e: Net.Status) { if (e.code == 404) null else return null } catch (e: Exception) { return null }      // offline: ask again next time
            if (b == null) { none.writeText(""); return null }
            val t = File(dir, f.name + System.nanoTime()); t.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 88, it) }; t.renameTo(f)
        }
        return f.inputStream()
    }
    private fun load(path: String): Bitmap? {
        val url = when {
            path.startsWith("art/") -> { val (sys, name) = path.removePrefix("art/").split('/', limit = 2); if ('/' in name || sys.startsWith('.')) return null; "$covers/${seg(sys.replace(' ', '_'))}/HEAD/Named_Boxarts/${seg(name)}.png" }
            path.startsWith("wiki/") -> page(path.removePrefix("wiki/")) ?: return null
            else -> return null
        }
        val b = Net.bytes(url, 8_000_000); val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeByteArray(b, 0, b.size, o)
        val big = maxOf(o.outWidth, o.outHeight); if (big <= 0) return null
        val raw = BitmapFactory.decodeByteArray(b, 0, b.size, BitmapFactory.Options().apply { inSampleSize = Integer.highestOneBit(maxOf(1, big / 520)) }) ?: return null
        // JPEG has no see-through parts, so put the box on white first.
        return Bitmap.createBitmap(raw.width, raw.height, Bitmap.Config.ARGB_8888).also { android.graphics.Canvas(it).run { drawColor(-1); drawBitmap(raw, 0f, 0f, null) } }
    }
    private fun page(game: String): String? {
        val o = JSONObject(Net.text("$wiki/w/api.php?format=json&formatversion=2&action=query&generator=search&gsrlimit=6&prop=pageimages%7Cdescription&piprop=thumbnail&pithumbsize=480&pilicense=any&gsrsearch=" + Net.enc("$game video game")))
        if (o.has("error")) throw java.io.IOException("Wikipedia is busy")      // so it is asked again another time
        return Logic.wikiCover(o, game)
    }
    private fun seg(s: String) = Net.enc(s).replace("+", "%20")
    private fun hash(s: String) = java.security.MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).take(12).joinToString("") { "%02x".format(it) }
    private companion object { val locks = Array(16) { Any() }; fun lock(p: String) = locks[(p.hashCode() and 15)] }
}
