package app.faqyeah

import org.json.JSONObject

/** Decisions with no Android UI in them, kept apart so they can be unit tested. */
object Logic {
    data class Screen(val id: Int, val width: Int, val height: Int, val name: String)

    /**
     * The screen a guide should open on: the smaller of two built-in screens. The Thor's main screen is the top one and
     * the Pocket DS's is the bottom one, so size decides rather than which one Android calls the main screen.
     */
    fun companion(screens: List<Screen>): Int? {
        val own = screens.filterNot { Regex("hdmi|cast|wireless|wifi|tv|displayport", RegexOption.IGNORE_CASE).containsMatchIn(it.name) }
        if (own.size < 2) return null
        return own.minWithOrNull(compareBy({ it.width.toLong() * it.height }, { it.id }))!!.id
    }

    data class Playing(val system: String, val game: String)

    /** Reads "GET_STATUS PLAYING game_boy,Some Game, The,crc32=1a2b3c4d". Game names may contain commas. */
    fun retroArch(reply: String): Playing? {
        val m = Regex("^GET_STATUS (?:PLAYING|PAUSED) (.*)$").find(reply.trim()) ?: return null
        val rest = m.groupValues[1].replace(Regex(",\\s*(?:crc32|romhash)=[0-9a-fA-F]*$"), "")
        val cut = rest.indexOf(','); if (cut < 0) return null
        val game = rest.substring(cut + 1).trim()
        return if (game.isEmpty()) null else Playing(rest.substring(0, cut), game)
    }

    /** Splits a page title such as "Some Game - FAQ/Walkthrough - Game Boy - By A - Site" into a game and a guide name. */
    fun names(title: String, host: String, hint: String): Pair<String, String> {
        val parts = title.split(Regex("\\s+[-\u2013\u2014|:\u00b7]\\s+")).map { it.trim() }.filter { it.isNotEmpty() }
        val first = parts.firstOrNull().orEmpty()
        val site = host.removePrefix("www.")
        val game = hint.ifBlank { first.substringBefore('/').replace(Regex("\\s+(walkthrough|guide|faq|wiki)s?\\b.*$", RegexOption.IGNORE_CASE), "").trim().ifEmpty { site } }
        val kind = parts.drop(1).firstOrNull { Regex("walkthrough|guide|faq|map|manual|chart", RegexOption.IGNORE_CASE).containsMatchIn(it) && it.length < 60 && !it.contains("GameFAQs", true) && !it.contains("wiki", true) }
            ?: first.substringAfter('/', "").ifEmpty { if (first.isNotEmpty() && !first.equals(game, true)) first else "Guide" }
        return game to "$kind, $site"
    }

    /** What to load for something typed in the address bar. */
    fun address(text: String): String {
        val t = text.trim()
        return when {
            Regex("^https?://", RegexOption.IGNORE_CASE).containsMatchIn(t) -> t
            !t.contains(' ') && Regex("^[\\w-]+(\\.[\\w-]+)+(:\\d+)?(/.*)?$").matches(t) -> "https://$t"
            else -> "https://duckduckgo.com/?q=" + java.net.URLEncoder.encode(t, "UTF-8")
        }
    }

    private val ADS = setOf("doubleclick.net", "googlesyndication.com", "googleadservices.com", "adnxs.com", "amazon-adsystem.com", "taboola.com", "outbrain.com", "criteo.com", "criteo.net", "pubmatic.com", "rubiconproject.com", "openx.net", "adsafeprotected.com", "moatads.com", "casalemedia.com", "3lift.com", "sharethrough.com", "teads.tv", "adform.net", "smartadserver.com", "indexww.com", "media.net", "33across.com", "sovrn.com", "lijit.com", "gumgum.com", "connatix.com", "primis.tech", "adthrive.com", "mediavine.com")
    fun isAd(host: String?): Boolean { var h = host?.lowercase() ?: return false; while (true) { if (h in ADS) return true; val i = h.indexOf('.'); if (i < 0) return false; h = h.substring(i + 1) } }

    /** The game ES-DE last started, or null once it ended. Reads the tail of ES-DE's own log. */
    fun esde(log: String): String? {
        val last = Regex("Scripting::fireEvent\\(\\): (game-start|game-end|startup|quit)\\b(.*)").findAll(log).lastOrNull() ?: return null
        if (last.groupValues[1] != "game-start") return null
        val q = Regex("\"((?:[^\"\\\\]|\\\\.)*)\"").findAll(last.groupValues[2]).map { it.groupValues[1].replace("\\\"", "\"") }.toList()
        return (q.getOrNull(1)?.ifBlank { null } ?: q.getOrNull(0)?.substringAfterLast('/')?.substringBeforeLast('.'))?.ifBlank { null }
    }
    private val PLAYERS = Regex("retroarch|dolphin|ppsspp|citra|azahar|lime3ds|yuzu|eden|sudachi|citron|suyu|ryujinx|skyline|melonds|drastic|duckstation|aethersx2|nethersx2|pcsx|redream|flycast|mupen|m64|vita3k|winlator|gamenative|gamehub|cemu|epsxe|mgba|pizza.?boy|my.?boy|snes9x|\\bemu|emulat|es_?de|daijish|cocoon|iisu|pegasus|beacon|launcher|dig\\b|moonlight|steamlink|faqyeah", RegexOption.IGNORE_CASE)
    /** Emulators and launchers count as games to Android, but their own name says nothing about what is being played. */
    fun isPlayer(pkg: String, label: String) = PLAYERS.containsMatchIn(pkg) || PLAYERS.containsMatchIn(label)

    private val ROMAN = mapOf("ii" to "2", "iii" to "3", "iv" to "4", "vi" to "6", "vii" to "7", "viii" to "8", "ix" to "9")
    /** The words that tell one game from another, without region tags, articles or punctuation. */
    fun titleWords(s: String): List<String> = s.lowercase().replace(Regex("[(\\[][^)\\]]*[)\\]]|\\.[a-z0-9]{2,3}$"), "").replace(Regex("['\u2019]"), "").split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() && it !in setOf("the", "a", "an", "of", "and") }.distinct()
    /** Titles holding every word asked for. An exact match comes first, then the ones with the fewest extra words. */
    fun bestTitles(titles: List<String>, asked: String): List<String> {
        fun key(s: String) = titleWords(s).map { ROMAN[it] ?: it }.toSet()
        val want = key(asked)
        return titles.distinct().map { it to key(it) }.filter { it.second.containsAll(want) }.sortedBy { it.second.size - want.size }.map { it.first }
    }
    /**
     * Are two small pictures of the screen the same, give or take a blinking cursor? New dialogue over the same background changes
     * only a few spots, so this counts spots that changed rather than how much the whole picture did.
     */
    fun alike(a: IntArray, b: IntArray): Boolean { if (a.size != b.size) return false; val n = a.indices.count { i -> (0..16 step 8).sumOf { s -> kotlin.math.abs((a[i] shr s and 255) - (b[i] shr s and 255)) } > 36 }; return n <= 3 }
    /** Groups marked pixels that touch into boxes: left, top, right, bottom. Each grows a little, because the marks sit inside the letters. */
    fun patches(map: FloatArray, w: Int, h: Int): List<FloatArray> {
        val seen = BooleanArray(w * h); val todo = IntArray(w * h); val out = mutableListOf<FloatArray>()
        for (start in map.indices) {
            if (seen[start] || map[start] <= .3f) continue
            var n = 0; todo[n++] = start; seen[start] = true; var l = w; var t = h; var r = 0; var b = 0
            while (n > 0) { val p = todo[--n]; val x = p % w; val y = p / w; if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > b) b = y
                for (dy in -1..1) for (dx in -1..1) { val nx = x + dx; val ny = y + dy; if (nx < 0 || ny < 0 || nx >= w || ny >= h) continue; val q = ny * w + nx; if (!seen[q] && map[q] > .3f) { seen[q] = true; todo[n++] = q } } }
            val bw = r - l + 1; val bh = b - t + 1; if (bw < 4 || bh < 4) continue
            var sum = 0f; for (y in t..b) for (x in l..r) sum += map[y * w + x]; if (sum / (bw * bh) < .4f) continue
            val g = bw * bh * 1.6f / (2 * (bw + bh)); out += floatArrayOf(maxOf(0f, l - g), maxOf(0f, t - g), minOf(w.toFloat(), r + 1 + g), minOf(h.toFloat(), b + 1 + g))
        }
        return out
    }
    /** Turns the reading model's scores, one row for each step along the line, into text. Null when it is mostly guessing. */
    fun letters(scores: FloatArray, steps: Int, n: Int, keys: List<String>): String? {
        val s = StringBuilder(); var sure = 0f; var count = 0; var was = 0
        for (i in 0 until steps) { var k = 0; for (j in 1 until n) if (scores[i * n + j] > scores[i * n + k]) k = j; if (k != 0 && k != was) { s.append(keys.getOrElse(k) { "" }); sure += scores[i * n + k]; count++ }; was = k }
        return s.toString().trim().takeIf { it.length > 1 && sure / count > .6f }
    }
    /** Versions as numbers, so 0.10 beats 0.9 and a finished version beats its own previews. */
    fun version(v: String): List<Int> { val m = Regex("(\\d+)\\.(\\d+)(?:\\.(\\d+))?(-\\D*(\\d+)?)?").find(v) ?: return emptyList(); val g = m.groupValues; return listOf(g[1].toInt(), g[2].toInt(), g[3].toIntOrNull() ?: 0, if (g[4].isEmpty()) Int.MAX_VALUE else g[5].toIntOrNull() ?: 0) }
    /** The newest release that has this app's file and is newer than this one: its version and where to get it. */
    fun update(releases: String, mine: String, file: String): Pair<String, String>? {
        val a = org.json.JSONArray(releases); val by = Comparator<List<Int>> { x, y -> x.zip(y).firstOrNull { it.first != it.second }?.let { it.first.compareTo(it.second) } ?: 0 }
        return (0 until a.length()).map { a.getJSONObject(it) }.filter { !it.optBoolean("draft") && version(it.getString("tag_name")).isNotEmpty() }.mapNotNull { r ->
            val l = r.optJSONArray("assets") ?: return@mapNotNull null; (0 until l.length()).map { l.getJSONObject(it) }.firstOrNull { it.getString("name") == file }?.let { r.getString("tag_name") to it.getString("browser_download_url") }
        }.maxWithOrNull { x, y -> by.compare(version(x.first), version(y.first)) }?.takeIf { by.compare(version(it.first), version(mine)) > 0 && it.second.startsWith("https://github.com/vyse8/faq-yeah/") }?.let { it.first.removePrefix("v") to it.second }
    }
    /** The picture on the Wikipedia article that is about this very game, or null. */
    fun wikiCover(answer: JSONObject, game: String): String? {
        val a = answer.optJSONObject("query")?.optJSONArray("pages") ?: return null
        fun key(s: String) = titleWords(java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")).map { ROMAN[it] ?: it }.toSet()
        val want = key(game); if (want.isEmpty()) return null
        return (0 until a.length()).map { a.getJSONObject(it) }.sortedBy { it.optInt("index") }.firstOrNull {
            key(it.getString("title")) == want && (it.optString("description").contains("video game", true) || Regex("\\((\\d{4} )?video game\\)", RegexOption.IGNORE_CASE).containsMatchIn(it.getString("title"))) && it.optJSONObject("thumbnail") != null
        }?.getJSONObject("thumbnail")?.getString("source")
    }
    /**
     * The order a guidebook is meant to be read in: as its contents page links to the chapters, each followed by its own parts.
     * The story comes before the reference pages, which often give the ending away. Pages nothing links to go last.
     */
    fun readingOrder(book: String, pages: Map<String, String>): List<String> {
        val href = Regex("href=\"(?:https://en\\.wikibooks\\.org)?/wiki/([^\"#?]+)")
        fun links(p: String) = href.findAll(pages[p].orEmpty()).map { java.net.URLDecoder.decode(it.groupValues[1].replace("+", "%2B"), "UTF-8").replace('_', ' ').replace("&amp;", "&").replace("&#39;", "'") }.filter { it in pages && it != book }.toList()
        val top = links(book).toSet(); val out = LinkedHashSet<String>(); if (book in pages) out += book
        fun visit(p: String) { if (out.add(p)) links(p).filter { it !in top && it.startsWith("$p/") }.forEach(::visit) }
        top.forEach(::visit); out += pages.keys
        val (story, rest) = out.filter { it != book }.partition { Regex("(^|/)(Walkthrough/.|Chapter \\d)", RegexOption.IGNORE_CASE).containsMatchIn(it) }
        return if (story.size < 4) out.toList() else out.filter { it == book } + story + rest
    }
    /** Pads numbers so that Chapter 2 sorts before Chapter 10. */
    fun natural(s: String) = Regex("\\d+").replace(s) { it.value.padStart(6, '0') }
    fun imageType(b: ByteArray): String? {
        val h = String(b, 0, minOf(12, b.size), Charsets.ISO_8859_1)
        return when { h.startsWith("\u0089PNG") -> "png"; h.startsWith("\u00ff\u00d8\u00ff") -> "jpeg"; h.startsWith("GIF8") -> "gif"; h.startsWith("RIFF") && h.endsWith("WEBP") -> "webp"; else -> null }
    }
    /** RetroAchievements' answer, cut down to what the reader shows. */
    fun goals(json: String): JSONObject {
        val o = JSONObject(json); val a = o.optJSONObject("Achievements"); val list = mutableListOf<JSONObject>()
        a?.keys()?.forEach { k -> list += a.getJSONObject(k) }
        val out = org.json.JSONArray(); list.sortedBy { it.optInt("DisplayOrder") }.forEach { x -> out.put(JSONObject().put("id", x.optInt("ID")).put("t", x.optString("Title")).put("d", x.optString("Description")).put("p", x.optInt("Points")).put("b", x.optString("BadgeName")).put("type", if (x.isNull("type")) x.optString("Type").takeIf { !x.isNull("Type") }.orEmpty() else x.optString("type")).put("got", x.optString("DateEarned").let { it.isNotEmpty() && it != "null" })) }
        return JSONObject().put("title", o.optString("Title")).put("box", Regex("/Images/(\\d+)\\.").find(o.optString("ImageBoxArt"))?.groupValues?.get(1).orEmpty()).put("list", out)
    }

    /** One poll of RetroAchievements: the last game's ID and the location text. */
    fun profile(json: String): Pair<Int, String> { val o = JSONObject(json); return o.optInt("LastGameID") to (if (o.isNull("RichPresenceMsg")) "" else o.optString("RichPresenceMsg")) }
}
