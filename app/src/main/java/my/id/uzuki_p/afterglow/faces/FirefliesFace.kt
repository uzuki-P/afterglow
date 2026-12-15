package my.id.uzuki_p.afterglow.faces

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import my.id.uzuki_p.afterglow.Fonts
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Hundreds of points of light trace the outline of the time. On appearing they fly in
 * from the dark in a left-to-right wave; when the minute turns they regroup into the new digits.
 */
class FirefliesFace(ctx: Context) : FaceRenderer {
    override var contentBottom = 0f
        private set
    override val introSeconds = 3.0f
    override val changeSeconds = 1.9f

    private val n = 380
    private val strays = 16
    private val total = n + strays
    private val sx = FloatArray(total); private val sy = FloatArray(total)
    private val cx = FloatArray(total); private val cy = FloatArray(total)
    private val tx = FloatArray(total); private val ty = FloatArray(total)
    private val delay = FloatArray(total)
    private val glow = FloatArray(total)
    private val size = FloatArray(total)
    private val flick = FloatArray(total)

    private val glyph = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.shoulders(ctx, 500, 72); textAlign = Paint.Align.CENTER
    }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.fraunces(ctx, 350, 14); textAlign = Paint.Align.CENTER
    }
    private val path = Path()
    private val pos = FloatArray(2)

    private var key = -1
    private var sizeKey = 0f
    private var mode = Mode.None
    private var textBottom = 0f

    private enum class Mode { None, Intro, Change }

    override fun draw(c: Canvas, w: Float, h: Float, u: Float, s: FaceState) {
        val k = minuteKey(s)
        val introRunning = s.intro < 1f
        if (sizeKey != w * 10000 + h) {
            sizeKey = w * 10000 + h
            key = k
            target(clockText(s), w, h, u)
            scatterIn(w, h, u)
            mode = Mode.Intro
        } else if (k != key) {
            key = k
            regroup(clockText(s), w, h, u)
            mode = Mode.Change
        } else if (introRunning && mode != Mode.Intro && s.intro < 0.05f) {
            scatterIn(w, h, u)
            mode = Mode.Intro
        }

        val p = when (mode) {
            Mode.Intro -> s.intro
            Mode.Change -> s.change
            Mode.None -> 1f
        }
        val spread = if (mode == Mode.Intro) 0.45f else 0.4f
        for (i in 0 until total) {
            val local = Ease.inOutCubic(Ease.clamp01((p - delay[i] * spread) / (1 - spread)))
            val a = 1 - local
            val x = a * a * sx[i] + 2 * a * local * cx[i] + local * local * tx[i]
            val y = a * a * sy[i] + 2 * a * local * cy[i] + local * local * ty[i]
            // In flight they flicker; settled, each keeps its own steady glow.
            val flying = local > 0f && local < 1f
            val alpha = if (flying) glow[i] * (0.55f + 0.45f * sin(s.introSec * 14 + flick[i])) else glow[i]
            val fadeIn = if (mode == Mode.Intro) Ease.span(p, delay[i] * spread * 0.5f, delay[i] * spread * 0.5f + 0.15f) else 1f
            dot.color = Ink.withAlpha(s.accent, alpha * fadeIn)
            c.drawCircle(x, y, size[i] * u * (if (flying) 1.25f else 1f), dot)
        }

        if (p >= 1f) mode = Mode.None

        small.color = Ink.withAlpha(Ink.ASH, if (s.intro < 1f) Ease.span(s.intro, 0.7f, 1f) else 1f)
        small.textSize = 17 * u
        c.drawText(dateText(s), w / 2, textBottom + 52 * u, small)
        contentBottom = textBottom + 58 * u
    }

    /** Sample the outline of [text] evenly into the first [n] targets; strays ring the digits. */
    private fun target(text: String, w: Float, h: Float, u: Float) {
        glyph.textSize = 200 * u
        val maxW = w - 40 * u
        val tw = glyph.measureText(text)
        if (tw > maxW) glyph.textSize *= maxW / tw
        val baseline = h * 0.47f
        path.reset()
        glyph.getTextPath(text, 0, text.length, w / 2, baseline, path)
        textBottom = baseline

        var length = 0f
        var pm = PathMeasure(path, false)
        do { length += pm.length } while (pm.nextContour())
        val step = length / n
        pm = PathMeasure(path, false)
        var i = 0
        var carry = 0f
        do {
            var d = carry
            while (d < pm.length && i < n) {
                pm.getPosTan(d, pos, null)
                tx[i] = pos[0]; ty[i] = pos[1]; i++
                d += step
            }
            carry = d - pm.length
        } while (pm.nextContour() && i < n)
        while (i < n) { tx[i] = tx[i - 1]; ty[i] = ty[i - 1]; i++ }

        val r = Random(key.toLong() * 31 + 7)
        val top = baseline - glyph.textSize * 0.75f
        for (j in n until total) {
            val ang = r.nextFloat() * 6.283f
            val rad = (0.62f + r.nextFloat() * 0.45f) * w * 0.5f
            tx[j] = w / 2 + cos(ang) * rad
            ty[j] = (top + baseline) / 2 + sin(ang) * rad * 0.9f
        }
        val rs = Random(11)
        for (j in 0 until total) {
            glow[j] = if (j >= n) 0.25f + rs.nextFloat() * 0.25f else 0.6f + rs.nextFloat() * 0.4f
            size[j] = if (j >= n) 1.1f + rs.nextFloat() * 0.6f else 1.3f + rs.nextFloat() * 0.9f
            flick[j] = rs.nextFloat() * 6.283f
        }
    }

    private fun scatterIn(w: Float, h: Float, u: Float) {
        val r = Random(System.nanoTime())
        for (i in 0 until total) {
            sx[i] = r.nextFloat() * w
            sy[i] = r.nextFloat() * h
            cx[i] = (sx[i] + tx[i]) / 2 + (r.nextFloat() - 0.5f) * 240 * u
            cy[i] = (sy[i] + ty[i]) / 2 + (r.nextFloat() - 0.5f) * 240 * u
            delay[i] = Ease.clamp01(tx[i] / w * 0.85f + r.nextFloat() * 0.15f)
        }
    }

    private fun regroup(text: String, w: Float, h: Float, u: Float) {
        for (i in 0 until total) { sx[i] = tx[i]; sy[i] = ty[i] }
        target(text, w, h, u)
        val r = Random(System.nanoTime())
        for (i in 0 until total) {
            cx[i] = (sx[i] + tx[i]) / 2 + (r.nextFloat() - 0.5f) * 120 * u
            cy[i] = (sy[i] + ty[i]) / 2 - r.nextFloat() * 90 * u
            delay[i] = Ease.clamp01(tx[i] / w * 0.8f + r.nextFloat() * 0.2f)
        }
    }
}
