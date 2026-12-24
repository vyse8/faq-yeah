package app.faqyeah

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject

/**
 * Whole guidebooks from Wikibooks. Its text is free to copy and its API is open to apps that identify themselves and ask
 * for one thing at a time, so this is the one place FAQ Yeah fetches a full guide by itself. Another MediaWiki site can be
 * added here only once that site has agreed to it.
 */
class Library(private val host: String = "https://en.wikibooks.org") {
    data class Book(val title: String, val pages: List<String>)
    private fun api(q: String) = JSONObject(Net.text("$host/w/api.php?format=json&formatversion=2&$q"))

    /** Books that fit what was typed, closest first, with every page each one has. */
    fun find(game: String): List<Book> {
        val words = Logic.titleWords(game).take(6); if (words.isEmpty()) return emptyList()
        val hits = api("action=query&list=search&srnamespace=0&srlimit=50&srsearch=" + Net.enc(words.joinToString(" ") { "intitle:$it" })).optJSONObject("query")?.optJSONArray("search") ?: return emptyList()
        return Logic.bestTitles((0 until hits.length()).map { hits.getJSONObject(it).getString("title").substringBefore('/') }, game).take(4).map { Book(it, pages(it)) }.filter { it.pages.isNotEmpty() }
    }
    private fun pages(book: String): List<String> {
        val a = api("action=query&generator=allpages&gapnamespace=0&gapfilterredir=nonredirects&gaplimit=200&prop=info&gapprefix=" + Net.enc(book)).optJSONObject("query")?.optJSONArray("pages") ?: return emptyList()
        val sizes = (0 until a.length()).map { a.getJSONObject(it) }.associate { it.getString("title") to it.optInt("length") }.filterKeys { it == book || it.startsWith("$book/") }
        if (sizes.values.sum() < 5000) return emptyList()      // many titles are one-line pointers to another site, not guides
        val all = sizes.keys.filter { (it == book || it.startsWith("$book/")) && !Regex("/(Print(able)? version|Cover|Authors|Contributors|All pages)$", RegexOption.IGNORE_CASE).containsMatchIn(it) }
        // The contents page lists chapters in reading order. Pages it does not mention keep their alphabetical place at the end.
        val order = if (book in all) runCatching { val l = api("action=parse&prop=links&redirects=1&page=" + Net.enc(book)).getJSONObject("parse").getJSONArray("links"); (0 until l.length()).map { l.getJSONObject(it).getString("title") } }.getOrDefault(emptyList()) else emptyList()
        return all.sortedWith(compareBy({ if (it == book) -1 else order.indexOf(it).let { i -> if (i < 0) Int.MAX_VALUE else i } }, { Logic.natural(it) })).take(80)
    }
    /** One HTML document with a heading for each page, pictures included. */
    fun get(book: Book, step: (Int, Int) -> Unit): JSONObject {
        val out = StringBuilder(); var room = 30_000_000
        book.pages.forEachIndexed { i, p ->
            step(i + 1, book.pages.size); if (i > 0) Thread.sleep(400)
            val html = api("action=parse&prop=text&redirects=1&disableeditsection=1&disabletoc=1&page=" + Net.enc(p)).getJSONObject("parse").getString("text")
            out.append("<h1>").append(esc(p.substringAfter('/'))).append("</h1>")
            var n = 0
            out.append(IMG.replace(html) { m ->
                val src = Regex("src=\"([^\"]+)\"").find(m.value)?.groupValues?.get(1)?.replace("&amp;", "&"); val w = Regex("\\bwidth=\"(\\d+)\"").find(m.value)?.groupValues?.get(1)?.toInt() ?: 999
                val url = when { src == null || w < 48 || room <= 0 || n++ > 12 -> null; src.startsWith("//") -> "https:$src"; src.startsWith("/") -> host + src; else -> src }
                val b = url?.takeIf { it.startsWith("https://") || it.startsWith(host) }?.let { runCatching { Net.bytes(it, 3_000_000) }.getOrNull() }; val type = b?.let(Logic::imageType)
                if (b == null || type == null) "" else { room -= b.size; "<img alt=\"\" src=\"data:image/$type;base64,${Base64.encodeToString(b, Base64.NO_WRAP)}\">" }
            })
        }
        out.append("<h1>About this guidebook</h1><p>").append(esc(book.title)).append(", by Wikibooks contributors. Text is under the Creative Commons Attribution-ShareAlike 4.0 license. Pictures may have their own terms. Source: ").append(esc("$host/wiki/${book.title.replace(' ', '_')}")).append("</p>")
        return JSONObject().put("type", "html").put("title", book.title).put("url", "$host/wiki/${book.title.replace(' ', '_')}").put("name", "Guidebook, Wikibooks").put("body", out.toString())
    }
    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    companion object { private val IMG = Regex("<img\\b[^>]*>", RegexOption.IGNORE_CASE); fun answer(query: String, books: List<Book>): JSONObject = JSONObject().put("query", query).put("items", JSONArray(books.map { JSONObject().put("title", it.title).put("pages", it.pages.size) })) }
}
