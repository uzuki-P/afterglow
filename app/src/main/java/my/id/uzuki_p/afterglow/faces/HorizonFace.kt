package my.id.uzuki_p.afterglow.faces

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import my.id.uzuki_p.afterglow.Fonts
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * A horizon with the sun's path (06:00 to 18:00) or the moon's (18:00 to 06:00),
 * drawn in tonight's real phase. On appearing, the horizon opens from the centre and
 * the sun or moon rises and travels to where it is now. At night a shooting star crosses once.
 */
class HorizonFace(ctx: Context) : FaceRenderer {
    override var contentBottom = 0f
        private set
    override val introSeconds = 3.2f

    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val big = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.shoulders(ctx, 200, 72); textAlign = Paint.Align.CENTER
    }
    private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.fraunces(ctx, 350, 14); textAlign = Paint.Align.CENTER
    }
    private val oval = RectF()
    private val moon = Path()
    private val stars = Random(9).let { r -> Array(34) { floatArrayOf(r.nextFloat(), r.nextFloat(), r.nextFloat()) } }

    override fun draw(c: Canvas, w: Float, h: Float, u: Float, s: FaceState) {
        val p = s.intro
        val margin = 46 * u
        val cx = w / 2
        val hy = h * 0.40f
        val rx = cx - margin
        val ry = rx * 0.72f

        val mins = s.now.hour * 60 + s.now.minute
        val day = mins in 360 until 1080
        val tNow = (if (day) mins - 360 else (mins + 360) % 1440) / 720f
        // The body rises at the left and travels to its current place.
        val travel = Ease.inOutCubic(Ease.span(p, 0.25f, 0.9f))
        val t = tNow * travel
        val rise = Ease.outCubic(Ease.span(p, 0.15f, 0.35f))
        val a = PI * (1 - t)
        val bx = cx + (rx * cos(a)).toFloat()
        val by = hy - (ry * sin(a)).toFloat() + (1 - rise) * 26 * u

        if (!day) {
            for ((i, st) in stars.withIndex()) {
                val sa = Ease.span(p, 0.3f + i * 0.015f, 0.5f + i * 0.015f)
                if (sa <= 0f) continue
                val sx = margin + st[0] * (w - 2 * margin)
                val sy = hy - 20 * u - st[1] * (ry + 120 * u)
                fill.color = Ink.withAlpha(Ink.ASH, sa * (0.3f + st[2] * 0.5f))
                c.drawCircle(sx, sy, (0.6f + st[2] * 0.8f) * u, fill)
            }
            // One shooting star, only during the entrance.
            val shoot = Ease.span(p, 0.5f, 0.78f)
            if (shoot > 0f && shoot < 1f) {
                val x0 = w * 0.78f; val y0 = hy - ry - 70 * u
                val dx = -w * 0.45f; val dy = 120 * u
                val hx = x0 + dx * shoot; val hyy = y0 + dy * shoot
                val tail = 0.18f
                line.color = Ink.withAlpha(s.accent, sin(shoot * PI).toFloat() * 0.8f)
                line.strokeWidth = 1.2f * u
                c.drawLine(hx, hyy, hx - dx * tail, hyy - dy * tail, line)
            }
        }

        // Path: travelled part solid, the rest dotted; both sweep in.
        val pathIn = Ease.inOutCubic(Ease.span(p, 0.05f, 0.55f))
        oval.set(cx - rx, hy - ry, cx + rx, hy + ry)
        line.color = Ink.SOOT
        line.strokeWidth = 1.2f * u
        c.drawArc(oval, 180f, 180f * t, false, line)
        line.color = Ink.ASH
        line.pathEffect = DashPathEffect(floatArrayOf(1f * u, 6f * u), 0f)
        val rest = (180f * (1 - t)).coerceAtMost(180f * pathIn - 180f * t).coerceAtLeast(0f)
        c.drawArc(oval, 180f + 180f * t, rest, false, line)
        line.pathEffect = null

        // Horizon opens from the centre.
        val open = Ease.outCubic(Ease.span(p, 0f, 0.35f))
        val half = (cx - margin + 10 * u) * open
        line.color = Ink.ASH
        line.strokeWidth = 1f * u
        c.drawLine(cx - half, hy, cx + half, hy, line)

        // Reflection: three shortening strokes under the body.
        line.color = Ink.withAlpha(s.accent, 0.6f * rise)
        line.strokeWidth = 1.4f * u
        for (i in 0 until 3) {
            val hl = (18 - i * 5) * u
            val y = hy + (14 + i * 8) * u
            c.drawLine(bx - hl, y, bx + hl, y, line)
        }

        val r = 12 * u
        val phase = moonPhase(s.now)
        if (rise > 0f) {
            c.save()
            c.clipRect(0f, 0f, w, hy - 1f) // below the horizon stays hidden while rising
            if (day) drawSun(c, bx, by, r, u, s.accent, (1 - travel) * 90f) else drawMoon(c, bx, by, r, u, s.accent, phase)
            c.restore()
        }

        val textIn = Ease.outCubic(Ease.span(p, 0.55f, 1f))
        big.color = Ink.withAlpha(s.accent, textIn)
        big.textSize = 150 * u
        val ty = hy + 168 * u + (1 - textIn) * 18 * u
        c.drawText(clockText(s), cx, ty, big)

        small.textSize = 17 * u
        small.color = Ink.withAlpha(Ink.ASH, Ease.span(p, 0.75f, 1f))
        c.drawText(dateText(s), cx, ty + 44 * u, small)
        c.drawText(phaseName(phase), cx, ty + 70 * u, small)
        contentBottom = ty + 76 * u
    }

    private fun drawSun(c: Canvas, x: Float, y: Float, r: Float, u: Float, color: Int, turn: Float) {
        fill.color = color
        c.drawCircle(x, y, r * 0.75f, fill)
        line.color = color
        line.strokeWidth = 1.6f * u
        val off = Math.toRadians(turn.toDouble())
        for (i in 0 until 8) {
            val a = i * PI / 4 + off
            val cs = cos(a).toFloat(); val sn = sin(a).toFloat()
            c.drawLine(x + cs * r * 1.2f, y + sn * r * 1.2f, x + cs * r * 1.65f, y + sn * r * 1.65f, line)
        }
    }

    private fun drawMoon(c: Canvas, x: Float, y: Float, r: Float, u: Float, color: Int, p: Double) {
        line.color = Ink.SOOT
        line.strokeWidth = 1.2f * u
        c.drawCircle(x, y, r, line)

        val k = cos(2 * PI * p).toFloat() // 1 new, -1 full
        val rx = r * abs(k)
        val waxing = p < 0.5
        val crescent = k > 0
        moon.reset()
        val disc = RectF(x - r, y - r, x + r, y + r)
        val term = RectF(x - rx, y - r, x + rx, y + r)
        moon.arcTo(disc, -90f, if (waxing) 180f else -180f)
        moon.arcTo(term, 90f, if (waxing == crescent) -180f else 180f)
        moon.close()
        fill.color = color
        c.drawPath(moon, fill)
    }

    companion object {
        private const val SYNODIC = 29.530588853
        private const val NEW_MOON_EPOCH = 947182440L // 2000-01-06 18:14 UTC

        fun moonPhase(now: LocalDateTime): Double {
            val secs = now.atZone(ZoneId.systemDefault()).toEpochSecond()
            val days = (secs - NEW_MOON_EPOCH) / 86400.0
            return ((days % SYNODIC) + SYNODIC) % SYNODIC / SYNODIC
        }

        fun phaseName(p: Double): String = when {
            p < 0.03 || p >= 0.97 -> "new moon"
            p < 0.22 -> "waxing crescent"
            p < 0.28 -> "first quarter moon"
            p < 0.47 -> "waxing gibbous"
            p < 0.53 -> "full moon"
            p < 0.72 -> "waning gibbous"
            p < 0.78 -> "last quarter moon"
            else -> "waning crescent"
        }
    }
}
