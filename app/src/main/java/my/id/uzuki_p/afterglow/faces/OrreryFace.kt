package my.id.uzuki_p.afterglow.faces

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import my.id.uzuki_p.afterglow.Fonts
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * A tiny solar system: battery is the sun, the hour and minute are its planets.
 * On appearing the orbits sweep in and the planets swing round from noon to their places.
 */
class OrreryFace(ctx: Context) : FaceRenderer {
    override var contentBottom = 0f
        private set
    override val introSeconds = 2.8f
    override val changeSeconds = 1.2f

    private val orbit = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val body = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val time = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.fraunces(ctx, 300, 144); textAlign = Paint.Align.CENTER
    }
    private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.fraunces(ctx, 350, 14); textAlign = Paint.Align.CENTER
    }
    private val arc = RectF()
    private val stars = Random(5).let { r -> Array(26) { floatArrayOf(r.nextFloat(), r.nextFloat(), r.nextFloat()) } }

    private var key = -1
    private var fromMin = 0f
    private var shownMin = 0f

    override fun draw(c: Canvas, w: Float, h: Float, u: Float, s: FaceState) {
        val cx = w / 2
        val cy = h * 0.36f
        val rHour = 72 * u
        val rMin = 128 * u
        val minute = s.now.minute
        val hourTarget = ((s.now.hour % 12) + minute / 60f) / 12f
        var minTarget = minute / 60f

        val k = minuteKey(s)
        if (k != key) { fromMin = if (key == -1) minTarget else shownMin; key = k }
        if (minTarget < fromMin - 0.5f) minTarget += 1f // 59 -> 00 keeps moving forward

        val p = s.intro
        val sweep = Ease.inOutCubic(Ease.span(p, 0f, 0.45f))
        val hourSwing = Ease.outBack(Ease.span(p, 0.2f, 0.85f))
        val minSwing = Ease.outBack(Ease.span(p, 0.3f, 0.95f))
        val hourFrac = hourTarget * hourSwing
        val minFrac = when {
            p < 1f -> minTarget * minSwing
            s.change < 1f -> Ease.lerp(fromMin, minTarget, Ease.outBack(s.change))
            else -> minTarget
        }
        shownMin = minFrac % 1f

        // Stars wink on one by one during the entrance, then hold.
        for ((i, st) in stars.withIndex()) {
            val a = Ease.span(p, 0.1f + i * 0.02f, 0.3f + i * 0.02f)
            body.color = Ink.withAlpha(Ink.ASH, a * (0.35f + st[2] * 0.5f))
            c.drawCircle(st[0] * w, st[1] * h * 0.8f, (0.6f + st[2] * 0.7f) * u, body)
        }

        orbit.color = Ink.ASH
        orbit.strokeWidth = 1f * u
        orbit.pathEffect = DashPathEffect(floatArrayOf(1.2f * u, 5f * u), 0f)
        arc.set(cx - rHour, cy - rHour, cx + rHour, cy + rHour)
        c.drawArc(arc, -90f, 360f * sweep, false, orbit)
        arc.set(cx - rMin, cy - rMin, cx + rMin, cy + rMin)
        c.drawArc(arc, -90f, -360f * sweep, false, orbit)
        orbit.pathEffect = null

        for (i in 0 until 12) {
            val ta = Ease.span(p, 0.35f + i * 0.025f, 0.5f + i * 0.025f)
            if (ta <= 0f) continue
            orbit.color = Ink.withAlpha(Ink.ASH, ta)
            val a = Math.toRadians(i * 30.0 - 90).toFloat()
            val len = (if (i == 0) 10 * u else 5 * u) * ta
            c.drawLine(cx + cos(a) * (rMin + 8 * u), cy + sin(a) * (rMin + 8 * u),
                cx + cos(a) * (rMin + 8 * u + len), cy + sin(a) * (rMin + 8 * u + len), orbit)
        }

        // Sun: battery arc fills; a solid core while charging.
        val rSun = 16 * u
        val fill = Ease.outCubic(Ease.span(p, 0.15f, 0.8f))
        ring.color = Ink.SOOT
        ring.strokeWidth = 3f * u
        c.drawCircle(cx, cy, rSun * Ease.outBack(Ease.span(p, 0f, 0.3f)), ring)
        ring.color = s.accent
        arc.set(cx - rSun, cy - rSun, cx + rSun, cy + rSun)
        c.drawArc(arc, -90f, 360f * s.battery / 100f * fill, false, ring)
        body.color = s.accent
        if (s.charging) c.drawCircle(cx, cy, 6 * u * fill, body)

        // Planets.
        val planetIn = Ease.span(p, 0.15f, 0.3f)
        if (planetIn > 0f) {
            val ha = (hourFrac * 2 * Math.PI - Math.PI / 2).toFloat()
            body.color = s.accent
            c.drawCircle(cx + cos(ha) * rHour, cy + sin(ha) * rHour, 9 * u * planetIn, body)
            val ma = (minFrac * 2 * Math.PI - Math.PI / 2).toFloat()
            val mx = cx + cos(ma) * rMin
            val my = cy + sin(ma) * rMin
            ring.strokeWidth = 2f * u
            c.drawCircle(mx, my, 7 * u * planetIn, ring)
            // The moon spins round its planet while it travels, and comes to rest.
            val spin = (1 - Ease.outCubic(if (p < 1f) p else s.change)) * 12.566f
            val moonA = ma + 2.2f + spin
            c.drawCircle(mx + cos(moonA) * 15 * u, my + sin(moonA) * 15 * u, 2.4f * u * planetIn, body)
        }

        val textIn = Ease.outCubic(Ease.span(p, 0.6f, 1f))
        time.color = Ink.withAlpha(s.accent, textIn)
        time.textSize = 54 * u
        val ty = cy + rMin + 86 * u + (1 - textIn) * 14 * u
        c.drawText(clockText(s), cx, ty, time)
        small.color = Ink.withAlpha(Ink.ASH, textIn)
        small.textSize = 17 * u
        c.drawText(dateText(s), cx, ty + 34 * u, small)
        contentBottom = ty + 40 * u
    }
}
