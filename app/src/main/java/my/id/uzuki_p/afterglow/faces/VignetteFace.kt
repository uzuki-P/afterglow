package my.id.uzuki_p.afterglow.faces

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import my.id.uzuki_p.afterglow.Fonts
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Small ink scenes. Each minute returns to the same resting pose without moving the clock. */
internal class VignetteFace(ctx: Context, private val face: Face) : FaceRenderer {
    override val introSeconds = when (face) {
        Face.Jelly, Face.Peaks, Face.Bloom -> 2.8f
        Face.Bit, Face.Tape -> 1.8f
        else -> 2.3f
    }
    override val changeSeconds = 1.2f
    override var contentBottom = 0f
        private set

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 1.8f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        textAlign = Paint.Align.CENTER
    }
    private val path = Path()
    private val scene = MotionScene()
    private val date = Fonts.fraunces(ctx, 380, 14)
    private val digits = when (face) {
        Face.Bit, Face.Sonar, Face.Tape -> Typeface.MONOSPACE
        Face.Gate, Face.Wings, Face.Bloom -> Fonts.fraunces(ctx, 300)
        else -> Fonts.shoulders(ctx, 300)
    }
    private var accent = 0
    private var alpha = 1f
    private fun ink(strength: Float = 1f, fill: Boolean = false): Paint {
        paint.color = Ink.withAlpha(accent, strength * alpha)
        paint.style = if (fill) Paint.Style.FILL else Paint.Style.STROKE
        return paint
    }

    override fun draw(c: Canvas, w: Float, h: Float, u: Float, s: FaceState) {
        val scale = minOf(u, h / 510f)
        val origin = h * .43f
        val p = s.intro
        val t = if (p < 1f) p else s.change
        val wave = sin(t * PI).toFloat()
        accent = s.accent
        alpha = Ease.span(p, 0f, .23f)
        c.save()
        c.translate(w / 2, origin)
        c.scale(scale, scale)
        c.save()
        c.translate(0f, -76f)
        when (face) {
            Face.Bloom -> bloom(c, p, wave)
            Face.Vinyl -> vinyl(c, p, if (s.continuous) t else Ease.outCubic(t))
            Face.Jelly -> jelly(c, p, wave)
            Face.Gate -> gate(c, p, wave)
            Face.Tape -> tape(c, p, t)
            Face.Peaks -> peaks(c, p, wave)
            Face.Sand -> sand(c, t)
            Face.Bit -> ghost(c, p, wave)
            Face.Wings -> wings(c, p, wave)
            Face.Sonar -> sonar(c, t)
            else -> scene.draw(c, face, s.accent, p, t, s.continuous)
        }
        c.restore()
        paint.typeface = digits
        paint.textSize = when (digits) {
            Typeface.MONOSPACE -> 72f
            else -> if (face == Face.Gate || face == Face.Wings || face == Face.Bloom) 82f else 104f
        }
        val clock = clockText(s)
        paint.textSize *= minOf(1f, 302f / paint.measureText(clock))
        c.drawText(clock, 0f, 94f, ink(Ease.span(p, .12f, .64f), true))
        paint.typeface = date
        paint.textSize = 17f
        paint.color = Ink.withAlpha(0xffbeb7b1.toInt(), Ease.span(p, .43f, .86f))
        c.drawText(dateText(s), 0f, 130f, paint)
        contentBottom = origin + 136f * scale
        c.restore()
    }

    private fun bloom(c: Canvas, p: Float, wave: Float) {
        for (i in 0 until 24) {
            c.rotate(15f)
            val length = Ease.outCubic(Ease.span(p, i * .018f, .55f + i * .018f)) *
                (if (i % 2 == 0) 77f else 52f) * (1 - wave * .18f)
            path.rewind()
            path.moveTo(0f, -9f)
            path.quadTo(29f, -length * .64f, 0f, -length)
            path.quadTo(-29f, -length * .64f, 0f, -9f)
            c.drawPath(path, ink(if (i % 2 == 0) .62f else .94f))
        }
        c.drawCircle(0f, 0f, 6f + wave * 3, ink(1f, true))
    }

    private fun vinyl(c: Canvas, p: Float, t: Float) {
        c.translate(-15f, 0f)
        c.save()
        c.rotate(360 * t)
        for (i in 0..8) {
            val r = 30f + 5*i
            c.drawCircle(0f, 0f, r, ink(if (i == 8) .9f else .24f))
            for (a in 0..1) c.drawArc(-r,-r,r,r, 30f + 180*a, 27f, false, ink(.74f))
        }
        c.drawCircle(0f, 0f, 22f, ink(.4f,true))
        c.drawCircle(0f, 0f, 4f, ink())
        c.drawLine(-6f,-12f,6f,-12f,ink())
        c.restore()
        c.rotate(-32f * (1 - Ease.inOutCubic(p)), 94f,-56f)
        c.drawCircle(94f,-56f,8f,ink())
        c.drawLine(94f,-48f,74f,17f,ink())
        c.drawLine(74f,17f,55f,29f,ink())
        c.drawCircle(55f,29f,4f,ink(1f,true))
    }

    private fun jelly(c: Canvas, p: Float, wave: Float) {
        c.translate(0f, 65 * (1 - Ease.outCubic(p)) - wave * 16)
        c.scale(1 - wave * .15f, 1 + wave * .08f)
        path.rewind()
        path.moveTo(-58f,-8f)
        path.cubicTo(-57f,-95f,57f,-95f,58f,-8f)
        for (i in 0..5) path.rQuadTo(-9.67f,12f,-116f/6,0f)
        c.drawPath(path, ink(.13f,true))
        c.drawPath(path, ink())
        for (i in 0..5) {
            val x = -48f + i * 19
            val bend = 20f * sin(i + 5f * wave)
            val end = 50f + 11 * (i % 3)
            path.rewind()
            path.moveTo(x,-3f)
            path.cubicTo(x+bend,23f,x-bend,32f,x+bend/2,end)
            c.drawPath(path, ink(.72f))
            c.drawCircle(x+bend/2,end,2f,ink(1f,true))
        }
        for (i in 0..2) c.drawCircle(74f + i%2 * 12, 8f-26*i-20*wave, 2f+i, ink(.6f))
    }

    private fun gate(c: Canvas, p: Float, wave: Float) {
        val sun = -19f + (1 - p) * 48
        c.drawCircle(0f,sun,53f,ink(.16f,true))
        c.drawCircle(0f,sun,53f,ink(.55f))
        val top = 37f - 84 * Ease.outCubic(p)
        for (side in -1..1 step 2) {
            val x = 55f * side
            c.drawLine(x,top,x*1.1f,39f,ink())
            c.drawLine(x*.9f,top,x,39f,ink())
        }
        c.drawLine(-78f,top+19,78f,top+19,ink())
        path.rewind()
        path.moveTo(-91f,top-9)
        path.quadTo(0f,top+11,91f,top-9)
        path.rLineTo(-8f,8f)
        path.quadTo(0f,top+15,-83f,top-1)
        path.close()
        c.drawPath(path,ink(.9f,true))
        for (i in 0..4) {
            val r = 103f - i*17 + wave*11
            val shift = sin(i*2f + wave*3)*11
            c.drawLine(-r+shift,41f+i*7,r+shift,41f+i*7,ink(.85f-i*.14f))
        }
    }

    private fun tape(c: Canvas, p: Float, t: Float) {
        c.translate(-130f * (1 - Ease.outCubic(p)), 0f)
        c.drawRoundRect(-101f,-61f,101f,61f,9f,9f,ink())
        c.drawRoundRect(-90f,-49f,90f,29f,6f,6f,ink(.5f))
        c.drawRoundRect(-72f,-21f,72f,19f,20f,20f,ink(.8f))
        c.drawLine(-72f,-35f,72f,-35f,ink(.6f))
        for (side in -1..1 step 2) {
            val x = 51f * side
            c.save()
            c.translate(x,-1f)
            c.rotate(240*t)
            c.drawCircle(0f,0f,13f,ink())
            repeat(6) {
                c.rotate(60f)
                c.drawLine(0f,8f,0f,13f,ink())
            }
            c.restore()
            c.drawLine(x*1.38f,60f,x*1.2f,39f,ink())
            c.drawCircle(x*.81f,50f,3f,ink())
        }
        c.drawLine(-61f,39f,61f,39f,ink())
    }

    private fun peaks(c: Canvas, p: Float, wave: Float) {
        c.drawCircle(49f,-43f+66*(1-p)-9*wave,24f,ink(.68f))
        c.save()
        c.clipRect(-142f,-90f,284*p-142,78f)
        for (i in 0..2) {
            val y = -60f + 35*i
            val x = if (i == 1) 62f else -27f-i*17
            path.rewind()
            path.moveTo(-138f,59f)
            path.lineTo(x-40,y+44)
            path.lineTo(x-27,y+34)
            path.lineTo(x-21,y+38)
            path.lineTo(x,y)
            path.lineTo(x+45,y+53)
            path.lineTo(x+62,y+42)
            path.lineTo(138f,64f)
            ink(1f,true).color = android.graphics.Color.BLACK
            c.drawPath(path,paint)
            c.drawPath(path,ink(.5f+i*.22f))
            c.drawLine(x,y,x+6,y+22,ink(.7f))
            c.drawLine(x+6,y+22,x+20,y+36,ink(.5f))
        }
        c.restore()
    }

    private fun sand(c: Canvas, t: Float) {
        c.rotate(180f * (Ease.inOutCubic(Ease.span(t,0f,.5f))-1))
        for (side in -1..1 step 2) {
            c.drawLine(-53f,71f*side,53f,71f*side,ink())
            path.rewind()
            path.moveTo(-45f,65f*side)
            path.cubicTo(-45f,20f*side,-4f,18f*side,-4f,0f)
            path.lineTo(4f,0f)
            path.cubicTo(4f,18f*side,45f,20f*side,45f,65f*side)
            path.close()
            c.drawPath(path,ink(.78f))
        }
        val fall = Ease.span(t,.48f,1f)
        for (i in 0..65) {
            val x = ((i*37)%61-30).toFloat()
            val y = 59f - (30-kotlin.math.abs(x)) * ((i*17)%13) / 17f
            val f = Ease.span(fall,i*.009f,.41f+i*.009f)
            c.drawCircle(x*kotlin.math.abs(2*f-1),y*(2*f-1),1.6f,ink(1f,true))
        }
    }

    private fun ghost(c: Canvas, p: Float, wave: Float) {
        c.translate(0f, (1-p)*45-wave*19)
        for (row in ghostPixels.indices) for (col in ghostPixels[row].indices) {
            val pixel = ghostPixels[row][col]
            if (pixel == ' ') continue
            val x = (col-6)*10f + if (pixel == 'o') wave*5 else 0f
            val y = (row-6)*10f
            c.drawRect(x,y,x+9,y+9,ink(if (pixel == '.') .28f else 1f,true))
        }
    }

    private fun wings(c: Canvas, p: Float, wave: Float) {
        c.drawArc(-12f,-80f,12f,-56f,0f,180f,false,ink(.82f))
        for (side in -1..1 step 2) {
            c.save()
            c.scale(side * (.18f + .82f * Ease.outCubic(p)) * (1-.52f*wave),1f)
            path.rewind()
            path.moveTo(0f,0f)
            path.cubicTo(21f,-52f,113f,-71f,102f,-47f)
            path.quadTo(93f,-4f,46f,8f)
            path.quadTo(69f,43f,86f,70f)
            path.quadTo(23f,43f,0f,12f)
            c.drawPath(path,ink(.14f,true))
            c.drawPath(path,ink())
            c.drawOval(33f,-26f,50f,-13f,ink())
            c.drawLine(0f,9f,45f,8f,ink(.7f))
            c.drawLine(0f,-12f,13f,-33f,ink())
            c.restore()
        }
        c.drawOval(-3f,-14f,3f,26f,ink(1f,true))
    }

    private fun sonar(c: Canvas, t: Float) {
        for (i in 1..4) c.drawCircle(0f,0f,i*18f,ink(.18f+i*.09f))
        for (i in 0..11) {
            c.rotate(30f)
            c.drawLine(0f,68f,0f,75f,ink(.85f))
        }
        for (i in 0..2) {
            val angle = .6f + i*2.1f
            val r = 27f + i*14
            c.drawCircle(cos(angle)*r,sin(angle)*r,3f,ink(if (angle < t*2*PI) 1f else .3f,true))
        }
        c.rotate(360*t)
        for (i in 0..11) {
            c.drawLine(0f,0f,72f,0f,ink(.92f-i*.075f))
            c.rotate(-3f)
        }
    }

    companion object {
        private val ghostPixels = listOf("    ####    ","  ##....##  "," #........# ","#..........#",
            "#..oo..oo..#","#..oo..oo..#","#..........#","#....##....#","#..........#",
            "#..........#","#..##..##..#"," ##  ##  ## ")
    }
}
