package app.faqyeah

import android.app.Activity
import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.view.Display

/** The app icon. Works out which screen the guide belongs on, opens the reader there and leaves. */
class LauncherActivity : Activity() {
    override fun onCreate(state: Bundle?) { super.onCreate(state); Screens.openReader(this); finish() }
}

object Screens {
    fun all(c: Context): List<Display> = (c.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager).displays.filter { it.flags and Display.FLAG_PRIVATE == 0 && it.state != Display.STATE_OFF }
    @Suppress("DEPRECATION")
    private fun describe(d: Display) = Point().let { d.getRealSize(it); Logic.Screen(d.displayId, it.x, it.y, d.name.orEmpty()) }
    fun preferred(c: Context): Int? = Logic.companion(all(c).map(::describe))

    fun openReader(c: Context) {
        val here = ReaderActivity.current?.screen()
        start(c, here ?: if (c.prefs.getBoolean("auto", true)) preferred(c) else null, 0)
    }
    /** Move an open reader to the next screen. The library is saved, so the reader simply starts again there. */
    fun move(a: ReaderActivity) {
        val ids = all(a).map { it.displayId }; if (ids.size < 2) return
        start(a, ids[(ids.indexOf(a.screen()) + 1) % ids.size], Intent.FLAG_ACTIVITY_CLEAR_TASK)
    }
    private fun start(c: Context, display: Int?, flags: Int) {
        val i = Intent(c, ReaderActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or flags)
        if (display == null) { c.startActivity(i); return }
        try { c.startActivity(i, ActivityOptions.makeBasic().setLaunchDisplayId(display).toBundle()) }
        catch (e: SecurityException) { c.startActivity(i) }        // some makers keep other apps off their second screen
    }
}
