package app.faqyeah

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.webkit.WebViewAssetLoader
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs

/** Shows the reader, and decides who gets the buttons: this window or the game on the other screen. */
class ReaderActivity : Activity() {
    lateinit var web: WebView; private set
    private lateinit var root: FrameLayout
    private lateinit var watcher: GameWatcher
    private val ui = Handler(Looper.getMainLooper())
    private var typing = false
    private var keyboardUp = false
    private val work = java.util.concurrent.Executors.newCachedThreadPool()
    val art0 by lazy { Art(this) }; var artFrom: Art? = null; private val art get() = artFrom ?: art0
    var library = Library(); private var books = listOf<Library.Book>()
    private var picker: ValueCallback<Array<Uri>>? = null
    private var saving: File? = null
    private var out: FileOutputStream? = null

    @Suppress("DEPRECATION")
    fun screen(): Int = (if (Build.VERSION.SDK_INT >= 30) display else windowManager.defaultDisplay)?.displayId ?: 0
    private fun screens() = Screens.all(this).size

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        current = this
        root = FrameLayout(this).apply { setBackgroundColor(0xFF0F1115.toInt()) }
        web = WebView(this)
        root.addView(web); setContentView(root)
        root.setOnApplyWindowInsetsListener { v, insets -> pad(v, insets); insets.consumeAll() }

        val loader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/inbox/", WebViewAssetLoader.InternalStoragePathHandler(this, Inbox.dir(this)))
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this)).build()
        web.setBackgroundColor(0xFF0F1115.toInt())
        web.settings.apply { javaScriptEnabled = true; domStorageEnabled = true; textZoom = 100; allowFileAccess = false; allowContentAccess = false; setSupportZoom(false) }
        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): WebResourceResponse? {
                r.url.path.orEmpty().let { p -> if (p.startsWith("/assets/ra/")) return badge(p); if (p.startsWith("/assets/art/") || p.startsWith("/assets/wiki/")) return art.get(p.removePrefix("/assets/"))?.let { WebResourceResponse("image/jpeg", null, it) } ?: WebResourceResponse("text/plain", "utf-8", 404, "Not found", emptyMap(), null) }
                val res = loader.shouldInterceptRequest(r.url)
                if (res == null) return WebResourceResponse("text/plain", "utf-8", 403, "Blocked", emptyMap(), null)   // the reader itself never goes online
                if (r.url.path.orEmpty().endsWith(".html")) res.responseHeaders = mapOf("Content-Security-Policy" to CSP)
                return res
            }
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean { BrowserActivity.open(this@ReaderActivity, r.url.toString(), ""); return true }
            override fun onRenderProcessGone(v: WebView, d: RenderProcessGoneDetail): Boolean { recreate(); return true }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(v: WebView, cb: ValueCallback<Array<Uri>>, p: FileChooserParams): Boolean {
                picker?.onReceiveValue(null); picker = cb
                val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                return try { startActivityForResult(i, PICK); true } catch (e: Exception) { picker = null; false }
            }
        }
        web.addJavascriptInterface(Bridge(), "Native")
        watcher = GameWatcher(this) { type, value -> ui.post { send(type, value) } }
        focusRule()
        (getSystemService(Context.DISPLAY_SERVICE) as DisplayManager).registerDisplayListener(displays, ui)
        web.loadUrl("https://appassets.androidplatform.net/assets/index.html")
    }

    override fun onStart() { super.onStart(); shown = true; watcher.start(); again(1500) }
    override fun onPause() { web.evaluateJavascript("window.App&&App.flush&&App.flush()&&0", null); super.onPause() }
    override fun onStop() { shown = false; watcher.stop(); super.onStop() }
    override fun onResume() { super.onResume(); web.onResume(); send("info", info()); send("inbox", null); shared() }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); send("inbox", null); shared() }
    override fun onMultiWindowModeChanged(on: Boolean, c: android.content.res.Configuration) { super.onMultiWindowModeChanged(on, c); send("info", info()) }
    override fun onDestroy() {
        (getSystemService(Context.DISPLAY_SERVICE) as DisplayManager).unregisterDisplayListener(displays)
        if (current === this) current = null
        if (isFinishing) Eyes.close(this)
        watcher.stop(); work.shutdownNow(); (web.parent as? FrameLayout)?.removeView(web); web.destroy(); super.onDestroy()
    }

    private val displays = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(id: Int) = changed(); override fun onDisplayRemoved(id: Int) = changed(); override fun onDisplayChanged(id: Int) {}
        private fun changed() { focusRule(); send("info", info()) }
    }
    private fun info() = JSONObject().put("companion", screens() > 1).put("displays", screens()).put("version", BuildConfig.VERSION_NAME).put("raUser", prefs.getString("raUser", ""))
        .put("split", isInMultiWindowMode).put("eyes", Eyes.on != null).put("esde", prefs.contains("esde")).put("usage", GameWatcher.usageAllowed(this)).put("lang", java.util.Locale.getDefault().getDisplayLanguage(java.util.Locale.ENGLISH))
        .put("ai", prefs.getString("aiModel", "").orEmpty().isNotEmpty()).put("aiKind", prefs.getString("aiKind", "gemini")).put("aiModel", prefs.getString("aiModel", "")).put("aiBase", prefs.getString("aiBase", ""))
    private var newer: Pair<String, String>? = null
    /** Asks GitHub, about twice a day, whether there is a newer version. Nothing about the person or their games is sent. */
    private fun checkForUpdate() {
        if (BuildConfig.DEBUG || !prefs.getBoolean("updates", true)) return
        work.execute {
            val kept = prefs.getString("releases", null).takeIf { System.currentTimeMillis() - prefs.getLong("releasesAt", 0) < 12 * 3_600_000L }
            val all = kept ?: runCatching { Net.text("https://api.github.com/repos/vyse8/faq-yeah/releases?per_page=8") }.getOrNull()?.also { prefs.edit().putString("releases", it).putLong("releasesAt", System.currentTimeMillis()).apply() } ?: return@execute
            newer = runCatching { Logic.update(all, BuildConfig.VERSION_NAME, if (packageName.endsWith(".preview")) "FAQ-Yeah-preview.apk" else "FAQ-Yeah.apk") }.getOrNull()
            newer?.let { ui.post { send("update", JSONObject().put("version", it.first)) } }
        }
    }
    fun playing(game: String, via: String) = ui.post { send("game", JSONObject().put("name", game).put("via", via)) }

    /** Achievement badges and box art, kept on the device after the first look. The names are digits, so nothing else can be asked for. */
    private fun badge(path: String): WebResourceResponse {
        val m = Regex("/assets/ra/(badge|art)/(\\d{1,9})").matchEntire(path); val none = WebResourceResponse("text/plain", "utf-8", 404, "Not found", emptyMap(), null); if (m == null) return none
        val (kind, id) = m.destructured; val f = File(File(cacheDir, "ra").apply { mkdirs() }, "$kind$id.png")
        if (!f.exists()) runCatching { val b = Net.bytes("https://media.retroachievements.org/${if (kind == "art") "Images" else "Badge"}/$id.png", 4_000_000); val t = File(f.path + System.nanoTime()); t.writeBytes(b); t.renameTo(f) }.onFailure { return none }
        return WebResourceResponse("image/png", null, f.inputStream())
    }

    fun send(type: String, value: Any?) {
        val v = when (value) { null -> "null"; is JSONObject -> value.toString(); else -> JSONObject.quote(value.toString()) }
        web.evaluateJavascript("window.App&&App.fromNative(${JSONObject.quote(type)},$v)", null)
    }

    /* ---- where am I ---- */
    private fun look() {
        if (Eyes.on != null) { see(); return }
        runCatching { startActivityForResult(Eyes.ask(this), EYES) }.onFailure { seen(null, "This device doesn't allow looking at the screen. You can share a screenshot to FAQ Yeah instead.") }
    }
    /** The person answered Android's question, and the service that holds their permission is ready, or not. */
    fun eyesOpen(ok: Boolean) { ui.post { send("info", info()); if (ok) { ui.postDelayed({ see() }, 350); again(9000) } else seen(null, "The game's screen couldn't be opened. Try again.") } }
    fun eyesClosed() { ui.post { if (current === this) send("info", info()) } }
    /* Following along: a look every few seconds, only while a guide is open in front of the person and they turned it on. */
    private var following = false; private var shown = false
    private var frame: IntArray? = null; private var said: List<String>? = null; private var repeats = 0
    private val tick = Runnable { if (following && shown && Eyes.on != null && !typing) work.execute { runCatching { glance() }; ui.post { again() } } else again() }
    private fun again(wait: Long = if (getSystemService(android.os.PowerManager::class.java).isPowerSaveMode) 20_000 else 6_000) { ui.removeCallbacks(tick); if (following && shown && Eyes.on != null) ui.postDelayed(tick, wait) }
    private fun glance() {
        val area = mine(); val b = Eyes.on?.look() ?: return; if (Words.blank(b)) return; hide(b, area)
        val small = android.graphics.Bitmap.createScaledBitmap(b, 160, 90, true); val now = IntArray(160 * 90).also { small.getPixels(it, 0, 160, 0, 0, 160, 90) }
        val same = frame?.let { Logic.alike(it, now) } ?: false; frame = now
        // Reading is the costly part, so a picture that hasn't changed is not read again.
        if (same && said != null) { if (repeats++ < 2) seen(said, null, true); return }
        repeats = 0; said = Words.get(this).read(b).map { it.text }; seen(said, null, true)
    }
    private fun see() {
        // When the guide shares the game's screen, leave the guide's own words out of the picture.
        val area = mine()
        work.execute {
            val b = runCatching { Eyes.on?.look() }.getOrNull()
            if (b == null || Words.blank(b)) { seen(null, "The game's screen came back empty. If it's asleep or showing protected video, there's nothing to read."); return@execute }
            hide(b, area); read(b)
        }
    }
    /** This window's part of the main screen, from 0 to 1, or null when it is on another screen. */
    private fun mine(): android.graphics.RectF? {
        if (screen() != android.view.Display.DEFAULT_DISPLAY) return null
        val at = IntArray(2); val v = root.rootView; v.getLocationOnScreen(at); val full = android.graphics.Point().also { @Suppress("DEPRECATION") (getSystemService(Context.DISPLAY_SERVICE) as DisplayManager).getDisplay(android.view.Display.DEFAULT_DISPLAY).getRealSize(it) }
        return android.graphics.RectF(at[0] / full.x.toFloat(), at[1] / full.y.toFloat(), (at[0] + v.width) / full.x.toFloat(), (at[1] + v.height) / full.y.toFloat())
    }
    private fun hide(b: android.graphics.Bitmap, r: android.graphics.RectF?) { if (r != null) android.graphics.Canvas(b).drawRect(r.left * b.width, r.top * b.height, r.right * b.width, r.bottom * b.height, android.graphics.Paint().apply { color = Color.BLACK }) }
    private var kept: android.graphics.Bitmap? = null
    fun read(b: android.graphics.Bitmap) { kept = b; try { seen(Words.get(this).read(b).map { it.text }, null) } catch (e: Throwable) { seen(null, "The words on that screen couldn't be read.") } }
    private fun seen(lines: List<String>?, problem: String?, auto: Boolean = false, again: Int = 0) { ui.post { send("seen", JSONObject().put("again", again).put("auto", auto).put("lines", org.json.JSONArray(lines.orEmpty())).put("error", problem ?: JSONObject.NULL)) } }
    private fun picture(bytes: ByteArray) {
        val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }; android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        val b = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, android.graphics.BitmapFactory.Options().apply { inSampleSize = Integer.highestOneBit(maxOf(1, maxOf(o.outWidth, o.outHeight) / 1600)) })
        if (b == null) seen(null, "That picture couldn't be opened.") else read(b)
    }
    /** A screenshot shared to "Where am I?" from another app. */
    private fun shared() { val s = shot ?: return; shot = null; work.execute { picture(s) } }

    /* ---- who gets the buttons ---- */
    /**
     * With two screens, touching a screen normally moves the controller to it. A window that cannot take focus still gets
     * touches, so the guide can be tapped and scrolled while the game keeps the buttons.
     */
    fun focusRule() {
        val f = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        if (screens() > 1 && prefs.getBoolean("pad", true) && !typing) window.addFlags(f) else window.clearFlags(f)
        if (prefs.getBoolean("awake", false)) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
    private fun typing(on: Boolean) {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        if (typing == on) return
        typing = on; focusRule()
        if (on) { web.requestFocus(); if (hasWindowFocus()) ui.postDelayed({ if (typing) imm.showSoftInput(web, 0) }, 120) }
        else imm.hideSoftInputFromWindow(web.windowToken, 0)
    }
    override fun onWindowFocusChanged(has: Boolean) {
        super.onWindowFocusChanged(has)
        if (has && typing) ui.postDelayed({ if (typing) (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(web, 0) }, 120)
    }
    @Suppress("DEPRECATION")
    private fun pad(v: android.view.View, i: WindowInsets) {
        val up: Boolean
        if (Build.VERSION.SDK_INT >= 30) {
            val b = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime()); v.setPadding(b.left, b.top, b.right, b.bottom); up = i.isVisible(WindowInsets.Type.ime())
        } else { v.setPadding(i.systemWindowInsetLeft, i.systemWindowInsetTop, i.systemWindowInsetRight, i.systemWindowInsetBottom); up = i.systemWindowInsetBottom > resources.displayMetrics.heightPixels / 5 }
        if (keyboardUp && !up) typing(false)          // closing the keyboard gives the buttons back to the game
        keyboardUp = up
    }
    @Suppress("DEPRECATION")
    private fun WindowInsets.consumeAll(): WindowInsets = if (Build.VERSION.SDK_INT >= 30) WindowInsets.CONSUMED else consumeSystemWindowInsets()

    /* ---- controller ---- */
    private fun fromPad(e: KeyEvent) = KeyEvent.isGamepadButton(e.keyCode) || e.isFromSource(InputDevice.SOURCE_GAMEPAD) || e.isFromSource(InputDevice.SOURCE_JOYSTICK)
    private fun act(a: String) = web.evaluateJavascript("window.App&&App.act('$a')", null)
    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        val a = (if (!fromPad(e)) null else when (e.keyCode) {
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER -> "ok"; KeyEvent.KEYCODE_BUTTON_B -> "back"; KeyEvent.KEYCODE_BUTTON_X -> "mode"; KeyEvent.KEYCODE_BUTTON_Y -> "maps"
            KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_DPAD_LEFT -> "prev"; KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_R2, KeyEvent.KEYCODE_DPAD_RIGHT -> "next"
            KeyEvent.KEYCODE_DPAD_UP -> "up"; KeyEvent.KEYCODE_DPAD_DOWN -> "down"; else -> null
        }) ?: return super.dispatchKeyEvent(e)
        if (e.action == KeyEvent.ACTION_DOWN && (e.repeatCount == 0 || a == "up" || a == "down")) act(a)
        return true
    }
    private var hatX = 0; private var hatY = 0; private var stick = 0f
    private val scroller = object : Runnable { override fun run() { if (stick != 0f) { send("scroll", (stick * 22).toInt()); ui.postDelayed(this, 16) } } }
    override fun dispatchGenericMotionEvent(e: MotionEvent): Boolean {
        if (e.source and InputDevice.SOURCE_JOYSTICK != InputDevice.SOURCE_JOYSTICK || e.action != MotionEvent.ACTION_MOVE) return super.dispatchGenericMotionEvent(e)
        val x = Math.round(e.getAxisValue(MotionEvent.AXIS_HAT_X)); val y = Math.round(e.getAxisValue(MotionEvent.AXIS_HAT_Y))
        if (x != hatX) { hatX = x; if (x != 0) act(if (x < 0) "prev" else "next") }
        if (y != hatY) { hatY = y; if (y != 0) act(if (y < 0) "up" else "down") }
        val s = listOf(e.getAxisValue(MotionEvent.AXIS_Y), e.getAxisValue(MotionEvent.AXIS_RZ)).maxByOrNull { abs(it) }!!
        val was = stick; stick = if (abs(s) < .2f) 0f else s; if (was == 0f && stick != 0f) ui.post(scroller)
        return true
    }
    @Deprecated("Back walks through the reader's own views first")
    override fun onBackPressed() = web.evaluateJavascript("!!(window.App&&App.act('back'))") { if (it != "true") moveTaskToBack(true) }

    @Deprecated("Plain activity results keep the app free of extra libraries")
    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        if (code == EYES) {
            if (result == RESULT_OK && data != null) runCatching { Eyes.open(this, result, data) }.onFailure { eyesOpen(false) } else seen(null, "No problem. You can also take a screenshot and share it to FAQ Yeah.")
        } else if (code == PICK) {
            val clip = data?.clipData
            val uris = when { result != RESULT_OK || data == null -> null; clip != null -> Array(clip.itemCount) { clip.getItemAt(it).uri }; else -> data.data?.let { arrayOf(it) } }
            picker?.onReceiveValue(uris); picker = null
        } else if (code == ESDE) {
            val u = data?.data; if (result != RESULT_OK || u == null) return
            contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION); prefs.edit().putString("esde", u.toString()).apply(); watcher.repeat(); send("info", info())
        } else if (code == SAVE) {
            val f = saving; val to = data?.data; saving = null; if (f == null) return
            if (result != RESULT_OK || to == null) { f.delete(); return }
            Thread {
                val ok = runCatching { contentResolver.openOutputStream(to)!!.use { o -> f.inputStream().use { it.copyTo(o) } } }.isSuccess; f.delete()
                ui.post { send("toast", if (ok) "Backup saved." else "The backup could not be written there.") }
            }.start()
        }
    }

    /** Everything the reader page may ask Android to do. Only the app's own page is ever loaded in this WebView. */
    inner class Bridge {
        @JavascriptInterface fun info(): String = this@ReaderActivity.info().toString()
        @JavascriptInterface fun set(json: String) {
            val o = JSONObject(json); prefs.edit().apply { for (k in listOf("pad", "auto", "awake", "follow", "updates")) if (o.has(k)) putBoolean(k, o.getBoolean(k)) }.apply(); ui.post { focusRule() }
        }
        @JavascriptInterface fun typing(on: Boolean) { ui.post { this@ReaderActivity.typing(on) } }
        /** Match the space around the page, and the system icons in it, to the reader's colors. */
        @JavascriptInterface fun bars(background: String, panel: String, light: Boolean) { ui.post { runCatching {
            root.setBackgroundColor(Color.parseColor(background)); web.setBackgroundColor(Color.parseColor(background))
            @Suppress("DEPRECATION") run { window.statusBarColor = Color.parseColor(background); window.navigationBarColor = Color.parseColor(panel) }
            androidx.core.view.WindowCompat.getInsetsController(window, root).run { isAppearanceLightStatusBars = light; isAppearanceLightNavigationBars = light }
        } } }
        @JavascriptInterface fun ready() { watcher.repeat(); checkForUpdate() }
        @JavascriptInterface fun move() { ui.post { Screens.move(this@ReaderActivity) } }
        @JavascriptInterface fun openBrowser(url: String, game: String) { ui.post { this@ReaderActivity.typing(false); BrowserActivity.open(this@ReaderActivity, url, game) } }
        @JavascriptInterface fun openGuide(url: String, game: String, list: Boolean) { ui.post { this@ReaderActivity.typing(false); BrowserActivity.open(this@ReaderActivity, url, game, list) } }
        @JavascriptInterface fun getUpdate() { ui.post { newer?.let { runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it.second))) } } } }
        @JavascriptInterface fun look() { ui.post { this@ReaderActivity.look() } }
        /** Reads the last picture again at another size, when the first try did not settle it. */
        @JavascriptInterface fun again(n: Int) = work.execute { val b = kept; val l = if (b == null) emptyList() else runCatching { Words.get(this@ReaderActivity).read(b, if (n == 1) 1280 else 640).map { it.text } }.getOrDefault(emptyList()); if (n >= 2) kept = null; seen(l, null, false, n) }
        @JavascriptInterface fun follow(on: Boolean) { ui.post { following = on; frame = null; said = null; again(2500) } }
        @JavascriptInterface fun share(text: String) { ui.post { runCatching { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null)) } } }
        @JavascriptInterface fun stopLooking() { ui.post { Eyes.close(this@ReaderActivity) } }
        @JavascriptInterface fun readShot(b64: String) = work.execute { picture(Base64.decode(b64, Base64.DEFAULT)) }
        @JavascriptInterface fun inbox(): String = Inbox.list(this@ReaderActivity)
        @JavascriptInterface fun inboxDone(name: String) = Inbox.done(this@ReaderActivity, name)
        @JavascriptInterface fun ra(user: String, key: String) { prefs.edit().putString("raUser", user).putString("raKey", key).apply(); watcher.signedIn() }
        @JavascriptInterface fun achievements() { watcher.goals() }
        @JavascriptInterface fun pickEsde() { ui.post { runCatching { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), ESDE) } } }
        @JavascriptInterface fun usage() { ui.post { runCatching { startActivity(Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS)) }.onFailure { send("toast", "This device has no page for that permission.") } } }
        @JavascriptInterface fun ai(kind: String, key: String, model: String, base: String) {
            prefs.edit().putString("aiKind", kind.ifEmpty { "gemini" }).putString("aiModel", model).putString("aiBase", base).apply { if (kind.isEmpty()) remove("aiKey") else if (key.isNotEmpty() || base.isNotEmpty() && base != prefs.getString("aiBase", "")) putString("aiKey", key) }.apply()
            ui.post { send("info", this@ReaderActivity.info()) }
        }
        @JavascriptInterface fun ask(id: Int, system: String, user: String) = work.execute {
            val o = JSONObject().put("id", id)
            try { o.put("text", Ai.ask(prefs.getString("aiKind", "gemini")!!, prefs.getString("aiKey", "").orEmpty(), prefs.getString("aiModel", "").orEmpty(), prefs.getString("aiBase", "").orEmpty(), system, user)) } catch (e: Exception) { o.put("error", if (e is Ai.Problem) e.message else "That did not work. Try again.") }
            ui.post { send("answer", o) }
        }
        @JavascriptInterface fun lib(game: String) = work.execute {
            val o = try { val b = library.find(game); books = b; Library.answer(game, b) } catch (e: Exception) { JSONObject().put("query", game).put("error", "Wikibooks could not be reached. The sites below may still work.") }
            ui.post { send("lib", o) }
        }
        @JavascriptInterface fun libGet(title: String) = work.execute {
            val b = books.firstOrNull { it.title == title } ?: return@execute
            try { val page = library.get(b) { i, n -> ui.post { send("lib", JSONObject().put("query", title).put("step", "Getting page $i of $n")) } }; Inbox.page(this@ReaderActivity, page.put("game", title)); ui.post { send("lib", JSONObject().put("query", title).put("items", org.json.JSONArray())); send("inbox", null) } }
            catch (e: Exception) { ui.post { send("lib", JSONObject().put("query", title).put("error", "The guidebook stopped partway. Check your connection and try again.")) } }
        }
        @JavascriptInterface fun saveBegin(name: String) { saving = File(cacheDir, Regex("[^\\w.-]").replace(name, "_")); out = FileOutputStream(saving!!) }
        @JavascriptInterface fun saveChunk(b64: String) { out?.write(Base64.decode(b64, Base64.DEFAULT)) }
        @JavascriptInterface fun saveEnd() {
            out?.close(); out = null; val f = saving ?: return
            ui.post { try { startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip").putExtra(Intent.EXTRA_TITLE, f.name), SAVE) } catch (e: Exception) { send("toast", "This device has no file picker to save with.") } }
        }
    }

    companion object {
        /** The open reader, if there is one. Cleared in onDestroy. */
        @SuppressLint("StaticFieldLeak") var current: ReaderActivity? = null; private set
        private const val PICK = 1; private const val SAVE = 2; private const val ESDE = 3; private const val EYES = 4
        /** A shared screenshot waiting for the reader to open. */
        @Volatile var shot: ByteArray? = null
        private const val CSP = "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data: blob:; font-src 'self' data:; connect-src 'self' blob: data:; worker-src 'self' blob:; object-src 'none'; base-uri 'none'; form-action 'none'"
    }
}
