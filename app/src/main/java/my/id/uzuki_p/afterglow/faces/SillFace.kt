package my.id.uzuki_p.afterglow.faces

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import my.id.uzuki_p.afterglow.Fonts
import kotlin.math.PI
import kotlin.math.sin

/**
 * A ledge with the time hanging beneath it and someone resting on top.
 * [Sitter.Cat]: a loaf of a cat draws itself in one line, looks at you, blinks, and dozes.
 * [Sitter.Peek]: a cat-eared girl grabs the ledge, pops up to peek over it, and blinks.
 * When the minute turns the sitter twitches an ear and the changed figures drop in from the ledge.
 */
class SillFace(private val ctx: Context, private val sitter: Sitter) : FaceRenderer {
    enum class Sitter { Cat, Peek }

    override var contentBottom = 0f
        private set
    override val introSeconds = 3.6f
    override val changeSeconds = 1.7f

    private val big = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Fonts.shoulders(ctx, 500, 72) }
    private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.fraunces(ctx, 350, 14); textAlign = Paint.Align.CENTER
    }
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val picPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val bounds = Rect()
    private val oval = RectF()
    private val work = Path()
    private val drawn = Path()

    private var shownText = ""
    private var oldText = ""
    private var turning = false

    // Cat, in local units: origin where the cat sits on the ledge, y up is negative.
    private val catBody = Path().apply {
        moveTo(-62f, 0f)
        cubicTo(-67f, -14f, -63f, -30f, -53f, -38f)
        cubicTo(-58f, -44f, -58f, -56f, -52f, -64f)
        quadTo(-30f, -76f, -8f, -62f)
        cubicTo(-6f, -54f, -8f, -46f, -12f, -42f)
        cubicTo(10f, -50f, 50f, -46f, 62f, -24f)
        cubicTo(68f, -12f, 66f, -4f, 60f, 0f)
    }
    private val catEarL = floatArrayOf(-51f, -63.5f, -55f, -85f, -41f, -68.4f)
    private val catEarR = floatArrayOf(-19f, -67.4f, -7f, -85f, -9f, -62f)

    // Peek: the girl's head behind the ledge, in local units.
    private val peekHead = Path().apply {
        moveTo(-54f, 0f)
        cubicTo(-58f, -40f, -36f, -70f, 0f, -70f)
        cubicTo(36f, -70f, 58f, -40f, 54f, 0f)
    }
    private val peekBangs = Path().apply {
        moveTo(-50f, -30f)
        quadTo(-40f, -36f, -34f, -50f)
        quadTo(-30f, -38f, -18f, -32f)
        quadTo(-12f, -44f, -6f, -56f)
        quadTo(-2f, -42f, 6f, -34f)
        quadTo(14f, -44f, 16f, -54f)
        quadTo(22f, -40f, 32f, -34f)
        quadTo(38f, -42f, 38f, -50f)
        quadTo(44f, -40f, 50f, -30f)
    }
    private val peekLocks = Path().apply {
        moveTo(-50f, -32f); cubicTo(-56f, -18f, -52f, -6f, -60f, 6f)
        moveTo(50f, -32f); cubicTo(56f, -18f, 52f, -6f, 60f, 6f)
    }
    private val peekEarL = floatArrayOf(-44f, -50f, -52f, -92f, -18f, -67f)
    private val peekEarR = floatArrayOf(18f, -67f, 52f, -92f, 44f, -50f)

    override fun draw(c: Canvas, w: Float, h: Float, u: Float, s: FaceState) {
        val p = s.intro
        val text = clockText(s)
        if (shownText.isNotEmpty() && text != shownText && p >= 1f) { oldText = shownText; turning = true }
        shownText = text
        if (s.change >= 1f || p < 1f) turning = false
        val t = if (turning) s.change else 1f

        val cx = w / 2
        val sillY = h * 0.40f
        val m = 30 * u

        // The ledge opens from the centre, with a shorter lip under it.
        val open = Ease.outCubic(Ease.span(p, 0f, 0.22f))
        pen.color = Ink.ASH
        pen.strokeWidth = 1.2f * u
        val half = (w / 2 - m) * open
        c.drawLine(cx - half, sillY, cx + half, sillY, pen)
        pen.color = Ink.SOOT
        c.drawLine(cx - half * 0.86f, sillY + 6 * u, cx + half * 0.86f, sillY + 6 * u, pen)

        val picture = if (sitter == Sitter.Peek) my.id.uzuki_p.afterglow.Outline.load(ctx) else null
        val k = 1.15f * u
        if (picture != null) drawPicture(c, picture, p, t, w, h, u, s, sillY)
        else {
        c.save()
        c.translate(if (sitter == Sitter.Cat) cx + 34 * u else cx, sillY - 0.6f * u)
        c.scale(k, k)
        when (sitter) {
            Sitter.Cat -> drawCat(c, p, t, k, u, s)
            Sitter.Peek -> drawPeek(c, p, t, k, u, s, sillY)
        }
        c.restore()
        }

        // The time hangs under the ledge: it rises out from behind it, and changed figures drop in.
        big.textSize = 150 * u
        val maxW = w - 2 * m
        if (big.measureText(text) > maxW) big.textSize *= maxW / big.measureText(text)
        big.getTextBounds("0", 0, 1, bounds)
        val capH = -bounds.top.toFloat()
        val base = sillY + 34 * u + capH
        val x0 = cx - big.measureText(text) / 2
        c.save()
        c.clipRect(0f, sillY + 7 * u, w, h)
        big.color = s.accent
        if (turning) {
            val keep = if (oldText.length == text.length) oldText.indices.firstOrNull { oldText[it] != text[it] } ?: text.length else 0
            c.drawText(text, 0, keep, x0, base, big)
            val ox = if (keep > 0) x0 + big.measureText(oldText, 0, keep) else cx - big.measureText(oldText) / 2
            val out = Ease.inOutCubic(Ease.span(t, 0.15f, 0.55f))
            big.color = Ink.withAlpha(s.accent, 1 - out)
            c.drawText(oldText, keep, oldText.length, ox, base + out * 60 * u, big)
            val drop = Ease.outBack(Ease.span(t, 0.45f, 0.95f))
            big.color = s.accent
            c.drawText(text, keep, text.length, x0 + big.measureText(text, 0, keep), base - (1 - drop) * (capH + 40 * u), big)
        } else {
            val rise = Ease.outCubic(Ease.span(p, 0.6f, 0.9f))
            c.drawText(text, x0, base + (1 - rise) * (capH + 40 * u), big)
        }
        c.restore()

        small.textSize = 17 * u
        small.color = Ink.withAlpha(Ink.ASH, Ease.span(p, 0.82f, 1f))
        c.drawText(dateText(s), cx, base + 48 * u, small)
        contentBottom = base + 54 * u
    }

    /**
     * The owner's traced picture: it pops up from behind the ledge with a little overshoot,
     * a sparkle on each side; on a minute turn it hops once.
     */
    private fun drawPicture(c: Canvas, bmp: android.graphics.Bitmap, p: Float, t: Float, w: Float, h: Float, u: Float, s: FaceState, sillY: Float) {
        val maxW = w - 70 * u
        val maxH = sillY - h * 0.07f
        val scale = minOf(maxW / bmp.width, maxH / bmp.height)
        val dw = bmp.width * scale; val dh = bmp.height * scale
        val up = Ease.outBack(Ease.span(p, 0.15f, 0.5f))
        if (up <= 0f) return
        val hop = if (t < 1f) sin(Ease.span(t, 0f, 0.45f) * PI).toFloat() * 10 * u else 0f
        val top = sillY - 1 * u - dh + (1 - up) * (dh + 10 * u) - hop
        oval.set(w / 2 - dw / 2, top, w / 2 + dw / 2, top + dh)
        c.save()
        c.clipRect(0f, 0f, w, sillY - 1 * u)
        picPaint.color = s.accent
        c.drawBitmap(bmp, null, oval, picPaint)
        c.restore()
        val spark = if (t < 1f) Ease.span(t, 0.15f, 0.7f) else Ease.span(p, 0.5f, 0.8f)
        if (spark > 0f && spark < 1f) {
            val r = 9 * u * sin(spark * PI).toFloat()
            sparkle(c, oval.left - 6 * u, oval.top + dh * 0.25f, r, s.accent)
            sparkle(c, oval.right + 6 * u, oval.top + dh * 0.15f, r * 0.75f, s.accent)
        }
    }

    private fun drawCat(c: Canvas, p: Float, t: Float, k: Float, u: Float, s: FaceState) {
        pen.color = s.accent
        pen.strokeWidth = 1.7f * u / k
        trimPath(catBody, Ease.inOutCubic(Ease.span(p, 0.14f, 0.56f)), drawn)
        c.drawPath(drawn, pen)

        // The tail wraps along the ledge in front of the body; on a minute turn the tip flicks.
        val flick = if (t < 1f) sin(Ease.span(t, 0f, 0.6f) * PI).toFloat() else 0f
        work.reset()
        work.moveTo(60f, 0f)
        work.cubicTo(72f, 0f, 70f, -3f, 40f, -3f)
        work.cubicTo(10f, -3f, -10f, -2f, -22f - 4f * flick, -6f - 10f * flick)
        work.quadTo(-28f - 6f * flick, -10f - 14f * flick, -24f, -14f - 12f * flick)
        trimPath(work, Ease.inOutCubic(Ease.span(p, 0.5f, 0.66f)), drawn)
        c.drawPath(drawn, pen)

        // Ears pop up once the head is drawn; on a minute turn the right one twitches.
        val ears = Ease.outBack(Ease.span(p, 0.52f, 0.64f))
        if (ears > 0f) {
            ear(c, catEarL, ears, 0f)
            ear(c, catEarR, ears, -14f * twitch(t))
        }

        // Whiskers, staggered.
        pen.color = Ink.ASH
        pen.strokeWidth = 1f * u / k
        val wh = arrayOf(
            floatArrayOf(-44f, -49f, -64f, -52f), floatArrayOf(-44f, -47f, -62f, -43f),
            floatArrayOf(-19f, -49f, 0f, -53f), floatArrayOf(-19f, -47f, -1f, -44f),
        )
        for ((i, l) in wh.withIndex()) {
            val a = Ease.outCubic(Ease.span(p, 0.6f + i * 0.025f, 0.68f + i * 0.025f))
            if (a > 0f) c.drawLine(l[0], l[1], l[0] + (l[2] - l[0]) * a, l[1] + (l[3] - l[1]) * a, pen)
        }
        // Nose.
        if (p > 0.58f) {
            fill.color = Ink.withAlpha(s.accent, Ease.span(p, 0.58f, 0.62f))
            work.reset(); work.moveTo(-34f, -52f); work.lineTo(-28f, -52f); work.lineTo(-31f, -48.5f); work.close()
            c.drawPath(work, fill)
        }

        // Eyes: open wide, one slow blink, then settle half closed, content.
        val o = catEyes(p, t)
        if (p > 0.58f) for (ex in floatArrayOf(-41f, -21f)) catEye(c, ex, -57f, o, u, k, s.accent)
    }

    private fun catEyes(p: Float, t: Float): Float {
        if (t < 1f) {
            val b = Ease.span(t, 0.3f, 0.7f)
            return Ease.lerp(0.3f, 1f, sin(b * PI).toFloat())
        }
        return when {
            p < 0.6f -> 0f
            p < 0.66f -> Ease.outCubic(Ease.span(p, 0.6f, 0.66f))
            p < 0.74f -> 1f
            p < 0.77f -> 1 - Ease.span(p, 0.74f, 0.77f)
            p < 0.8f -> Ease.span(p, 0.77f, 0.8f)
            p < 0.88f -> 1f
            else -> Ease.lerp(1f, 0.3f, Ease.inOutCubic(Ease.span(p, 0.88f, 1f)))
        }
    }

    private fun catEye(c: Canvas, x: Float, y: Float, o: Float, u: Float, k: Float, color: Int) {
        pen.color = color
        pen.strokeWidth = 1.4f * u / k
        val hw = 5f
        work.reset()
        work.moveTo(x - hw, y)
        work.quadTo(x, y + 3.5f, x + hw, y) // lower lid
        if (o > 0.15f) {
            work.moveTo(x - hw, y)
            work.quadTo(x, y - 8f * o, x + hw, y) // upper lid
            c.drawPath(work, pen)
            if (o > 0.45f) {
                fill.color = color
                oval.set(x - 1.1f, y - 3.6f * o, x + 1.1f, y + 1.6f)
                c.drawOval(oval, fill)
            }
        } else c.drawPath(work, pen)
    }

    private fun drawPeek(c: Canvas, p: Float, t: Float, k: Float, u: Float, s: FaceState, sillY: Float) {
        val stroke = 1.6f * u / k
        // Hands grab the ledge first.
        val grab = Ease.outBack(Ease.span(p, 0.12f, 0.24f))
        pen.color = s.accent
        pen.strokeWidth = stroke
        if (grab > 0f) for (hx in floatArrayOf(-34f, 34f)) {
            for (f in 0 until 3) {
                val fx = hx - 7f + f * 7f
                oval.set(fx - 3.6f, -6.5f * grab, fx + 3.6f, 1.5f)
                c.drawArc(oval, 180f, 180f, false, pen)
            }
        }

        // Then she pops up from behind the ledge, overshooting a little.
        val up = Ease.outBack(Ease.span(p, 0.24f, 0.5f))
        if (up <= 0f) return
        c.save()
        c.clipRect(-200f, -400f, 200f, -0.8f)
        c.translate(0f, (1 - up) * 80f)
        pen.strokeWidth = stroke
        pen.color = s.accent
        c.drawPath(peekHead, pen)
        val twitchR = -16f * twitch(t)
        val ears = Ease.outBack(Ease.span(p, 0.42f, 0.56f))
        ear(c, peekEarL, ears, 0f, inner = true)
        ear(c, peekEarR, ears, twitchR, inner = true)
        pen.color = s.accent
        c.drawPath(peekBangs, pen)
        pen.color = Ink.ASH
        c.drawPath(peekLocks, pen)

        // Big eyes under the fringe: they blink once on arrival, and on each minute turn.
        val o = when {
            t < 1f -> 1 - sin(Ease.span(t, 0.2f, 0.5f) * PI).toFloat()
            p < 0.68f -> 1f
            p < 0.76f -> 1 - sin(Ease.span(p, 0.68f, 0.76f) * PI).toFloat()
            else -> 1f
        }
        for (ex in floatArrayOf(-21f, 21f)) peekEye(c, ex, -16f, o, ex > 0, u, k, s.accent)
        // A little blush on each cheek.
        pen.color = Ink.withAlpha(s.accent, 0.7f * Ease.span(p, 0.7f, 0.85f))
        pen.strokeWidth = 1f * u / k
        for (bx in floatArrayOf(-33f, 27f)) for (i in 0 until 3) {
            val x = bx + i * 3f
            c.drawLine(x + 1.4f, -5.5f, x - 0.6f, -2.5f, pen)
        }
        c.restore()

        // A sparkle pops by her hair as she arrives, and again on each minute turn.
        val spark = if (t < 1f) Ease.span(t, 0.25f, 0.8f) else Ease.span(p, 0.58f, 0.86f)
        if (spark > 0f && spark < 1f) sparkle(c, 62f, -76f, 8f * sin(spark * PI).toFloat(), s.accent)
    }

    private fun peekEye(c: Canvas, x: Float, y: Float, o: Float, right: Boolean, u: Float, k: Float, color: Int) {
        val dir = if (right) 1f else -1f
        pen.color = color
        if (o < 0.25f) {
            pen.strokeWidth = 2.2f * u / k
            work.reset(); work.moveTo(x - 9f, y); work.quadTo(x, y + 5f, x + 9f, y)
            c.drawPath(work, pen)
            return
        }
        // Upper lash, heavier, with a flick at the outer corner.
        pen.strokeWidth = 2.6f * u / k
        work.reset()
        work.moveTo(x - 8f * dir, y - 6f * o)
        work.quadTo(x + 1f * dir, y - 12f * o, x + 9f * dir, y - 6f * o)
        work.lineTo(x + 11f * dir, y - 3f * o)
        c.drawPath(work, pen)
        // Iris and pupil, with one highlight.
        pen.strokeWidth = 1.3f * u / k
        oval.set(x - 6f, y - 8f * o, x + 6f, y + 7f * o)
        c.drawOval(oval, pen)
        fill.color = color
        oval.set(x - 2.4f, y - 3f * o, x + 2.4f, y + 4f * o)
        c.drawOval(oval, fill)
        c.drawCircle(x - 2.6f * dir, y - 4.5f * o, 1.6f, fill)
        // Lower lash.
        pen.strokeWidth = 1f * u / k
        c.drawLine(x - 3f, y + 9.5f * o, x + 3f, y + 9.5f * o, pen)
    }

    /** An ear as three points (base, tip, base), scaled up from its base by [grow] and turned by [deg]. */
    private fun ear(c: Canvas, e: FloatArray, grow: Float, deg: Float, inner: Boolean = false) {
        if (grow <= 0f) return
        val bx = (e[0] + e[4]) / 2; val by = (e[1] + e[5]) / 2
        c.save()
        c.rotate(deg, bx, by)
        c.scale(1f, grow, bx, by)
        work.reset()
        work.moveTo(e[0], e[1]); work.lineTo(e[2], e[3]); work.lineTo(e[4], e[5])
        c.drawPath(work, pen)
        if (inner) {
            val ix = bx + (e[2] - bx) * 0.55f; val iy = by + (e[3] - by) * 0.55f
            work.reset()
            work.moveTo(Ease.lerp(e[0], bx, 0.4f), Ease.lerp(e[1], by, 0.4f) - 2f)
            work.lineTo(ix, iy)
            work.lineTo(Ease.lerp(e[4], bx, 0.4f), Ease.lerp(e[5], by, 0.4f) - 2f)
            c.drawPath(work, pen)
        }
        c.restore()
    }

    /** 0..1..0 over the first half of a minute turn, with a small overshoot. */
    private fun twitch(t: Float): Float {
        if (t >= 1f) return 0f
        val a = Ease.span(t, 0f, 0.5f)
        return sin(a * PI * 2).toFloat() * (1 - a)
    }

    private fun sparkle(c: Canvas, x: Float, y: Float, r: Float, color: Int) {
        fill.color = color
        work.reset()
        work.moveTo(x, y - r)
        work.quadTo(x, y, x + r, y)
        work.quadTo(x, y, x, y + r)
        work.quadTo(x, y, x - r, y)
        work.quadTo(x, y, x, y - r)
        work.close()
        c.drawPath(work, fill)
    }
}
