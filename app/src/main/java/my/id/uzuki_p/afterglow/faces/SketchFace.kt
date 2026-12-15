package my.id.uzuki_p.afterglow.faces

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import my.id.uzuki_p.afterglow.Fonts
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/** A 360-unit drawing surface with a shared, stationary clock and date. */
class SketchFace(ctx: Context, private val face: Face) : FaceRenderer {
    override val introSeconds = if (face == Face.Lyra) 2.8f else 2.2f
    override val changeSeconds = 1.15f
    override var contentBottom = 0f
        private set
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        textAlign = Paint.Align.CENTER
    }
    private val numerals = when (face) {
        Face.Pulse -> Typeface.MONOSPACE
        Face.Crane -> Fonts.fraunces(ctx, 260)
        else -> Fonts.shoulders(ctx, 280)
    }
    private val date = Fonts.fraunces(ctx, 380, 14)
    private val path = Path()
    private val stars = floatArrayOf(-64f,-13f, -75f,-76f, -34f,-52f, 0f,-58f, 34f,-52f,
        75f,-76f, 64f,-13f, 69f,13f, 46f,36f, 0f,50f, -46f,36f, -69f,13f, -64f,-13f)

    override fun draw(c: Canvas, w: Float, h: Float, u: Float, s: FaceState) {
        val scale = minOf(u, h / 500f)
        val y = h * .43f
        c.save()
        c.translate(w / 2, y)
        c.scale(scale, scale)
        c.translate(0f, -68f)
        ink.style = Paint.Style.STROKE
        ink.strokeWidth = 1.5f
        when (face) {
            Face.Lyra -> lyra(c, s)
            Face.Crane -> crane(c, s)
            else -> pulse(c, s)
        }
        ink.style = Paint.Style.FILL
        val reveal = Ease.outCubic(Ease.span(s.intro, .15f, .74f))
        ink.color = Ink.withAlpha(s.accent, reveal)
        ink.typeface = numerals
        ink.textSize = when (face) { Face.Lyra -> 106f; Face.Crane -> 78f; else -> 68f }
        c.drawText(clockText(s), 0f, 158f + (1 - reveal) * 12, ink)
        ink.typeface = date
        ink.textSize = 17f
        ink.color = Ink.withAlpha(0xffbbb6b1.toInt(), Ease.span(s.intro, .4f, .9f))
        c.drawText(dateText(s), 0f, 194f, ink)
        contentBottom = y + 132 * scale
        c.restore()
    }

    private fun lyra(c: Canvas, s: FaceState) {
        val t = Ease.span(s.intro, 0f, .8f) * 12
        for (i in 0 until 12) {
            val x = stars[i*2]
            val y = stars[i*2+1]
            val f = Ease.clamp01(t - i)
            ink.color = Ink.withAlpha(s.accent, .62f)
            ink.style = Paint.Style.STROKE
            c.drawLine(x, y, Ease.lerp(x, stars[i*2+2], f), Ease.lerp(y, stars[i*2+3], f), ink)
            ink.style = Paint.Style.FILL
            ink.color = Ink.withAlpha(s.accent, f)
            c.drawCircle(x, y, 2.4f + 4 * (1 - f), ink)
        }
        val blink = if (s.intro < 1) Ease.span(s.intro, .72f, 1f) else s.change
        val eye = abs(2 * blink - 1).coerceAtMost(.5f) * 2
        ink.style = Paint.Style.STROKE
        ink.color = Ink.withAlpha(s.accent, Ease.span(s.intro, .5f, .75f))
        for (side in listOf(-1f, 1f)) {
            c.save()
            c.scale(side, 1f)
            c.drawOval(26f, -10f - eye * 8, 30f, -9f + eye * 8, ink)
            c.drawArc(0f, 1f, 16f, 15f, 0f, 180f, false, ink)
            for (i in -1..1) c.drawLine(44f, 10f + i * 6, 95f, 10f + i * 14, ink)
            val r = 7f + 3f * sin(blink * PI).toFloat()
            c.drawLine(105f-r, -47f, 105f+r, -47f, ink)
            c.drawLine(105f, -47f-r, 105f, -47f+r, ink)
            c.restore()
        }
    }

    private fun crane(c: Canvas, s: FaceState) {
        val open = Ease.outCubic(Ease.span(s.intro, .05f, .82f))
        val beat = sin(s.change * PI).toFloat()
        fun fold(shade: Float, ax: Float, ay: Float, bx: Float, by: Float, cx: Float, cy: Float) {
            path.rewind()
            path.moveTo(ax, ay)
            path.lineTo(bx, by)
            path.lineTo(cx, cy)
            path.close()
            ink.style = Paint.Style.FILL
            ink.color = Ink.withAlpha(s.accent, shade * open)
            c.drawPath(path, ink)
            ink.style = Paint.Style.STROKE
            ink.color = Ink.withAlpha(s.accent, .86f * open)
            c.drawPath(path, ink)
        }
        c.translate(0f, (1 - open) * 36 - beat * 6)
        fold(.12f, -34f, 19f, 4f, 1f, -50 * open, 8 - 102 * open + beat * 42)
        fold(.18f, -26f, 30f, -92 * open, -38 * open, -56f, 23f)
        fold(.5f, -92 * open, -38 * open, -79 * open, -23 * open, -121 * open, -15 * open)
        fold(.23f, -56f, 23f, 120 * open, -29 * open, 14f, 47f)
        fold(.42f, -56f, 23f, 14f, 47f, -8f, 12f)
        fold(.09f, -8f, 12f, 30f, 17f, 76 * open, 30 - 119 * open + beat * 65)
        fold(.28f, -8f, 12f, 14f, 47f, 76 * open, 30 - 119 * open + beat * 65)
    }

    private fun pulse(c: Canvas, s: FaceState) {
        val scan = if (s.intro < 1) s.intro else s.change
        ink.style = Paint.Style.FILL
        ink.color = Ink.withAlpha(s.accent, .29f * s.intro)
        for (x in -8..8) for (y in -4..4) c.drawCircle(x * 16f, y * 16f, .85f, ink)
        ink.style = Paint.Style.STROKE
        ink.strokeWidth = 2f
        path.rewind()
        val end = (256 * s.intro).toInt()
        for (i in 0..end) {
            val x = i - 128f
            val signal = sin(x * .19f) * 46 * exp(-x*x / 2900f)
            val y = signal * (1 + .42f * sin(scan * PI * 4).toFloat())
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        ink.color = s.accent
        c.drawPath(path, ink)
        ink.color = Ink.withAlpha(s.accent, sin(scan * PI).toFloat())
        c.drawLine(256 * scan - 128, -64f, 256 * scan - 128, 64f, ink)
    }
}
