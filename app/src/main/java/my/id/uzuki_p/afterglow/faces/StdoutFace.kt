package my.id.uzuki_p.afterglow.faces

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import my.id.uzuki_p.afterglow.Fonts
import kotlin.math.floor

/**
 * A quiet terminal. A command types itself, the time prints as its output, the date
 * follows as a comment, and a fresh prompt waits with the cursor at rest. When the
 * minute turns, the figures that changed are struck out and the new ones print in place.
 */
class StdoutFace(ctx: Context) : FaceRenderer {
    override var contentBottom = 0f
        private set
    override val introSeconds = 3.2f
    override val changeSeconds = 1.6f

    private val mono = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.MONOSPACE }
    private val gutter = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.MONOSPACE; textAlign = Paint.Align.RIGHT }
    private val big = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Fonts.shoulders(ctx, 400, 72) }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.SQUARE }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bounds = Rect()

    private var shownText = ""
    private var oldText = ""
    private var turning = false

    override fun draw(c: Canvas, w: Float, h: Float, u: Float, s: FaceState) {
        val p = s.intro
        val text = clockText(s)
        if (shownText.isNotEmpty() && text != shownText && p >= 1f) { oldText = shownText; turning = true }
        shownText = text
        if (s.change >= 1f || p < 1f) turning = false

        val gx = 40 * u
        val x0 = gx + 14 * u
        mono.textSize = 14 * u
        gutter.textSize = 11 * u
        big.textSize = 150 * u
        val maxW = w - x0 - 34 * u
        if (big.measureText(text) > maxW) big.textSize *= maxW / big.measureText(text)
        big.getTextBounds("0", 0, 1, bounds)
        val capH = -bounds.top.toFloat()

        val y1 = h * 0.22f
        val timeBase = y1 + 26 * u + capH
        val y3 = timeBase + 40 * u
        val y4 = y3 + 30 * u
        val rows = floatArrayOf(y1, timeBase - capH / 2 + 5 * u, y3, y4)

        // Gutter: the rule drops, line numbers arrive one after another.
        val drop = Ease.outCubic(Ease.span(p, 0f, 0.18f))
        line.color = Ink.SOOT
        line.strokeWidth = 1f * u
        c.drawLine(gx, y1 - 18 * u, gx, y1 - 18 * u + (y4 + 12 * u - y1 + 18 * u) * drop, line)
        for ((i, y) in rows.withIndex()) {
            val a = Ease.span(p, 0.03f + i * 0.04f, 0.08f + i * 0.04f)
            if (a <= 0f) continue
            gutter.color = Ink.withAlpha(Ink.ASH, a * 0.8f)
            c.drawText("%d".format(i + 1), gx - 8 * u, y, gutter)
        }

        // Line 1: the command types itself, a block cursor stepping ahead.
        val prompt = "~ $ "
        val cmd = "date"
        val typed = steps(Ease.span(p, 0.14f, 0.4f), cmd.length)
        mono.color = s.accent
        c.drawText(prompt, x0, y1, mono)
        val px = x0 + mono.measureText(prompt)
        mono.color = Ink.ASH
        c.drawText(cmd, 0, typed, px, y1, mono)
        val cell = mono.measureText("m")
        if (p < 0.44f) {
            val cxr = px + mono.measureText(cmd, 0, typed)
            if (blink(s.introSec, p < 0.14f)) block(c, cxr, y1, cell, u, s.accent)
        }

        // Line 2: the time, printed cell by cell.
        big.color = s.accent
        if (turning) drawTurn(c, text, x0, timeBase, capH, u, s)
        else {
            val printed = steps(Ease.span(p, 0.46f, 0.68f), text.length)
            c.drawText(text, 0, printed, x0, timeBase, big)
            if (p in 0.44f..0.72f) {
                val cx = x0 + big.measureText(text, 0, printed) + 6 * u
                fill.color = s.accent
                c.drawRect(cx, timeBase - capH, cx + 6 * u, timeBase, fill)
            }
        }

        // Line 3: the date, typed fast as a comment.
        val comment = "# " + dateText(s) + " " + s.now.year
        val dateTyped = steps(Ease.span(p, 0.7f, 0.86f), comment.length)
        mono.color = Ink.ASH
        mono.textSize = 14 * u
        c.drawText(comment, 0, dateTyped, x0, y3, mono)

        // Line 4: a fresh prompt. The cursor blinks twice, then rests as an outline.
        if (p >= 0.86f) {
            mono.color = s.accent
            c.drawText(prompt, x0, y4, mono)
            val cx = x0 + mono.measureText(prompt)
            val atRest = p >= 1f && !turning
            when {
                atRest || (turning && s.change > 0.85f) -> outline(c, cx, y4, cell, u, s.accent)
                turning -> {}
                floor(Ease.span(p, 0.86f, 1f) * 4).toInt() % 2 == 0 -> block(c, cx, y4, cell, u, s.accent)
            }
        }
        contentBottom = y4 + 14 * u
    }

    private fun drawTurn(c: Canvas, text: String, x0: Float, base: Float, capH: Float, u: Float, s: FaceState) {
        val t = s.change
        val keep = if (oldText.length == text.length) oldText.indices.firstOrNull { oldText[it] != text[it] } ?: text.length else 0
        c.drawText(text, 0, keep, x0, base, big)
        val ox = x0 + big.measureText(oldText, 0, keep)
        val ow = big.measureText(oldText, keep, oldText.length)
        c.save()
        c.clipRect(0f, base - capH - 4 * u, c.width.toFloat(), base + 6 * u)
        // The old figures are struck through, then lift out of their line.
        val lift = Ease.inOutCubic(Ease.span(t, 0.25f, 0.55f))
        if (lift < 1f) {
            big.color = Ink.withAlpha(s.accent, 1 - lift)
            c.drawText(oldText, keep, oldText.length, ox, base - lift * (capH + 10 * u), big)
            big.color = s.accent
        }
        val strike = Ease.outCubic(Ease.span(t, 0f, 0.3f))
        if (lift < 1f) {
            line.color = Ink.withAlpha(Ink.ASH, 1 - lift)
            line.strokeWidth = 2f * u
            val sy = base - capH / 2 - lift * (capH + 10 * u)
            c.drawLine(ox - 2 * u, sy, ox - 2 * u + (ow + 4 * u) * strike, sy, line)
        }
        c.restore()
        // The new figures print cell by cell behind a bar cursor.
        val printed = keep + steps(Ease.span(t, 0.5f, 0.85f), text.length - keep)
        c.drawText(text, keep, printed, x0 + big.measureText(text, 0, keep), base, big)
        if (t in 0.45f..0.92f) {
            val cx = x0 + big.measureText(text, 0, printed) + 6 * u
            fill.color = s.accent
            c.drawRect(cx, base - capH, cx + 6 * u, base, fill)
        }
    }

    private fun steps(t: Float, n: Int) = floor(t * n + 0.0001f).toInt().coerceIn(0, n)

    private fun blink(sec: Float, waiting: Boolean) = !waiting || floor(sec * 4).toInt() % 2 == 0

    private fun block(c: Canvas, x: Float, y: Float, cell: Float, u: Float, color: Int) {
        fill.color = color
        c.drawRect(x, y - 13 * u, x + cell, y + 3 * u, fill)
    }

    private fun outline(c: Canvas, x: Float, y: Float, cell: Float, u: Float, color: Int) {
        line.color = color
        line.strokeWidth = 1f * u
        c.drawRect(x + 0.5f * u, y - 12.5f * u, x + cell - 0.5f * u, y + 2.5f * u, line)
    }
}
