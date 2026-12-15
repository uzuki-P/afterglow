package my.id.uzuki_p.afterglow.faces

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.*

private const val TAU = 6.2831855f

/** Local coordinates are centred above the digits, with roughly 85 units of vertical space. */
internal class MotionScene {
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 1.7f
    }
    private val path = Path()
    private var color = 0

    private fun ink(light: Float = 1f, solid: Boolean = false): Paint {
        pen.color = Ink.withAlpha(color, light)
        pen.style = if (solid) Paint.Style.FILL else Paint.Style.STROKE
        return pen
    }

    fun draw(c: Canvas, face: Face, accent: Int, p: Float, t: Float, continuous: Boolean) = with(c) {
        color = Ink.withAlpha(accent, Ease.span(p, 0f, .2f))
        val grow = Ease.outCubic(p)
        val rotation = if (continuous) t else Ease.inOutCubic(t)
        val turn = TAU * rotation
        val pulse = sin(PI.toFloat() * t)
        scale(grow, grow)
        when (face) {
            Face.Tesseract, Face.Helix, Face.Atlas, Face.Halo, Face.Crystal, Face.Knot ->
                sculpture(c, face, turn)
            Face.Tunnel -> {
                for (i in 0..11) {
                    val z = (i + t) / 12
                    val r = 8 + 57 * z * z
                    save()
                    rotate(95 * z + 22 * pulse)
                    drawRoundRect(-r, -r, r, r, r * .18f, r * .18f, ink(sin(z * 3.141593f)))
                    restore()
                }
            }
            Face.Saturn -> {
                rotate(-24f + 18 * pulse)
                for (i in 0..3) {
                    val r = 78f + 6 * i
                    drawOval(-r, -r * .23f, r, r * .23f, ink(.95f - .2f * i))
                }
                drawCircle(0f, 0f, 49f, black)
                drawCircle(0f, 0f, 49f, ink())
                for (i in -4..4) {
                    val y = 10f * i
                    val x = sqrt(49 * 49 - y * y)
                    drawLine(-x, y, x, y, ink(.25f + .15f * sin(turn + i)))
                }
                for (i in 0..3) {
                    val r = 78f + 6 * i
                    drawArc(-r, -r * .23f, r, r * .23f, 0f, 180f, false, ink(.95f - .2f * i))
                }
                drawCircle(85 * cos(turn), 19.55f * sin(turn), 4f, ink(1f, true))
            }
            Face.Pendulum -> {
                drawLine(-68f, -54f, 68f, -54f, ink())
                for (i in -2..2) {
                    save()
                    translate(i * 25f, -54f)
                    rotate(when (i) {
                        -2 -> 42 * max(0f, sin(TAU * t))
                        2 -> 42 * min(0f, sin(TAU * t))
                        else -> 0f
                    })
                    drawLine(0f, 0f, 0f, 90f, ink(.55f))
                    drawCircle(0f, 102f, 12f, ink())
                    drawCircle(-4f, 98f, 3f, ink(.8f, true))
                    restore()
                }
            }
            Face.Lantern -> {
                rotate(14 * sin(TAU * t), 0f, -80f)
                drawLine(0f, -85f, 0f, -53f, ink())
                drawOval(-49f, -54f, 49f, 44f, ink(.12f + pulse * .18f, true))
                for (i in 1..4) drawOval(-12f*i, -54f, 12f*i, 44f, ink(.24f*i))
                for (i in -3..3) {
                    val x = sqrt(2304f - 144f*i*i)
                    drawLine(-x, i*12f-5, x, i*12f-5, ink(.42f))
                }
                for (y in listOf(-55f, 44f)) drawRoundRect(-19f, y-4, 19f, y+4, 3f, 3f, ink(1f, true))
                for (i in -2..2) drawLine(0f, 49f, i*3f + 9*sin(turn), 78f, ink(.7f))
            }
            Face.Fountain -> {
                drawOval(-90f, 49f, 90f, 68f, ink(.55f))
                for (side in listOf(-1, 1)) for (j in 0..2) for (i in 0..17) {
                    val f = ((i + t * 5) % 18) / 18
                    drawCircle(side * (34 + 23*j) * f, 56 - (510 - 110*j)*f*(1-f),
                        1f + f*1.4f, ink(.95f - .2f*j, true))
                }
            }
            Face.Dandelion -> {
                path.rewind()
                path.moveTo(-42f, 78f)
                path.quadTo(-9f, 32f, -31f, -14f)
                drawPath(path, ink())
                translate(-31f, -14f)
                for (i in 0..35) {
                    save()
                    val a = i * TAU / 36
                    val drift = if (cos(a) > .55f && i%2 == 0) pulse else 0f
                    translate(88*drift, (i%5 - 3)*10*drift)
                    rotate(10f*i + 25*drift)
                    val r = 38f + i%3*5
                    drawLine(0f, 0f, r, 0f, ink(.48f))
                    for (j in -1..1) drawLine(r, 0f, r+7, j*5f, ink(.9f))
                    restore()
                }
                drawCircle(0f, 0f, 7f, ink(1f, true))
            }
            Face.Beacon -> {
                val x = cos(turn)*122
                path.rewind()
                path.moveTo(0f, -34f)
                path.lineTo(x, -68f)
                path.lineTo(x, -9f)
                path.close()
                drawPath(path, ink(.32f, true))
                for (d in listOf(-1f, 1f)) {
                    drawLine(d*24, 48f, d*11, -21f, ink())
                    drawLine(d*13, -21f, d*13, -46f, ink())
                    drawLine(d*20, -46f, 0f, -62f, ink())
                }
                for (y in listOf(-46f, -21f, 48f)) drawLine(-25f, y, 25f, y, ink())
                drawCircle(0f, -34f, 6f, ink(1f, true))
                for (i in -4..4) drawLine(i*23f-8, 61f+5*sin(i+turn), i*23f+8, 61f+5*sin(i+turn), ink(.6f))
            }
            Face.Kite -> {
                translate(12*sin(turn), 28*(1-grow))
                rotate(23f + 11*sin(turn))
                for (d in listOf(-1f, 1f)) {
                    drawLine(0f, -76f, d*37, -44f, ink())
                    drawLine(d*37, -44f, 0f, 12f, ink())
                }
                drawLine(0f, -76f, 0f, 12f, ink())
                drawLine(-37f, -44f, 37f, -44f, ink(.6f))
                for (i in 1..36) {
                    fun sway(k: Int) = k*.47f*sin(k*.19f-turn)
                    drawLine(sway(i-1), 10f+2*i, sway(i), 12f+2*i, ink(.7f))
                    if (i%9 == 0) drawOval(sway(i)-8, 9f+2*i, sway(i)+8, 15f+2*i, ink())
                }
            }
            Face.Eclipse -> {
                for (i in 0..47) {
                    rotate(7.5f)
                    drawLine(0f, 55f, 0f, 61f + (i%3)*7 + 6*sin(turn+i), ink(.6f))
                }
                drawCircle(0f, 0f, 49f, ink(1f, true))
                drawCircle(-13 + 54*pulse, -7f, 46f, black)
            }
            Face.Spool -> {
                rotate(72 * rotation)
                for (j in 0..4) {
                    path.rewind()
                    for (i in 0..(240*grow).toInt()) {
                        val a = i*TAU/240
                        val r = 31 - j*5 + pulse*5
                        val x = 48*cos(a) + r*cos(4*a)
                        val y = 48*sin(a) - r*sin(4*a)
                        if (i == 0) path.moveTo(x,y) else path.lineTo(x,y)
                    }
                    drawPath(path, ink(1f - j*.16f))
                }
            }
            Face.Equalizer -> for (i in -10..10) {
                val n = 2 + (5 + 3*sin(i*.75f+turn) + 2*cos(i*2f-turn*2)).roundToInt()
                for (j in 0 until n) {
                    val y = 46f - 10*j
                    drawRoundRect(i*10f-3, y, i*10f+3, y+6, 2f, 2f, ink(.38f+j*.055f,true))
                }
                drawLine(i*10f, 61f, i*10f, 61f+n, ink(.32f))
            }
            Face.Snow -> {
                rotate(60 * rotation)
                repeat(6) {
                    rotate(60f)
                    drawLine(0f, 0f, 0f, 74f, ink())
                    for (i in 1..3) for (d in listOf(-1,1)) {
                        val y = i*16f
                        val l = (12 + i*3)*Ease.span(p, i*.13f, .58f+i*.13f)
                        drawLine(0f, y, d*l, y+l, ink())
                    }
                    drawCircle(0f, 78f, 3f, ink(1f,true))
                }
            }
            Face.Ripple -> {
                for (i in 0..3) {
                    val r = (i + Ease.span(t,.45f,1f))*24
                    drawOval(-r, 32-r*.32f, r, 32+r*.32f, ink(1-r/96))
                }
                val fall = Ease.span(t,0f,.45f)
                translate(0f, -36 + 68*fall*fall - 68*Ease.outCubic(Ease.span(t,.45f,1f)))
                path.rewind()
                path.moveTo(0f, -29f)
                path.cubicTo(-44f, 28f, 44f, 28f, 0f, -29f)
                drawPath(path, ink())
                drawCircle(-6f, 4f, 3f, ink(.8f,true))
            }
            Face.Aurora -> {
                for (i in 0..36) drawCircle((i*73%239)-119f, (i*47%139)-70f, 1.3f, ink(.6f,true))
                for (j in 0..1) for (i in -55..55) {
                    val y = 23*sin(i*.08f + turn + j) + j*31
                    val light = cos(i*.027f)*(.65f+.25f*cos(i*.31f-turn))
                    drawLine(2f*i, y, 2f*i+9, y-37-16*sin(i*.13f+turn), ink(light*.48f))
                    drawCircle(2f*i, y, 1.2f, ink(light,true))
                }
            }
            else -> error("Unsupported scene $face")
        }
    }

    private val black = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.BLACK }

    /** Rotate around the vertical axis, pitch toward the viewer, then project onto the canvas. */
    private fun sculpture(c: Canvas, face: Face, turn: Float) {
        val yaw = turn + .55f
        val pitch = when (face) {
            Face.Helix -> .08f
            Face.Knot -> .3f
            Face.Halo -> .72f + .52f*sin(turn)
            else -> .42f
        }
        val cy = cos(yaw)
        val sy = sin(yaw)
        val cp = cos(pitch)
        val sp = sin(pitch)
        var lastX = 0f
        var lastY = 0f
        fun point(x: Float, y: Float, z: Float, join: Boolean = true, dot: Float = 0f) {
            val back = z*cy - x*sy
            val depth = y*sp + back*cp
            val perspective = 330 / (360 - depth)
            val px = (x*cy + z*sy)*perspective
            val py = (y*cp - back*sp)*perspective
            val light = .62f + depth/156
            if (join) c.drawLine(lastX, lastY, px, py, ink(light))
            if (dot > 0) c.drawCircle(px, py, perspective*dot, ink(light,true))
            lastX = px
            lastY = py
        }
        when (face) {
            Face.Tesseract -> {
                fun vertex(i: Int, join: Boolean) {
                    val r = if (i < 8) 23f + 7*sin(turn) else 49f
                    point(if (i and 1 == 0) r else -r, if (i and 2 == 0) r else -r,
                        if (i and 4 == 0) r else -r, join, if (join) 2.4f else 0f)
                }
                for (i in 0..15) for (bit in 0..3) {
                    val other = i xor (1 shl bit)
                    if (other > i) {
                        vertex(i, false)
                        vertex(other, true)
                    }
                }
            }
            Face.Helix -> {
                c.rotate(27f)
                for (i in -12..12) {
                    val a = i*.37f
                    point(36*cos(a), i*6f, 36*sin(a), false, 3.7f)
                    point(-36*cos(a), i*6f, -36*sin(a), true, 3.7f)
                }
            }
            Face.Atlas -> {
                c.rotate(-22f)
                point(0f, -90f, 0f, false)
                point(0f, 90f, 0f)
                for (j in 0..7) for (i in 0..64) {
                    val a = i*TAU/64
                    val b = j*TAU/16
                    point(72*cos(a)*cos(b), 72*sin(a), 72*cos(a)*sin(b), i > 0)
                }
                for (j in -3..3) for (i in 0..64) {
                    val a = i*TAU/64
                    val b = j*TAU/16
                    point(72*cos(b)*cos(a), 72*sin(b), 72*cos(b)*sin(a), i > 0)
                }
            }
            Face.Halo -> for (i in 0..47) for (j in 0..13) {
                val a = i*TAU/48
                val b = j*TAU/14 + a*3
                val r = 57 + 22*cos(b)
                point(r*cos(a), 22*sin(b), r*sin(a), false, 1.75f)
            }
            Face.Crystal -> {
                for (i in 0..7) {
                    val a = i*TAU/8
                    val b = (i+1)*TAU/8
                    point(0f, -80f, 0f, false)
                    point(51*cos(a), -15f, 51*sin(a), true, 3f)
                    point(0f, 80f, 0f)
                    point(51*cos(b), -15f, 51*sin(b))
                    point(51*cos(a), -15f, 51*sin(a))
                }
            }
            Face.Knot -> for (j in -2..2) for (i in 0..180) {
                val a = i*TAU/180
                val r = 49 + j*4 + 22*cos(3*a)
                point(r*cos(2*a), r*sin(2*a), 25*sin(3*a), i > 0)
            }
            else -> error("Unsupported sculpture $face")
        }
    }
}
