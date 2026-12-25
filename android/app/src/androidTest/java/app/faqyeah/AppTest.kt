package app.faqyeah

import android.app.Activity
import android.app.Instrumentation
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.InputDevice
import android.view.KeyEvent
import android.view.PixelCopy
import android.view.WindowManager
import android.webkit.WebView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONTokener
import org.junit.After
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.ServerSocket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Runs on a real Android system. The second-screen tests need a simulated 1240x1080 display, which CI turns on. */
@RunWith(AndroidJUnit4::class)
class AppTest {
    private val ins: Instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = ins.targetContext
    private fun <T> main(f: () -> T): T { var r: Result<T>? = null; ins.runOnMainSync { r = runCatching(f) }; return r!!.getOrThrow() }
    private fun until(what: String, secs: Int = 25, f: () -> Boolean) { val end = System.currentTimeMillis() + secs * 1000; while (System.currentTimeMillis() < end) { if (runCatching(f).getOrDefault(false)) return; Thread.sleep(150) }; fail("Timed out: $what. Screen: ${runCatching { js("document.body.innerText.replace(/\\s+/g,' ').slice(0,500)") }.getOrNull()}") }
    private fun js(code: String, w: WebView = ReaderActivity.current!!.web): String { val l = CountDownLatch(1); var v = "null"; main { w.evaluateJavascript(code) { v = it; l.countDown() } }; assertTrue("page did not answer", l.await(10, TimeUnit.SECONDS)); return (JSONTokener(v).nextValue() ?: "null").toString() }
    private val section get() = js("document.querySelector('#where b').textContent")
    private val screens get() = app.getSystemService(DisplayManager::class.java).displays

    private fun open() { app.startActivity(Intent(app, LauncherActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); until("reader starts") { ReaderActivity.current != null && js("!!window.App") == "true" }; js("App.ready.then(()=>window.up=1)&&0"); until("library loads") { js("window.up") == "1" }}
    private fun sample() { js("App.open('sample',{s:0})&&0"); until("sample opens") { js("App.view+App.playing") == "guideSaltlight" } }
    /** A tiny web server on this device. */
    private fun serve(answer: (String, String) -> Pair<String, ByteArray>): ServerSocket = ServerSocket(0).also { srv -> Thread { runCatching { while (true) { val c = srv.accept(); Thread { runCatching { c.use {
        val r = c.getInputStream().buffered(); fun line(): String { val b = StringBuilder(); while (true) { val x = r.read(); if (x < 0 || x == 10) break; if (x != 13) b.append(x.toChar()) }; return b.toString() }
        val first = line(); var len = 0; while (true) { val h = line(); if (h.isEmpty()) break; if (h.startsWith("Content-Length:", true)) len = h.substringAfter(':').trim().toInt() }; val body = ByteArray(len); var at = 0; while (at < len) { val n = r.read(body, at, len - at); if (n < 0) break; at += n }
        val (type, out) = answer(first.split(' ')[1], String(body)); c.getOutputStream().run { write("HTTP/1.1 200 OK\r\nContent-Type: $type\r\nContent-Length: ${out.size}\r\nConnection: close\r\n\r\n".toByteArray()); write(out); flush() } } } }.start() } } }.start() }
    private fun close() { ReaderActivity.current?.let { a -> main { a.finishAndRemoveTask() }; until("reader closes") { ReaderActivity.current == null } } }
    private fun shot(name: String, a: Activity = ReaderActivity.current!!) {
        Thread.sleep(700); val v = a.window.decorView; val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); val l = CountDownLatch(1)
        PixelCopy.request(a.window, b, { l.countDown() }, Handler(Looper.getMainLooper())); l.await(5, TimeUnit.SECONDS)
        File(app.getExternalFilesDir("shots"), "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun page(game: String, body: String, type: String = "text") = Inbox.page(app, org.json.JSONObject().put("type", type).put("title", game).put("url", "https://t/$game").put("game", game).put("name", "Guide").put("body", body))
    private val two = "x\n\n====================\nFIRST AREA\n====================\n\nGo in.\n\n====================\nSunken Vault\n====================\n\nTake the key.\n"

    @Before fun setUp() { app.prefs.edit().clear().commit(); Inbox.dir(app).listFiles()?.forEach { it.delete() } }
    @After fun tearDown() { runCatching { close() } }

    @Test fun opensOffline() { open(); assertEquals("true", js("App.native")); assertEquals("true", js("document.fonts.check('16px Overpass')")); sample(); assertEquals("Saltlight Harbor", section); shot("reader") }

    @Test fun progressSurvivesRestart() {
        open(); page("Restart Quest", two); main { ReaderActivity.current!!.send("inbox", null) }; until("import") { js("App.playing") == "Restart Quest" && Inbox.list(app) == "[]" }
        js("App.act('next')"); js("document.querySelector('.st').click()"); val at = section; assertEquals("true", js("!!document.querySelector('.st.here')")); js("App.flush().then(ok=>window.kept=String(ok))&&0"); until("library is written") { js("window.kept") == "true" }; close(); open()
        assertEquals(at, section); assertEquals("true", js("!!document.querySelector('.st.here')"))
    }

    @Test fun controllerButtonsReachTheGuide() {
        open(); sample(); val a = ReaderActivity.current!!
        fun press(code: Int) { for (act in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) main { a.dispatchKeyEvent(KeyEvent(0, 0, act, code, 0, 0, 0, 0, 0, InputDevice.SOURCE_GAMEPAD)) } }
        val first = section; press(KeyEvent.KEYCODE_BUTTON_R1); until("R1") { section != first }; press(KeyEvent.KEYCODE_BUTTON_L1); until("L1") { section == first }
        press(KeyEvent.KEYCODE_BUTTON_Y); until("Y opens maps") { js("App.view") == "maps" }; press(KeyEvent.KEYCODE_BUTTON_B); until("B goes back") { js("App.view") == "guide" }
    }

    @Test fun opensOnTheSmallerScreenAndLeavesButtonsWithTheGame() {
        assumeTrue("needs a second display", screens.size > 1); val small = Screens.preferred(app)!!; open(); val a = ReaderActivity.current!!
        assertEquals("on the smaller screen", small, a.screen())
        val flag = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        assertTrue("game keeps the buttons", main { a.window.attributes.flags } and flag != 0); assertEquals("true", js("!!document.querySelector('.pad')")); sample(); shot("second-screen")
        js("document.querySelector('.pad').click()"); until("Pad switches to the guide") { main { a.window.attributes.flags } and flag == 0 }
        js("document.querySelector('.pad').click()"); until("and back") { main { a.window.attributes.flags } and flag != 0 }
        js("Native.typing(true)"); until("typing takes focus") { main { a.window.attributes.flags } and flag == 0 }; js("Native.typing(false)"); until("and returns it") { main { a.window.attributes.flags } and flag != 0 }
        js("Native.move()"); until("moves to the other screen") { ReaderActivity.current.let { it != null && it !== a && it.screen() != small } }
    }

    @Test fun autoPlacementCanBeTurnedOff() { app.prefs.edit().putBoolean("auto", false).commit(); open(); assertEquals(0, ReaderActivity.current!!.screen()) }

    @Test fun followsRetroArch() {
        DatagramSocket(55355).use { s ->
            Thread { runCatching { while (true) { val p = DatagramPacket(ByteArray(64), 64); s.receive(p); val r = "GET_STATUS PLAYING game_boy_advance,Deep Quest (USA),crc32=1a2b3c4d".toByteArray(); s.send(DatagramPacket(r, r.size, p.address, p.port)) } } }.start()
            page("Deep Quest", two); page("Other Game", two.replace("Vault", "Tower")); open(); until("switches to the game's guide") { js("App.playing") == "Deep Quest" }
        }
    }

    @Test fun savesAPageWithItsPictures() {
        val png = java.io.ByteArrayOutputStream().also { o -> Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF3A8478.toInt()) }.compress(Bitmap.CompressFormat.PNG, 100, o) }.toByteArray()
        val text = "Walk north through the trees until you see the old stone well. ".repeat(8)
        val html = "<html><head><title>Paper Kingdom/Castle - Test Wiki</title></head><body><nav>menu</nav><article><h2>Castle</h2><p>$text</p><img src='/map.png' width='300' height='200' alt='Castle map'><h2>Dungeon</h2><p>$text</p></article></body></html>"
        ServerSocket(0).use { srv ->
            Thread { runCatching { while (true) srv.accept().use { c -> val line = c.getInputStream().bufferedReader().readLine().orEmpty(); val isPng = "map.png" in line; val b = if (isPng) png else html.toByteArray(); c.getOutputStream().run { write("HTTP/1.1 200 OK\r\nContent-Type: ${if (isPng) "image/png" else "text/html"}\r\nContent-Length: ${b.size}\r\nConnection: close\r\n\r\n".toByteArray()); write(b); flush() } } } }.start()
            open(); val mon = ins.addMonitor(BrowserActivity::class.java.name, null, false); val url = "http://127.0.0.1:${srv.localPort}/guide"; js("Native.openBrowser('$url','')")
            val b = ins.waitForMonitorWithTimeout(mon, 15000) as BrowserActivity; until("page loads") { js("document.readyState==='complete'&&!!document.querySelector('img').naturalWidth", b.web) == "true" }; shot("browser", b)
            val out = js(app.assets.open("extract.js").bufferedReader().readText(), b.web); val o = org.json.JSONObject(out); assertEquals("html", o.getString("type"))
            main { b.store(o.put("game", "Paper Kingdom").put("name", "Castle"), "test", false) }; until("page is stored") { Inbox.list(app).contains("page") }; main { b.finish() }
        }
        until("guide opens with its picture") { js("!!document.querySelector('.pic img')&&document.querySelector('.pic img').src.startsWith('data:image/png')") == "true" }; assertEquals("Castle", section); shot("saved-page")
    }

    @Test fun firstRunSaysWhatToDo() { open(); js("App.go('games')"); until("home") { js("!!document.querySelector('#play')") == "true" }; shot("home") }

    @Test fun aLauncherCanSayWhatIsPlaying() {
        page("Launcher Quest", two); page("Something Else", two); open(); until("imports") { Inbox.list(app) == "[]" }
        val say = Intent("app.faqyeah.PLAYING").setPackage(app.packageName).addFlags(Intent.FLAG_RECEIVER_FOREGROUND).putExtra("game", "Launcher Quest (USA).zip"); var sent = 0L      // a busy emulator can hold a broadcast back
        until("switches", 40) { if (System.currentTimeMillis() - sent > 5000) { sent = System.currentTimeMillis(); app.sendBroadcast(say) }; js("App.playing") == "Launcher Quest" }
    }

    @Test fun fetchesAWholeFreeGuidebook() {
        val asked = java.util.Collections.synchronizedList(mutableListOf<String>())
        serve { path, _ -> val p = java.net.URLDecoder.decode(path, "UTF-8"); asked += p
            "application/json" to when {
                "list=search" in p -> """{"query":{"search":[{"title":"Book Quest/Bosses"},{"title":"Book Quest"},{"title":"Book Quest 2"}]}}"""
                "generator=allpages" in p -> """{"query":{"pages":[{"title":"Book Quest","length":900},{"title":"Book Quest 2","length":9000},{"title":"Book Quest/Bosses","length":4000},{"title":"Book Quest/Arrival","length":4000},{"title":"Book Quest/Print version","length":10}]}}"""
                else -> org.json.JSONObject().put("parse", org.json.JSONObject().put("text", "<p>Page about ${p.substringAfterLast("page=")}.</p>" + if (p.endsWith("page=Book Quest")) "<a href=\"/wiki/Book_Quest/Arrival\">1</a><a href=\"/wiki/Book_Quest/Bosses\">2</a>" else "")).toString()
            }.toByteArray()
        }.use { srv ->
            open(); main { ReaderActivity.current!!.library = Library("http://127.0.0.1:${srv.localPort}") }
            js("Native.lib('Book Quest')"); until("search answers") { asked.any { "generator=allpages" in it } }; Thread.sleep(1500); js("Native.libGet('Book Quest')")
            until("the book opens") { js("App.playing") == "Book Quest" }; assertEquals("in reading order", "Arrival", js("(App.act('next'),document.querySelector('#where b').textContent)")); assertFalse(asked.any { "prop=text" in it && ("page=Book Quest/Print" in it || "page=Book Quest 2" in it) })
        }
    }

    /** A picture like an old game's: tiny letters, blown up without smoothing. */
    private fun pixelScreen(vararg lines: String): Bitmap {
        val small = Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(small); c.drawColor(0xFF28543A.toInt()); c.drawRect(10f, 100f, 310f, 172f, android.graphics.Paint().apply { color = 0xFF1A1450.toInt() })
        val p = android.graphics.Paint().apply { color = -1; textSize = 15f; isAntiAlias = false; typeface = android.graphics.Typeface.MONOSPACE }; lines.forEachIndexed { i, l -> c.drawText(l, 20f, 122f + i * 20, p) }; return Bitmap.createScaledBitmap(small, 1600, 900, false)
    }
    @Test fun readsPixelText() {
        val t = System.currentTimeMillis(); val got = Words.get(app).read(pixelScreen("Skeleton Bomber", "You found the key!")).joinToString(" ") { it.text }; println("read in ${System.currentTimeMillis() - t} ms: $got")
        assertTrue(got, got.replace(" ", "").contains("SkeletonBomber", true)); assertTrue(got, got.contains("key", true)); assertTrue(Words.blank(Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)))
    }
    @Test fun aSharedScreenshotFindsThePlace() {
        page("Place Quest", two); open(); until("import") { js("App.playing") == "Place Quest" && Inbox.list(app) == "[]" }; ReaderActivity.shot = java.io.ByteArrayOutputStream().also { pixelScreen("Sunken Vault").compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        app.startActivity(Intent(app, LauncherActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); until("jumps to the place", 60) { section == "Sunken Vault" }
    }
    @Test fun whereAmI() {
        assumeTrue("needs a second display", screens.size > 1); fun sh(c: String) = android.os.ParcelFileDescriptor.AutoCloseInputStream(ins.uiAutomation.executeShellCommand(c)).use { it.readBytes() }
        sh("appops set ${app.packageName} PROJECT_MEDIA allow")          // stands in for the person saying yes
        val png = java.io.ByteArrayOutputStream().also { pixelScreen("Sunken Vault", "It is dark here.").compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        serve { path, _ -> if ("png" in path) "image/png" to png else "text/html" to "<body style='margin:0;background:#000'><img src='/game.png' style='width:100%'></body>".toByteArray() }.use { srv ->
            page("Eyes Quest", two); open(); until("import") { js("App.playing") == "Eyes Quest" && Inbox.list(app) == "[]" }; js("App.go('look');document.querySelector('[data-set=eyesAuto][data-val=false]')?.click();App.go('guide')"); assertNotEquals("the guide is on the other screen", 0, ReaderActivity.current!!.screen())
            val mon = ins.addMonitor(BrowserActivity::class.java.name, null, false); app.startActivity(Intent(app, BrowserActivity::class.java).putExtra("url", "http://127.0.0.1:${srv.localPort}/").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), android.app.ActivityOptions.makeBasic().setLaunchDisplayId(0).toBundle())
            val b = ins.waitForMonitorWithTimeout(mon, 15000) as BrowserActivity; until("the game shows") { js("!!document.querySelector('img').naturalWidth", b.web) == "true" }; Thread.sleep(1500)
            js("document.querySelector('#where2').click()"); js("document.querySelector('[data-eyes]')?.click()"); until("Android lets it look", 40) { Eyes.on != null }; until("finds the place", 60) { section == "Sunken Vault" }; shot("where-am-i")
            js("App.go('guide');App.act('prev')"); until("goes back") { section != "Sunken Vault" }; js("document.querySelector('#where2').click()"); until("looks again without asking", 40) { section == "Sunken Vault" }
            js("Native.stopLooking()"); until("stops when told") { Eyes.on == null }; main { b.finish() }
        }
    }

    @Test fun followsTheGameByItself() {
        assumeTrue("needs a second display", screens.size > 1); android.os.ParcelFileDescriptor.AutoCloseInputStream(ins.uiAutomation.executeShellCommand("appops set ${app.packageName} PROJECT_MEDIA allow")).use { it.readBytes() }
        fun png(vararg l: String) = java.io.ByteArrayOutputStream().also { pixelScreen(*l).compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        val menu = png("Attack   Magic   Item", "HP 120/300"); val place = png("Sunken Vault")
        serve { path, _ -> if ("menu" in path) "image/png" to menu else if ("place" in path) "image/png" to place else "text/html" to "<body style='margin:0;background:#000'><img src='/menu.png' style='width:100%'></body>".toByteArray() }.use { srv ->
            page("Follow Quest", two); open(); until("import") { js("App.playing") == "Follow Quest" && Inbox.list(app) == "[]" }
            val mon = ins.addMonitor(BrowserActivity::class.java.name, null, false); app.startActivity(Intent(app, BrowserActivity::class.java).putExtra("url", "http://127.0.0.1:${srv.localPort}/").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), android.app.ActivityOptions.makeBasic().setLaunchDisplayId(0).toBundle())
            val b = ins.waitForMonitorWithTimeout(mon, 15000) as BrowserActivity; until("the game shows") { js("!!document.querySelector('img').naturalWidth", b.web) == "true" }
            js("App.go('look');document.querySelector('[data-set=eyesAuto][data-val=true]')?.click();App.go('guide')"); js("document.querySelector('#where2').click();document.querySelector('[data-eyes]')?.click()"); until("Android lets it look", 40) { Eyes.on != null }; until("says it is following") { js("document.querySelector('#where2').textContent.trim()") == "Following" }
            val start = section; Thread.sleep(22_000); assertEquals("a menu moves nothing", start, section); shot("following")
            js("document.querySelector('img').src='/place.png'", b.web); until("moves by itself", 75) { section == "Sunken Vault" }; js("Native.stopLooking()"); until("stops") { Eyes.on == null }; main { b.finish() }
            js("App.go('look');document.querySelector('[data-set=eyesAuto][data-val=false]')?.click()"); js("App.flush().then(()=>window.kept='off')&&0"); until("setting is kept") { js("window.kept") == "off" }
        }
    }

    @Test fun fromGameToReadingInThreeTaps() {
        val on = "<script>window.FAQ_TEST=1</script>"; val seen = java.util.Collections.synchronizedList(mutableListOf<String>())
        serve { path, _ -> seen += path; "text/html" to when {
            path.endsWith("/faqs/2") -> "<html><head><title>Paper Realm - Guide and Walkthrough - PlayStation - By Ann - GameFAQs</title></head><body>$on<pre>${two.replace("Go in.", "Walk to the gate and wait. ".repeat(90))}</pre></body></html>"
            path.endsWith("/faqs") -> "<html><body>$on<ol><li><a href='/ps/7-paper-realm/faqs/1'>Shop Guide</a> 20KB</li><li><a href='/ps/7-paper-realm/faqs/2'>Guide and Walkthrough</a> by Ann 400KB Highest Rated</li></ol></body></html>"
            else -> "<html><body>$on<a href='/ps/7-paper-realm/faqs'>FAQs</a></body></html>"
        }.toByteArray() }.use { srv ->
            open(); val mon = ins.addMonitor(BrowserActivity::class.java.name, null, false); js("Native.openGuide('http://127.0.0.1:${srv.localPort}/ps/7-paper-realm','Paper Realm',true)"); val b = ins.waitForMonitorWithTimeout(mon, 15000) as BrowserActivity
            fun find(v: android.view.View, t: String): android.view.View? = if (v is android.widget.TextView && v.visibility == 0 && t in v.text) v else (v as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { find(g.getChildAt(it), t) } }
            fun tap(t: String) { until("sees $t") { main { find(b.window.decorView, t) } != null }; main { find(b.window.decorView, t)!!.performClick() } }
            until("goes on to the list") { seen.any { it.endsWith("/faqs") } }; until("picks the best") { main { find(b.window.decorView, "Top pick: Guide and Walkthrough by Ann") } != null }; shot("top-pick", b); tap("Top pick"); until("guide loads") { js("location.pathname+document.readyState", b.web) == "/ps/7-paper-realm/faqs/2complete" }; tap("Save this guide")
            until("and opens to read") { js("App.playing+App.view") == "Paper Realmguide" }
        }
    }

    @Test fun showsAndKeepsBoxArt() {
        val png = java.io.ByteArrayOutputStream().also { o -> Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF9A5030.toInt()) }.compress(Bitmap.CompressFormat.PNG, 100, o) }.toByteArray()
        File(app.filesDir, "covers").deleteRecursively(); val asked = java.util.Collections.synchronizedList(mutableListOf<String>())
        val srv = serve { path, _ -> asked += java.net.URLDecoder.decode(path, "UTF-8"); "image/png" to png }
        val from = Art(app, "http://127.0.0.1:${srv.localPort}", "http://127.0.0.1:${srv.localPort}")
        assertNotNull(from.get("art/Sony - PlayStation/Xenogears (USA) (Disc 1)")); assertEquals("/Sony_-_PlayStation/HEAD/Named_Boxarts/Xenogears (USA) (Disc 1).png", asked.single()); srv.close()
        assertNotNull("kept for later, offline", from.get("art/Sony - PlayStation/Xenogears (USA) (Disc 1)")); assertNull(from.get("art/../x/y")); assertNull(from.get("other/x"))
        page("Xenogears", two); open(); main { ReaderActivity.current!!.artFrom = from }; js("App.go('games')&&0"); until("the list of covers loads", 60) { js("App.covered") == "true" }; js("App.go('look'),App.go('games')")
        until("the cover shows") { js("[...document.querySelectorAll('.game .front')].some(i=>i.naturalWidth>100)") == "true" }; shot("covers")
    }

    @Test fun asksTheChosenService() {
        var sent = ""
        serve { _, body -> sent = body; "application/json" to """{"choices":[{"message":{"content":"Take it from the vault [1]."}}]}""".toByteArray() }.use { srv ->
            page("Ask Quest", two); open(); until("import") { js("App.playing") == "Ask Quest" && Inbox.list(app) == "[]" }
            js("(App.go('look'),document.querySelector('[data-set=veil]').click(),App.go('guide'))&&0")      // hide what's ahead, which is off unless asked for
            js("Native.ai('openai','k','test-model','http://127.0.0.1:${srv.localPort}/v1')"); until("set up") { js("(document.querySelector('#rail [data-v=find]').click(),!!document.querySelector('#ask'))") == "true" }
            js("(document.querySelector('#q').value='where is the key',document.querySelector('#ask').click())"); until("does not spoil") { js("!!document.querySelector('#askall')") == "true" }; js("document.querySelector('#askall').click()"); until("answer") { js("!!document.querySelector('.cite')") == "true" }; assertTrue(sent.contains("Take the key")); assertTrue(sent.contains("test-model")); shot("ask")
        }
    }

    @Test fun opensASharedPdf() {
        val doc = android.graphics.pdf.PdfDocument(); for (i in 1..2) { val p = doc.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(600, 800, i).create()); p.canvas.drawText("Page $i of a manual", 60f, 80f, android.graphics.Paint().apply { textSize = 32f }); doc.finishPage(p) }
        val r = app.contentResolver; val u = r.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, ContentValues().apply { put(MediaStore.Downloads.DISPLAY_NAME, "manual-${System.currentTimeMillis()}.pdf"); put(MediaStore.Downloads.MIME_TYPE, "application/pdf") })!!
        r.openOutputStream(u)!!.use { doc.writeTo(it) }
        app.startActivity(Intent(Intent.ACTION_SEND).setClass(app, ImportActivity::class.java).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION))
        until("PDF opens") { js("!!document.querySelector('#sheet canvas')&&document.querySelector('#pn').textContent==='1/2'") == "true" }; shot("pdf"); r.delete(u, null, null)
    }
}
