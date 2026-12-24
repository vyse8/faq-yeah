package app.faqyeah

import app.faqyeah.Logic.Screen
import org.junit.Assert.*
import org.junit.Test

class LogicTest {
    @Test fun thorOpensOnTheBottomScreen() = assertEquals(4, Logic.companion(listOf(Screen(0, 1920, 1080, "Built-in Screen"), Screen(4, 1240, 1080, "Built-in Screen"))))
    @Test fun pocketDsOpensOnItsMainScreen() = assertEquals(0, Logic.companion(listOf(Screen(0, 1024, 768, "Built-in Screen"), Screen(2, 1920, 1080, "Built-in Screen"))))
    @Test fun oneScreenOrATvChangesNothing() { assertNull(Logic.companion(listOf(Screen(0, 1080, 2400, "Built-in Screen")))); assertNull(Logic.companion(listOf(Screen(0, 2176, 1812, "Built-in Screen"), Screen(3, 1280, 720, "HDMI Screen")))) }

    @Test fun retroArchReplies() {
        assertEquals(Logic.Playing("game_boy", "Some Game (USA)"), Logic.retroArch("GET_STATUS PLAYING game_boy,Some Game (USA),crc32=1a2b3c4d\n"))
        assertEquals("Legend, The (Europe)", Logic.retroArch("GET_STATUS PAUSED snes,Legend, The (Europe),crc32=0")!!.game)
        assertNull(Logic.retroArch("GET_STATUS CONTENTLESS")); assertNull(Logic.retroArch(""))
    }
    @Test fun guideNames() {
        assertEquals("Some Game" to "FAQ/Walkthrough, gamefaqs.gamespot.com", Logic.names("Some Game - FAQ/Walkthrough - Game Boy Advance - By Someone - GameFAQs", "gamefaqs.gamespot.com", ""))
        assertEquals("Some Game" to "Forest Temple, strategywiki.org", Logic.names("Some Game/Forest Temple \u2014 StrategyWiki | Strategy guide and game reference wiki", "strategywiki.org", ""))
        assertEquals("Mine", Logic.names("Whatever", "x.com", "Mine").first); assertEquals("x.com", Logic.names("", "www.x.com", "").first)
        assertEquals("Some Game", Logic.names("Some Game Walkthrough \u2013 Zelda Dungeon", "www.zeldadungeon.net", "").first)
    }
    @Test fun addressBar() {
        assertEquals("https://strategywiki.org/wiki/X", Logic.address("strategywiki.org/wiki/X")); assertEquals("http://old.site/", Logic.address(" http://old.site/ "))
        assertEquals("https://duckduckgo.com/?q=golden+sun+guide", Logic.address("golden sun guide"))
    }
    @Test fun ads() { assertTrue(Logic.isAd("a.b.doubleclick.net")); assertFalse(Logic.isAd("notdoubleclick.net")); assertFalse(Logic.isAd(null)) }
    @Test fun esdeLog() {
        val head = "Jul 28 15:16:07 Debug:  Scripting::fireEvent(): "
        val start = head + "game-start \"/storage/x/ROMs/gba/Some Game (USA).zip\" \"Some Game\" \"gba\" \"Nintendo Game Boy Advance\"\n"
        assertEquals("Some Game", Logic.esde(head + "game-select \"/a\" \"Other\" \"gba\" \"x\"\n" + start)); assertNull(Logic.esde(start + head + "game-end \"/a\" \"Some Game\" \"gba\" \"x\"\n"))
        assertNull(Logic.esde(start + head + "startup \"\" \"\" \"\" \"\"\n")); assertEquals("Some Game (USA)", Logic.esde(start.replace("\"Some Game\"", "\"\""))); assertNull(Logic.esde("nothing"))
    }
    @Test fun emulatorsAreNotGames() { assertTrue(Logic.isPlayer("com.retroarch.aarch64", "RetroArch")); assertTrue(Logic.isPlayer("org.dolphinemu.dolphinemu", "Dolphin Emulator")); assertTrue(Logic.isPlayer("org.es_de.frontend", "ES-DE")); assertFalse(Logic.isPlayer("com.chucklefish.stardewvalley", "Stardew Valley")) }
    @Test fun bookTitles() {
        val all = listOf("Some Game: The Long Subtitle", "Some Game", "Some Game II", "Other")
        assertEquals("Some Game", Logic.bestTitles(all, "Some Game (USA).zip").first()); assertEquals(listOf("Some Game II"), Logic.bestTitles(all, "some game 2")); assertEquals(listOf("Some Game: The Long Subtitle"), Logic.bestTitles(all, "Long Subtitle"))
        assertEquals(listOf("C 1", "C 2", "C 10"), listOf("C 10", "C 2", "C 1").sortedBy(Logic::natural))
    }
    @Test fun knowsWhenTheScreenHasChanged() { val a = IntArray(1296) { 0xFF203040.toInt() }; val b = a.clone().also { it[5] = -1 }; assertTrue(Logic.alike(a, b)); assertFalse("a new word is news", Logic.alike(a, IntArray(1296) { if (it in 300..308) -1 else a[it] })); assertFalse(Logic.alike(a, IntArray(3))) }
    @Test fun findsPatchesOfText() {
        val w = 40; val h = 20; val m = FloatArray(w * h); for (y in 3..7) for (x in 5..20) m[y * w + x] = .9f; for (y in 12..16) for (x in 25..36) m[y * w + x] = .8f; m[0] = .9f
        val p = Logic.patches(m, w, h); assertEquals("a lone speck is not text", 2, p.size); assertTrue(p[0][0] < 5 && p[0][2] > 21 && p[1][1] < 12)
    }
    @Test fun turnsScoresIntoWords() {
        val keys = listOf("", "H", "i", " "); fun row(k: Int, v: Float = .9f) = FloatArray(4) { if (it == k) v else (1 - v) / 3 }.toList()
        assertEquals("Hii", Logic.letters((row(1) + row(1) + row(0) + row(2) + row(0) + row(2)).toFloatArray(), 6, 4, keys)); assertNull("guesses are dropped", Logic.letters((row(1, .4f) + row(2, .4f)).toFloatArray(), 2, 4, keys)); assertNull(Logic.letters(row(0).toFloatArray(), 1, 4, keys))
    }
    @Test fun guidebooksReadInOrder() {
        fun a(vararg t: String) = t.joinToString("") { "<a href=\"/wiki/${it.replace(' ', '_').replace("'", "%27")}#top\">x</a>" }
        assertEquals(listOf("B", "B/The Start", "B/Zoo's End", "B/Bosses", "B/Bosses/One", "B/Lost"), Logic.readingOrder("B", linkedMapOf("B" to a("B/The Start", "B/Zoo's End", "Other", "B/Bosses"), "B/Bosses" to a("B/The Start", "B/Bosses/One"), "B/Bosses/One" to "", "B/Lost" to "", "B/The Start" to "", "B/Zoo's End" to "")))
        assertEquals("story before spoilers", listOf("B", "B/Chapter 1", "B/Chapter 2", "B/Chapter 3", "B/Chapter 4", "B/Endings"), Logic.readingOrder("B", linkedMapOf("B" to a("B/Endings", "B/Chapter 1", "B/Chapter 2", "B/Chapter 3", "B/Chapter 4"), "B/Endings" to "", "B/Chapter 1" to "", "B/Chapter 2" to "", "B/Chapter 3" to "", "B/Chapter 4" to "")))
    }
    @Test fun updates() {
        fun rel(tag: String, file: String = "FAQ-Yeah.apk") = "{\"tag_name\":\"$tag\",\"assets\":[{\"name\":\"$file\",\"browser_download_url\":\"https://github.com/vyse8/faq-yeah/$tag\"}]}"
        val all = "[${rel("v0.9.0")},${rel("v0.10.0-preview.2")},${rel("v0.10.0-preview.10")},${rel("v0.11.0", "other.apk")}]"
        assertEquals("0.10.0-preview.10", Logic.update(all, "0.10.0-preview.2", "FAQ-Yeah.apk")!!.first); assertNull(Logic.update(all, "0.10.0-preview.10", "FAQ-Yeah.apk")); assertNull(Logic.update(all, "0.10.0", "FAQ-Yeah.apk")); assertNull(Logic.update("[]", "0.1.0", "FAQ-Yeah.apk"))
    }
    @Test fun wikipediaCovers() {
        val o = org.json.JSONObject("""{"query":{"pages":[{"title":"Some Game (film)","index":1,"description":"2010 film","thumbnail":{"source":"no"}},{"title":"Some Game II","index":2,"description":"video game","thumbnail":{"source":"no"}},{"title":"Some Game","index":3,"description":"2024 video game","thumbnail":{"source":"yes"}}]}}""")
        assertEquals("yes", Logic.wikiCover(o, "Some Game")); assertNull(Logic.wikiCover(o, "Another Game")); assertNull(Logic.wikiCover(org.json.JSONObject(), "Some Game"))
    }
    @Test fun goalsList() {
        val o = Logic.goals("""{"Title":"G","ImageBoxArt":"/Images/0123.png","Achievements":{"9":{"ID":9,"Title":"B","DisplayOrder":2,"BadgeName":"77","type":"missable"},"4":{"ID":4,"Title":"A","DisplayOrder":1,"type":null,"DateEarned":"2026-01-01 00:00:00"}}}""")
        assertEquals("0123", o.getString("box")); val l = o.getJSONArray("list"); assertEquals("A", l.getJSONObject(0).getString("t")); assertTrue(l.getJSONObject(0).getBoolean("got")); assertEquals("missable", l.getJSONObject(1).getString("type")); assertFalse(l.getJSONObject(1).getBoolean("got"))
        assertEquals(0, Logic.goals("""{"Title":"G","Achievements":[]}""").getJSONArray("list").length())
    }
    @Test fun answers() {
        assertEquals("Go north.", Ai.gemini("""{"candidates":[{"content":{"parts":[{"text":"hm","thought":true},{"text":"Go north."}]}}]}""")); assertEquals("Hi", Ai.openai("""{"choices":[{"message":{"content":" Hi "}}]}"""))
        assertThrows(Ai.Problem::class.java) { Ai.gemini("{}") }
    }
    @Test fun achievementsProfile() { assertEquals(12 to "In a cave", Logic.profile("""{"LastGameID":12,"RichPresenceMsg":"In a cave"}""")); assertEquals(0 to "", Logic.profile("""{"RichPresenceMsg":null}""")) }
}
