package app.faqyeah

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Reads the words in a picture of a game, entirely on this device. The picture is never stored or sent anywhere. */
class Words private constructor(c: Context) {
    data class Line(val text: String, val box: Rect)
    private val env = OrtEnvironment.getEnvironment()
    private fun model(c: Context, name: String): OrtSession = OrtSession.SessionOptions().use { o -> o.setIntraOpNumThreads(min(4, Runtime.getRuntime().availableProcessors())); env.createSession(c.assets.open("ocr/$name").use { it.readBytes() }, o) }
    private val finder = model(c, "find.onnx"); private val reader = model(c, "read.onnx")
    private val letters = listOf("") + c.assets.open("ocr/letters.txt").bufferedReader().readLines() + " "

    /** [size] is how large the picture is looked at. Pixel letters that defeat one size are often clear at another. */
    fun read(b: Bitmap, size: Int = 960): List<Line> = find(b, size).mapNotNull { r -> line(b, r)?.let { Line(it, r) } }

    /** The picture's part [from] drawn at [w] x [h], as the blue, green and red planes the models expect. */
    private fun planes(b: Bitmap, from: Rect, w: Int, h: Int, wide: Int = w, value: (Int, Int) -> Float): FloatBuffer {
        val s = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); Canvas(s).drawBitmap(b, from, Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
        val px = IntArray(w * h); s.getPixels(px, 0, w, 0, 0, w, h); s.recycle()
        val out = ByteBuffer.allocateDirect(3 * wide * h * 4).order(ByteOrder.nativeOrder()).asFloatBuffer(); val plane = wide * h
        for (y in 0 until h) for (x in 0 until w) { val p = px[y * w + x]; val i = y * wide + x; out.put(i, value(0, p and 255)); out.put(plane + i, value(1, p shr 8 and 255)); out.put(2 * plane + i, value(2, p shr 16 and 255)) }
        return out
    }
    /** Where the text is. The model marks each pixel as text or not, and each connected patch becomes one box. */
    private fun find(b: Bitmap, size: Int): List<Rect> {
        val k = size.toFloat() / max(b.width, b.height); val w = max(32, (b.width * k / 32).roundToInt() * 32); val h = max(32, (b.height * k / 32).roundToInt() * 32)
        val mean = floatArrayOf(.485f, .456f, .406f); val dev = floatArrayOf(.229f, .224f, .225f)
        val map = OnnxTensor.createTensor(env, planes(b, Rect(0, 0, b.width, b.height), w, h) { ch, v -> (v / 255f - mean[ch]) / dev[ch] }, longArrayOf(1, 3, h.toLong(), w.toLong())).use { t -> finder.run(mapOf(finder.inputNames.first() to t)).use { r -> FloatArray(w * h).also { (r[0] as OnnxTensor).floatBuffer.get(it) } } }
        return Logic.patches(map, w, h).map { p -> Rect((p[0] * b.width / w).toInt(), (p[1] * b.height / h).toInt(), ceil(p[2] * b.width / w).toInt(), ceil(p[3] * b.height / h).toInt()).apply { intersect(0, 0, b.width, b.height) } }
            .filter { it.width() >= 6 && it.height() >= 6 }.sortedWith(compareBy({ it.top / 24 }, { it.left })).take(60)
    }
    private fun line(b: Bitmap, r: Rect): String? {
        val w = (48f * r.width() / r.height()).let { ceil(it).toInt() }.coerceIn(48, 1600); val wide = max(320, w)
        return OnnxTensor.createTensor(env, planes(b, r, w, 48, wide) { _, v -> v / 127.5f - 1f }, longArrayOf(1, 3, 48, wide.toLong())).use { t -> reader.run(mapOf(reader.inputNames.first() to t)).use { o ->
            val x = o[0] as OnnxTensor; val n = x.info.shape[2].toInt(); val steps = x.info.shape[1].toInt(); Logic.letters(FloatArray(n * steps).also { x.floatBuffer.get(it) }, steps, n, letters) } }
    }
    companion object {
        @Volatile private var one: Words? = null
        fun get(c: Context): Words = one ?: synchronized(this) { one ?: Words(c.applicationContext).also { one = it } }
        /** Is there nothing on this picture? Protected video and sleeping screens come out black. */
        fun blank(b: Bitmap): Boolean { for (y in 1..24) for (x in 1..24) { val p = b.getPixel(b.width * x / 26, b.height * y / 26); if ((p and 255) + (p shr 8 and 255) + (p shr 16 and 255) > 36) return false }; return true }
    }
}
