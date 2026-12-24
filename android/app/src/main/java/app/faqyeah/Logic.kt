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

    /** One poll of RetroAchievements: the last game's ID and the location text. */
    fun profile(json: String): Pair<Int, String> { val o = JSONObject(json); return o.optInt("LastGameID") to (if (o.isNull("RichPresenceMsg")) "" else o.optString("RichPresenceMsg")) }
}
