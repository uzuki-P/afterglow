package my.id.uzuki_p.afterglow.faces

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.Rect
import my.id.uzuki_p.afterglow.Fonts
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * The hour as giant outlined numerals; the minute is a water level inside them.
 * On appearing the outline traces itself and the water pours in and settles.
 * Each minute the level rises with a small slosh. Below the surface the numerals
 * are hatched, never solid, to keep lit pixels low.
 */
class TideFace(ctx: Context) : FaceRenderer {
    override var contentBottom = 0f
        private set
    override val introSeconds = 2.8f
    override val changeSeconds = 1.6f

    private val numeral = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.shoulders(ctx, 800, 72)
        textAlign = Paint.Align.CENTER
    }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND }
    private val hatch = Paint(Paint.ANTI_ALIAS_FLAG)
    private val wave = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val gauge = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Fonts.fraunces(ctx, 400, 36) }
    private val date = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.fraunces(ctx, 350, 14); textAlign = Paint.Align.CENTER
    }
    private val glyphs = Path()
    private val traced = Path()
    private val water = Path()
    private val surface = Path()
    private val bounds = Rect()

    private var key = -1
    private var fromFrac = 0f

    override fun draw(c: Canvas, w: Float, h: Float, u: Float, s: FaceState) {
        val text = hourText(s)
        numeral.textSize = 250 * u
        val cx = w / 2
        val baseline = h * 0.47f
        glyphs.reset()
        numeral.getTextPath(text, 0, text.length, cx, baseline, glyphs)
        numeral.getTextBounds(text, 0, text.length, bounds)
        val top = baseline + bounds.top
        val bottom = baseline + bounds.bottom
        val left = cx - bounds.width() / 2f - 14 * u
        val right = cx + bounds.width() / 2f + 14 * u

        val k = minuteKey(s)
        val targetFrac = s.now.minute / 60f
        if (k != key) { fromFrac = if (key == -1) targetFrac else lastFrac; key = k }

        // Intro: pour from empty. Minute turn: rise from the previous level.
        val introFill = Ease.outCubic(Ease.span(s.intro, 0.25f, 0.85f))
        val frac = when {
            s.intro < 1f -> targetFrac * introFill
            s.change < 1f -> Ease.lerp(fromFrac, targetFrac, Ease.outCubic(s.change))
            else -> targetFrac
        }
        lastFrac = frac

        // Slosh: extra wave height that decays to the resting swell.
        val introSlosh = if (s.intro < 1f) exp(-3.2f * s.intro) * 14 * u else 0f
        val changeSlosh = if (s.change < 1f) exp(-4f * s.change) * 7 * u * sin(s.change * 9f) else 0f
        val amp = 5 * u + introSlosh + changeSlosh
        val roll = (if (s.intro < 1f) (s.intro - 1f) * 4.5f else 0f) + (if (s.change < 1f) (s.change - 1f) * 2f else 0f)
        val phase = (s.now.minute / 60f) * 2 * PI.toFloat() * 3 + roll

        val level = bottom - (bottom - top) * frac
        surface.reset(); water.reset()
        var x = left - 40 * u
        val step = 4 * u
        surface.moveTo(x, waveY(x, level, amp, phase, u))
        while (x <= right + 40 * u) {
            surface.lineTo(x, waveY(x, level, amp, phase, u))
            x += step
        }
        water.set(surface)
        water.lineTo(right + 40 * u, h); water.lineTo(left - 40 * u, h); water.close()

        c.save()
        c.clipPath(glyphs)
        c.clipPath(water)
        hatch.color = s.accent
        hatch.strokeWidth = 1.4f * u
        var y = top
        while (y <= bottom + amp) { c.drawLine(left, y, right, y, hatch); y += 4.2f * u }
        c.restore()

        // Outline traces itself during the entrance.
        val trace = Ease.inOutCubic(Ease.span(s.intro, 0f, 0.5f))
        stroke.color = s.accent
        stroke.strokeWidth = 1.6f * u
        if (trace >= 1f) c.drawPath(glyphs, stroke)
        else {
            traced.reset()
            val pm = PathMeasure(glyphs, false)
            do { pm.getSegment(0f, pm.length * trace, traced, true) } while (pm.nextContour())
            c.drawPath(traced, stroke)
        }

        val surfaceAlpha = Ease.span(s.intro, 0.25f, 0.4f)
        c.save()
        c.clipRect(left, top - 60 * u, right, bottom + 60 * u)
        wave.color = Ink.withAlpha(s.accent, 0.55f * surfaceAlpha)
        wave.strokeWidth = 1.2f * u
        c.drawPath(surface, wave)
        c.restore()

        val labelAlpha = Ease.span(s.intro, 0.75f, 1f)
        val markY = waveY(right, level, amp, phase, u)
        wave.color = Ink.withAlpha(s.accent, labelAlpha)
        c.drawLine(right + 2 * u, markY, right + 14 * u, markY, wave)
        gauge.color = Ink.withAlpha(s.accent, labelAlpha)
        gauge.textSize = 26 * u
        val gx = (right + 18 * u).coerceAtMost(w - gauge.measureText("00") - 8 * u)
        c.drawText("%02d".format(s.now.minute), gx, markY + 9 * u, gauge)

        date.color = Ink.withAlpha(Ink.ASH, labelAlpha)
        date.textSize = 17 * u
        c.drawText(dateText(s), cx, bottom + 56 * u, date)
        contentBottom = bottom + 62 * u
    }

    private var lastFrac = 0f

    private fun waveY(x: Float, level: Float, amp: Float, phase: Float, u: Float) =
        level + amp * sin(phase + x / (38 * u)) + amp * 0.35f * sin(phase * 1.7f - x / (17 * u))
}
