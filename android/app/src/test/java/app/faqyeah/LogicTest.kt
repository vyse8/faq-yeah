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
    @Test fun achievementsProfile() { assertEquals(12 to "In a cave", Logic.profile("""{"LastGameID":12,"RichPresenceMsg":"In a cave"}""")); assertEquals(0 to "", Logic.profile("""{"RichPresenceMsg":null}""")) }
}
