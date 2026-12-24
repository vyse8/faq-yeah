package app.faqyeah

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import kotlin.math.max

/**
 * Lets the reader look at the game's screen when "Where am I?" is tapped. Android asks the person first and shows a sign for as
 * long as it is allowed. Between looks nothing is received: the screen is only connected for the moment a look takes.
 */
class Eyes : Service() {
    private val ui = Handler(Looper.getMainLooper())
    private var projection: MediaProjection? = null
    private var mirror: VirtualDisplay? = null
    private var pictures: ImageReader? = null
    override fun onBind(i: Intent?) = null

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        if (i == null || i.action == STOP) { stopSelf(); return START_NOT_STICKY }
        val nm = getSystemService(NotificationManager::class.java); nm.createNotificationChannel(NotificationChannel("eyes", getString(R.string.eyes_channel), NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(this, 1, Intent(this, Eyes::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, "eyes").setSmallIcon(R.drawable.ic_eye).setContentTitle(getString(R.string.eyes_title)).setContentText(getString(R.string.eyes_text)).setOngoing(true).addAction(Notification.Action.Builder(null, getString(R.string.eyes_stop), stop).build()).build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION) else startForeground(7, n)
        val ok = runCatching {
            @Suppress("DEPRECATION") val data = (if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra("data", Intent::class.java) else i.getParcelableExtra("data"))!!
            val p = getSystemService(MediaProjectionManager::class.java).getMediaProjection(i.getIntExtra("code", 0), data)!!
            p.registerCallback(object : MediaProjection.Callback() { override fun onStop() { stopSelf() } }, ui); projection = p
            val s = size(); mirror = p.createVirtualDisplay("Where am I", s.x, s.y, resources.displayMetrics.densityDpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, null, null, ui); on = this
        }.isSuccess
        if (!ok) stopSelf(); ReaderActivity.current?.eyesOpen(ok)
        return START_NOT_STICKY
    }
    override fun onDestroy() { if (on === this) on = null; mirror?.release(); pictures?.close(); runCatching { projection?.stop() }; ReaderActivity.current?.eyesClosed(); super.onDestroy() }

    /** The main screen's size, brought down to what reading needs. */
    @Suppress("DEPRECATION")
    private fun size(): Point { val p = Point(); getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY).getRealSize(p); val k = minOf(1f, 1600f / max(p.x, p.y)); return Point((p.x * k).toInt() and 1.inv(), (p.y * k).toInt() and 1.inv()) }

    /** One picture of the main screen, or null. Call from a background thread. */
    @Synchronized fun look(): Bitmap? {
        val m = mirror ?: return null; val s = size(); var r = pictures
        if (r == null || r.width != s.x || r.height != s.y) { r?.close(); r = ImageReader.newInstance(s.x, s.y, PixelFormat.RGBA_8888, 2); pictures = r; m.resize(s.x, s.y, resources.displayMetrics.densityDpi) }
        var last: Bitmap? = null; val end = System.currentTimeMillis() + 2500
        try {
            while (true) { r.acquireLatestImage()?.close() ?: break }
            m.surface = r.surface
            while (System.currentTimeMillis() < end) {
                Thread.sleep(60); val img = r.acquireLatestImage() ?: continue
                img.use { val p = it.planes[0]; val wide = p.rowStride / p.pixelStride; val b = Bitmap.createBitmap(wide, it.height, Bitmap.Config.ARGB_8888); b.copyPixelsFromBuffer(p.buffer); last = if (wide == it.width) b else Bitmap.createBitmap(b, 0, 0, it.width, it.height) }
                if (!Words.blank(last!!)) break
            }
        } finally { runCatching { m.surface = null } }
        return last
    }

    companion object {
        /** Set while the person's permission lasts. */
        @Volatile var on: Eyes? = null; private set
        private const val STOP = "stop"
        fun ask(c: Context): Intent = c.getSystemService(MediaProjectionManager::class.java).run { if (Build.VERSION.SDK_INT >= 34) createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay()) else createScreenCaptureIntent() }
        fun open(c: Context, code: Int, data: Intent) { c.startForegroundService(Intent(c, Eyes::class.java).putExtra("code", code).putExtra("data", data)) }
        fun close(c: Context) { c.stopService(Intent(c, Eyes::class.java)) }
    }
}
