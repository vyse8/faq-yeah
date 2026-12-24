package app.faqyeah

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.TextView
import android.widget.Toast

/** "Share to FAQ Yeah" and "Open with FAQ Yeah". Copies files in, or opens a shared link in the built-in browser. */
class ImportActivity : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val p = (20 * resources.displayMetrics.density).toInt()
        setContentView(TextView(this).apply { setText(R.string.adding); textSize = 17f; setPadding(p, p, p, p) })
        if (state != null) return
        if (componentName.className.endsWith("FindPlace")) {
            Thread { runCatching { ReaderActivity.shot = contentResolver.openInputStream(uris().first { it.scheme == "content" })!!.use { it.readBytes() } }; runOnUiThread { Screens.openReader(this); finish() } }.start(); return
        }
        val uris = uris(); val text = intent.getStringExtra(Intent.EXTRA_TEXT); val link = text?.let { Regex("https?://\\S+").find(it)?.value }
        if (uris.isEmpty() && link != null && text.trim().length < link.length + 200) { BrowserActivity.open(this, link, ""); finish(); return }
        Thread {
            var n = 0
            for (u in uris) runCatching { if (u.scheme != "content") return@runCatching; contentResolver.openInputStream(u)!!.use { Inbox.file(this, name(u), contentResolver.getType(u), null, it) }; n++ }
            if (uris.isEmpty() && !text.isNullOrBlank()) runCatching { Inbox.file(this, (intent.getStringExtra(Intent.EXTRA_SUBJECT) ?: "Shared guide") + ".txt", "text/plain", null, text.byteInputStream()); n++ }
            runOnUiThread { if (n > 0) Screens.openReader(this) else Toast.makeText(this, R.string.nothing_to_add, Toast.LENGTH_LONG).show(); finish() }
        }.start()
    }
    @Suppress("DEPRECATION")
    private fun uris(): List<Uri> = when (intent.action) {
        Intent.ACTION_VIEW -> listOfNotNull(intent.data)
        Intent.ACTION_SEND_MULTIPLE -> (if (Build.VERSION.SDK_INT >= 33) intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java) else intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)).orEmpty()
        else -> listOfNotNull(if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java) else intent.getParcelableExtra(Intent.EXTRA_STREAM))
    }
    private fun name(u: Uri): String = runCatching { contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } }.getOrNull() ?: u.lastPathSegment ?: "Guide"
}
