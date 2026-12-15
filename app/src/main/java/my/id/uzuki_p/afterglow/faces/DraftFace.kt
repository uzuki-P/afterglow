package my.id.uzuki_p.afterglow.faces

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import my.id.uzuki_p.afterglow.Fonts

/**
 * A technical drawing of the time. Guide lines are ruled first, then a pen inks the
 * outlined numerals, dimension lines measure them, and a title block carries the date.
 * When the minute turns the pen erases the old figures and drafts the new ones.
 */
class DraftFace(ctx: Context) : FaceRenderer {
    override var contentBottom = 0f
        private set
    override val introSeconds = 3.6f
    override val changeSeconds = 1.8f

    private val glyph = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.shoulders(ctx, 300, 72); textAlign = Paint.Align.CENTER
    }
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
    }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    private val note = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Fonts.fraunces(ctx, 380, 14) }
    private val noteMid = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.fraunces(ctx, 380, 14); textAlign = Paint.Align.CENTER
    }
    private val dash = DashPathEffect(floatArrayOf(6f, 5f), 0f)

    private val figures = Path()
    private val oldFigures = Path()
    private val drawn = Path()
    private val frame = Path()
    private val bounds = RectF()
    private val arcBox = RectF()
    private val pos = FloatArray(2)

    private var shownText = ""
    private var oldText = ""
    private var turning = false

    override fun draw(c: Canvas, w: Float, h: Float, u: Float, s: FaceState) {
        val p = s.intro
        val text = clockText(s)
        if (shownText.isNotEmpty() && text != shownText && p >= 1f) { oldText = shownText; turning = true }
        shownText = text
        if (s.change >= 1f || p < 1f) turning = false

        val cx = w / 2
        val baseline = h * 0.42f
        glyph.textSize = 168 * u
        val maxW = w - 84 * u
        val tw = glyph.measureText(text)
        if (tw > maxW) glyph.textSize *= maxW / tw
        figurePath(text, cx, baseline, figures)
        figures.computeBounds(bounds, true)
        val capTop = bounds.top
        val left = bounds.left
        val right = bounds.right

        // The sheet: a ruled border that runs once around, and a sparse dot grid.
        val m = 18 * u
        val sheetTop = h * 0.12f
        val sheetBottom = h * 0.66f
        val gridIn = Ease.span(p, 0f, 0.25f)
        val step = 24 * u
        var gy = sheetTop + step
        var row = 0
        while (gy < sheetBottom - step / 2) {
            val rowIn = Ease.clamp01(gridIn * 1.6f - row * 0.03f)
            if (rowIn > 0f) {
                dot.color = Ink.withAlpha(Ink.SOOT, rowIn)
                var gx = m + step
                while (gx < w - m - step / 2) { c.drawCircle(gx, gy, 0.9f * u, dot); gx += step }
            }
            gy += step; row++
        }
        val reg = Ease.outBack(Ease.span(p, 0f, 0.2f))
        if (reg > 0f) {
            ink.color = Ink.ASH
            ink.strokeWidth = 0.9f * u
            val arm = 7 * u * reg
            for (x in floatArrayOf(m, w - m)) for (y in floatArrayOf(sheetTop, sheetBottom)) {
                c.drawLine(x - arm, y, x + arm, y, ink); c.drawLine(x, y - arm, x, y + arm, ink)
            }
        }
        frame.reset()
        frame.addRect(m, sheetTop, w - m, sheetBottom, Path.Direction.CW)
        ink.color = Ink.SOOT
        ink.strokeWidth = 1.2f * u
        trimPath(frame, Ease.inOutCubic(Ease.span(p, 0.05f, 0.4f)), drawn)
        c.drawPath(drawn, ink)

        // Construction lines at cap height and baseline sweep across first.
        val rule = Ease.outCubic(Ease.span(p, 0.08f, 0.35f))
        ink.color = Ink.ASH
        ink.strokeWidth = 0.8f * u
        ink.pathEffect = dash
        for ((i, y) in listOf(capTop, baseline).withIndex()) {
            val r = Ease.clamp01(rule * 1.2f - i * 0.2f)
            c.drawLine(m, y, m + (w - 2 * m) * r, y, ink)
        }
        ink.pathEffect = null

        // Compass arcs swing across the figure zone, led by the compass point.
        val swing = Ease.inOutCubic(Ease.span(p, 0.18f, 0.5f))
        if (swing > 0f) {
            ink.color = Ink.SOOT
            ink.strokeWidth = 0.9f * u
            ink.pathEffect = dash
            val r = (right - left) * 0.62f
            arcBox.set(cx - r, baseline - r * 0.35f - r, cx + r, baseline - r * 0.35f + r)
            c.drawArc(arcBox, 200f, 140f * swing, false, ink)
            ink.pathEffect = null
            if (swing < 1f) {
                val a = Math.toRadians((200f + 140f * swing).toDouble())
                dot.color = s.accent
                c.drawCircle(arcBox.centerX() + r * kotlin.math.cos(a).toFloat(), arcBox.centerY() + r * kotlin.math.sin(a).toFloat(), 2.2f * u, dot)
            }
        }

        // The numerals: inked by a pen on entry. When the minute turns, only the
        // figures that changed are erased and redrafted.
        ink.color = s.accent
        ink.strokeWidth = 1.6f * u
        if (turning) {
            val keep = if (oldText.length == text.length) oldText.indices.firstOrNull { oldText[it] != text[it] } ?: text.length else 0
            val x0 = cx - glyph.measureText(text) / 2
            charsPath(text, 0, keep, x0, baseline, oldFigures)
            c.drawPath(oldFigures, ink)
            val ow = glyph.measureText(oldText)
            val ox0 = if (keep > 0) x0 else cx - ow / 2
            charsPath(oldText, keep, oldText.length, ox0, baseline, figures)
            val erase = Ease.inOutCubic(Ease.span(s.change, 0f, 0.4f))
            trimPath(figures, 1 - erase, drawn)
            c.drawPath(drawn, ink)
            charsPath(text, keep, text.length, x0, baseline, figures)
            val draft = Ease.inOutCubic(Ease.span(s.change, 0.4f, 1f))
            trimPath(figures, draft, drawn)
            c.drawPath(drawn, ink)
            if (draft > 0f && draft < 1f) penTips(c, figures, draft, u, s.accent)
        } else {
            val draft = Ease.inOutCubic(Ease.span(p, 0.4f, 0.78f))
            trimPath(figures, draft, drawn)
            c.drawPath(drawn, ink)
            if (draft > 0f && draft < 1f) penTips(c, figures, draft, u, s.accent)
        }

        // Dimension lines: width above the figures, height to their right.
        val dim = Ease.outCubic(Ease.span(p, 0.62f, 0.86f))
        if (dim > 0f) {
            val dy = capTop - 26 * u
            val half = (right - left) / 2 * dim
            ink.color = Ink.ASH
            ink.strokeWidth = 0.9f * u
            c.drawLine(left, capTop - 8 * u, left, capTop - 8 * u - 24 * u * dim, ink)
            c.drawLine(right, capTop - 8 * u, right, capTop - 8 * u - 24 * u * dim, ink)
            c.drawLine(cx - half, dy, cx + half, dy, ink)
            arrow(c, cx - half, dy, -1f, 0f, u)
            arrow(c, cx + half, dy, 1f, 0f, u)
            val (day, of) = dayOfYear(s)
            noteMid.textSize = 13 * u
            noteMid.color = Ink.withAlpha(Ink.ASH, Ease.span(p, 0.8f, 0.95f))
            val label = "day $day of $of"
            val lw = noteMid.measureText(label) / 2 + 6 * u
            // Break the line under the label, as drafters do.
            dot.color = 0xFF000000.toInt()
            c.drawRect(cx - lw, dy - 2 * u, cx + lw, dy + 2 * u, dot)
            c.drawText(label, cx, dy + 4.5f * u, noteMid)

            val vx = (right + 16 * u).coerceAtMost(w - m - 8 * u)
            val vh = (baseline - capTop) / 2 * dim
            val vm = (baseline + capTop) / 2
            c.drawLine(vx, vm - vh, vx, vm + vh, ink)
            arrow(c, vx, vm - vh, 0f, -1f, u)
            arrow(c, vx, vm + vh, 0f, 1f, u)
        }

        // Title block: the date, set in a ruled table at the foot of the sheet.
        val tb = Ease.span(p, 0.7f, 1f)
        val bw = 200 * u
        val bh = 66 * u
        val bx = w - m - bw
        val by = sheetBottom - bh
        val tbFrame = Ease.inOutCubic(Ease.span(tb, 0f, 0.6f))
        if (tbFrame > 0f) {
            ink.color = Ink.ASH
            ink.strokeWidth = 1f * u
            c.drawLine(bx + bw * (1 - tbFrame), by, bx + bw, by, ink)
            c.drawLine(bx, by + bh - (bh * tbFrame), bx, by + bh, ink)
            c.drawLine(bx + bw * (1 - tbFrame), by + bh * 0.5f, bx + bw, by + bh * 0.5f, ink)
            c.drawLine(bx + bw * 0.42f, by + bh * 0.5f, bx + bw * 0.42f, by + bh * 0.5f + bh * 0.5f * tbFrame, ink)
        }
        val txt = Ease.span(tb, 0.4f, 1f)
        if (txt > 0f) {
            val d = s.now
            note.color = Ink.withAlpha(s.accent, txt)
            note.textSize = 17 * u
            c.drawText(dateText(s), bx + 10 * u, by + bh * 0.5f - 10 * u, note)
            note.color = Ink.withAlpha(Ink.ASH, txt)
            note.textSize = 12.5f * u
            c.drawText(d.year.toString(), bx + 10 * u, by + bh - 11 * u, note)
            c.drawText("scale 1:1", bx + bw * 0.42f + 10 * u, by + bh - 11 * u, note)
        }
        contentBottom = sheetBottom + 6 * u
    }

    /** Characters [from, to) of [text], set left-aligned from [x0] as the whole string would be. */
    private fun charsPath(text: String, from: Int, to: Int, x0: Float, baseline: Float, out: Path) {
        out.reset()
        if (from >= to) return
        glyph.textAlign = Paint.Align.LEFT
        glyph.getTextPath(text, from, to, x0 + glyph.measureText(text, 0, from), baseline, out)
        glyph.textAlign = Paint.Align.CENTER
    }

    private fun figurePath(text: String, cx: Float, baseline: Float, out: Path) {
        out.reset()
        glyph.getTextPath(text, 0, text.length, cx, baseline, out)
    }

    /** A small nib at the leading end of each contour while it is being inked. */
    private fun penTips(c: Canvas, src: Path, t: Float, u: Float, color: Int) {
        dot.color = color
        val pm = PathMeasure(src, false)
        do {
            if (pm.length > 30 * u && pm.getPosTan(pm.length * t, pos, null)) c.drawCircle(pos[0], pos[1], 2.4f * u, dot)
        } while (pm.nextContour())
    }

    private fun arrow(c: Canvas, x: Float, y: Float, dx: Float, dy: Float, u: Float) {
        val l = 6 * u; val s = 2.6f * u
        c.drawLine(x, y, x - dx * l - dy * s, y - dy * l + dx * s, ink)
        c.drawLine(x, y, x - dx * l + dy * s, y - dy * l - dx * s, ink)
    }
}
