package app.faqyeah

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.util.Base64
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import org.json.JSONObject
import org.json.JSONTokener
import java.net.HttpURLConnection
import java.net.URL

/**
 * A plain browser with one extra button. It saves the page the person is looking at, when they ask, and nothing else:
 * no crawling, no bulk downloads, no site-specific tricks.
 */
class BrowserActivity : Activity() {
    lateinit var web: WebView; private set
    private lateinit var address: EditText
    private lateinit var status: TextView
    private lateinit var save: TextView
    private var game = ""
    private var last: JSONObject? = null           // the guide saved from this visit, so the next page can join it
    @Volatile private var closed = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        game = intent.getStringExtra("game").orEmpty(); toList = state == null && intent.getBooleanExtra("list", false)
        val dp = resources.displayMetrics.density; fun px(n: Int) = (n * dp).toInt()
        val card = getColor(R.color.card)
        fun round(color: Int, radius: Int) = GradientDrawable().apply { setColor(color); cornerRadius = px(radius).toFloat() }
        fun button(label: CharSequence, desc: Int, act: (View) -> Unit) = TextView(this).apply { text = label; contentDescription = getString(desc); textSize = 17f; setTextColor(-1); gravity = Gravity.CENTER; minWidth = px(48); minHeight = px(48); setPadding(px(12), 0, px(12), 0); isFocusable = true; isClickable = true; setOnClickListener(act); val a = obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackground)); foreground = a.getDrawable(0); a.recycle() }
        address = EditText(this).apply {
            setSingleLine(); hint = getString(R.string.address_hint); textSize = 15f; setTextColor(-1); setHintTextColor(0xFFA4ABB8.toInt()); background = round(getColor(R.color.lift), 22); setPadding(px(18), 0, px(18), 0); setSelectAllOnFocus(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI; imeOptions = EditorInfo.IME_ACTION_GO
            setOnEditorActionListener { v, id, e -> if (id == EditorInfo.IME_ACTION_GO || e?.keyCode == KeyEvent.KEYCODE_ENTER) { web.loadUrl(Logic.address(v.text.toString())); web.requestFocus(); (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(v.windowToken, 0); true } else false }
        }
        web = WebView(this)
        status = TextView(this).apply { textSize = 14f; setTextColor(-1); setBackgroundColor(getColor(R.color.lift)); setPadding(px(20), px(14), px(20), px(14)); visibility = View.GONE; accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
        save = button(getString(R.string.save_page), R.string.save_page) { read() }.apply { setTypeface(typeface, android.graphics.Typeface.BOLD); background = round(getColor(R.color.lift), 25) }
        val top = LinearLayout(this).apply { setBackgroundColor(card); gravity = Gravity.CENTER_VERTICAL; setPadding(px(4), px(6), px(4), px(6))
            addView(button("\u2039", R.string.back) { if (web.canGoBack()) web.goBack() else finish() }.apply { textSize = 28f }); addView(address, LinearLayout.LayoutParams(0, px(44), 1f)); addView(button("\u22EE", R.string.menu, ::menu).apply { textSize = 22f }) }
        val bottom = LinearLayout(this).apply { setBackgroundColor(card); gravity = Gravity.CENTER_VERTICAL; setPadding(px(10), px(8), px(10), px(8))
            addView(button(getString(R.string.done), R.string.done) { finish() }, LinearLayout.LayoutParams(0, px(50), 1f)); addView(save, LinearLayout.LayoutParams(0, px(50), 2f)) }
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(card); addView(top); addView(web, LinearLayout.LayoutParams(-1, 0, 1f)); addView(status); addView(bottom) }
        setContentView(root)
        root.setOnApplyWindowInsetsListener { v, i -> inset(v, i) }

        web.settings.apply { javaScriptEnabled = true; domStorageEnabled = true; builtInZoomControls = true; displayZoomControls = false; useWideViewPort = true; loadWithOverviewMode = true; allowFileAccess = false; allowContentAccess = false }
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest) = r.url.scheme !in listOf("http", "https")
            override fun onPageStarted(v: WebView, url: String, icon: android.graphics.Bitmap?) { if (!address.hasFocus()) address.setText(url); if (!saving && !addWhenLoaded) { nextUrl = ""; quiet() } }
            override fun onPageFinished(v: WebView, url: String) {
                if (addWhenLoaded) { addWhenLoaded = false; read(true); return }
                // Light the button up when the page holds a real guide, so it is clear when there is something worth saving.
                v.evaluateJavascript("(document.querySelector('pre')||{textContent:''}).textContent.length>1500||[...document.querySelectorAll('article,main,#mw-content-text,.entry-content,#faqwrap,#content')].some(e=>e.innerText.length>2500)") { if (!closed && !saving) { (save.background as GradientDrawable).setColor(getColor(if (it == "true") R.color.sign else R.color.lift)); if (it != "true") point() } }
            }
            override fun doUpdateVisitedHistory(v: WebView, url: String, reload: Boolean) { if (!address.hasFocus()) address.setText(url) }
            override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): WebResourceResponse? = if (!r.isForMainFrame && blockAds && Logic.isAd(r.url.host)) WebResourceResponse("text/plain", "utf-8", 204, "Blocked", emptyMap(), null) else null
        }
        web.setDownloadListener { url, agent, disposition, mime, _ -> download(url, agent, URLUtil.guessFileName(url, disposition, mime), mime) }
        if (state == null) web.loadUrl(intent.getStringExtra("url")!!) else { web.restoreState(state); state.getString("last")?.let { last = JSONObject(it) } }
    }
    private val blockAds get() = prefs.getBoolean("ads", false)
    @Suppress("DEPRECATION")
    private fun inset(v: View, i: WindowInsets): WindowInsets {
        if (Build.VERSION.SDK_INT >= 30) { val b = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime()); v.setPadding(b.left, b.top, b.right, b.bottom); return WindowInsets.CONSUMED }
        v.setPadding(i.systemWindowInsetLeft, i.systemWindowInsetTop, i.systemWindowInsetRight, i.systemWindowInsetBottom); return i.consumeSystemWindowInsets()
    }
    override fun onSaveInstanceState(o: Bundle) { super.onSaveInstanceState(o); web.saveState(o); last?.let { o.putString("last", it.toString()) } }
    override fun onDestroy() { closed = true; (web.parent as? LinearLayout)?.removeView(web); web.destroy(); super.onDestroy() }
    @Deprecated("Back goes to the previous page first") override fun onBackPressed() { if (web.canGoBack()) web.goBack() else finish() }

    private fun menu(at: View) = PopupMenu(this, at).apply {
        menu.add(0, 1, 0, R.string.forward).isEnabled = web.canGoForward(); menu.add(0, 2, 0, R.string.reload); menu.add(0, 3, 0, R.string.block_ads).setCheckable(true).isChecked = blockAds; menu.add(0, 4, 0, R.string.open_outside)
        setOnMenuItemClickListener { when (it.itemId) { 1 -> web.goForward(); 2 -> web.reload(); 3 -> { prefs.edit().putBoolean("ads", !blockAds).apply(); web.reload() }; 4 -> runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(web.url))) } }; true }
    }.show()

    private fun say(text: String) = runOnUiThread { if (!closed) { status.text = text; status.visibility = View.VISIBLE } }
    /**
     * Points out the guide most worth opening on the page being looked at, going by the site's own ratings. It reads only
     * this page, on this device, and nothing opens until the person taps.
     */
    private fun point() {
        val js = assets.open("suggest.js").bufferedReader().readText().replace("GAME_NAME", JSONObject.quote(last?.optString("game") ?: game))
        web.evaluateJavascript(js) { r ->
            val o = runCatching { JSONObject(JSONTokener(r).nextValue() as String) }.getOrNull() ?: return@evaluateJavascript
            if (closed || saving || nextUrl.isNotEmpty()) return@evaluateJavascript
            val url = o.getString("url")
            // The person asked for this game's guides, so go on from the game's page to its list. Once, and only for that tap.
            if (toList) { toList = false; if (o.optBoolean("list")) { web.loadUrl(url); return@evaluateJavascript } }
            say(o.getString("say")); status.setTypeface(null, android.graphics.Typeface.BOLD); status.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.go, 0)
            status.setOnClickListener { quiet(); if (URLUtil.isNetworkUrl(url)) web.loadUrl(url) }
        }
    }
    private var toList = false
    private fun quiet() { status.setOnClickListener(null); status.isClickable = false; status.setTypeface(null, android.graphics.Typeface.NORMAL); status.setCompoundDrawablesRelative(null, null, null, null); status.visibility = View.GONE }
    private var addWhenLoaded = false; private var nextUrl = ""; private val added = mutableSetOf<String>()
    private var saving = false
        set(v) { field = v; save.isEnabled = !v; save.alpha = if (v) .5f else 1f }

    /** Step one: take the readable part of the page on screen, then ask what to call it. */
    fun read(joinNow: Boolean = false) {
        if (saving) return; saving = true; say(getString(R.string.reading))
        val agent = web.settings.userAgentString; val js = assets.open("extract.js").bufferedReader().readText()
        web.evaluateJavascript(js) { r ->
            val o = runCatching { JSONObject(JSONTokener(r).nextValue() as String) }.getOrNull(); saving = false
            when {
                o == null -> say(getString(R.string.save_failed))
                o.getString("type") == "check" -> say(getString(R.string.page_check))
                o.getString("type") == "list" -> say(getString(R.string.page_list))
                o.getString("type") == "file" -> download(o.getString("url"), agent, URLUtil.guessFileName(o.getString("url"), null, null), null)
                o.optString("body").replace(Regex("<[^>]*>|\\s"), "").length < 120 && o.getJSONArray("imgs").length() == 0 -> say(getString(R.string.page_empty))
                joinNow && last != null && last!!.getString("type") == o.getString("type") -> store(o.put("into", last!!.getString("url")), agent, true)
                // Coming from a game, everything needed is known already, so one tap saves. The names can be changed later.
                (last?.getString("game") ?: game).isNotBlank() && last == null -> { quiet(); val (g, n) = Logic.names(o.getString("title"), Uri.parse(o.getString("url")).host.orEmpty(), game); store(o.put("game", g).put("name", n), agent, false) }
                else -> { quiet(); ask(o, agent) }
            }
        }
    }
    private fun ask(o: JSONObject, agent: String) {
        val (g, n) = Logic.names(o.getString("title"), Uri.parse(o.getString("url")).host.orEmpty(), last?.getString("game") ?: game)
        val p = (20 * resources.displayMetrics.density).toInt()
        fun field(label: Int, value: String) = EditText(this).apply { setSingleLine(); hint = getString(label); contentDescription = getString(label); setText(value) }
        val gameField = field(R.string.game, g); val nameField = field(R.string.guide, n)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(p, p / 2, p, 0); addView(gameField); addView(nameField) }
        val join = last?.takeIf { it.getString("type") == o.getString("type") && it.getString("page") != o.getString("url") }
        AlertDialog.Builder(this).setTitle(R.string.save_title).setView(box)
            .setPositiveButton(R.string.save) { _, _ -> store(o.put("game", gameField.text.toString().trim().ifEmpty { g }).put("name", nameField.text.toString().trim().ifEmpty { n }), agent, false) }
            .setNegativeButton(R.string.cancel, null)
            .apply { if (join != null) setNeutralButton(getString(R.string.add_to, join.getString("name"))) { _, _ -> store(o.put("into", join.getString("url")), agent, true) } }.show()
    }
    /** Step two: fetch the page's pictures so it works offline, then hand it to the reader. */
    fun store(o: JSONObject, agent: String, joining: Boolean) {
        saving = true
        Thread {
            val ok = runCatching {
                val imgs = o.getJSONArray("imgs"); var body = o.optString("body"); var room = 40_000_000
                val used = StringBuilder(); var at = 0
                val data = (0 until minOf(imgs.length(), 150)).map { i ->
                    if (closed && !isFinishing) return@map null
                    say(getString(R.string.getting_pictures, i + 1, imgs.length()))
                    runCatching { fetch(imgs.getString(i), agent, o.getString("url")).let { (h, s) -> val b = s.use { it.readNBytesCompat(minOf(room, 8_000_000) + 1) }; h.disconnect(); if (b.size > minOf(room, 8_000_000)) null else picture(b)?.also { room -= b.size } } }.getOrNull()
                }
                Regex("src=\"faq-img:(\\d+)\"").findAll(body).forEach { m -> used.append(body, at, m.range.first); data.getOrNull(m.groupValues[1].toInt())?.let { used.append("src=\"").append(it).append('"') }; at = m.range.last + 1 }
                body = used.append(body, at, body.length).toString()
                val item = JSONObject().put("type", o.getString("type")).put("title", o.getString("title")).put("url", o.getString("url")).put("body", body).put("game", o.optString("game")).put("name", o.optString("name"))
                if (joining) item.put("into", o.getString("into"))
                Inbox.page(this, item)
            }.isSuccess
            runOnUiThread {
                if (closed) return@runOnUiThread; saving = false
                if (ok) { if (joining) last!!.put("page", o.getString("url")) else last = JSONObject().put("url", o.getString("url")).put("page", o.getString("url")).put("type", o.getString("type")).put("game", o.getString("game")).put("name", o.getString("name")); if (!joining && game.isNotBlank() && o.optString("next").isEmpty() && o.getString("type") == "text") finish() else offerNext(o.optString("next")) } else say(getString(R.string.save_failed))
            }
        }.start()
    }
    /** After saving a page, offer the next one. Each tap opens and saves a single page, just as reading on would. */
    private fun offerNext(next: String) {
        web.url?.let { added += it.substringBefore('#') }
        if (next.isEmpty() || next in added) { say(getString(if (added.size > 1) R.string.saved_all else R.string.saved_last)); return }
        nextUrl = next; say(getString(R.string.saved_next)); status.setTypeface(null, android.graphics.Typeface.BOLD)
        status.setOnClickListener { if (!saving && nextUrl.isNotEmpty()) { status.setOnClickListener(null); status.setTypeface(null, android.graphics.Typeface.NORMAL); addWhenLoaded = true; say(getString(R.string.reading)); web.loadUrl(nextUrl); nextUrl = "" } }
    }
    private fun download(url: String, agent: String, name: String, mime: String?) {
        if (!URLUtil.isNetworkUrl(url)) { say(getString(R.string.file_link)); return }
        if (saving) return; saving = true; say(getString(R.string.downloading, name)); val from = web.url.orEmpty()
        Thread {
            val ok = runCatching { fetch(url, agent, from).let { (h, s) -> s.use { Inbox.file(this, name, h.contentType ?: mime, game, it) }; h.disconnect() } }.isSuccess
            runOnUiThread { if (!closed) { saving = false; say(if (ok) getString(R.string.saved_file, name) else getString(R.string.save_failed)) } }
        }.start()
    }
    private fun fetch(url: String, agent: String, from: String): Pair<HttpURLConnection, java.io.InputStream> {
        val h = URL(url).openConnection() as HttpURLConnection; h.connectTimeout = 10_000; h.readTimeout = 20_000
        h.setRequestProperty("User-Agent", agent); if (URLUtil.isNetworkUrl(from)) h.setRequestProperty("Referer", from); CookieManager.getInstance().getCookie(url)?.let { h.setRequestProperty("Cookie", it) }
        if (h.responseCode != 200) { h.disconnect(); throw java.io.IOException("HTTP ${h.responseCode}") }
        return h to h.inputStream
    }
    private fun java.io.InputStream.readNBytesCompat(max: Int): ByteArray { val o = java.io.ByteArrayOutputStream(); val b = ByteArray(16384); while (o.size() < max) { val n = read(b, 0, minOf(b.size, max - o.size())); if (n < 0) break; o.write(b, 0, n) }; return o.toByteArray() }
    private fun picture(b: ByteArray) = Logic.imageType(b)?.let { "data:image/$it;base64," + Base64.encodeToString(b, Base64.NO_WRAP) }

    companion object { fun open(c: Context, url: String, game: String, list: Boolean = false) = c.startActivity(Intent(c, BrowserActivity::class.java).putExtra("url", url).putExtra("game", game).putExtra("list", list)) }
}
