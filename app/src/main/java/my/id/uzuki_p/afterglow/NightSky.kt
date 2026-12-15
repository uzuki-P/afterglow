package my.id.uzuki_p.afterglow

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import kotlin.math.sin
import kotlin.random.Random

/** Still artwork behind the editor only. The display itself stays pure black. */
@Composable
internal fun NightSky(modifier: Modifier) {
    val stars = remember { Random(422).let { r -> List(118) { Triple(r.nextFloat(), r.nextFloat(), r.nextFloat()) } } }
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val unit = w / 400
        drawRect(Brush.verticalGradient(0f to Color(0xff10111e), .39f to Color(0xff27274d),
            .67f to Color(0xff785378), .84f to Color(0xffe69875), 1f to Color(0xff10111e)))
        for ((x,y,r) in stars) {
            val point = Offset(w*x,h*y*.77f)
            drawCircle(Color.White.copy(alpha = .14f + .67f*r), (.3f + .8f*r)*unit, point)
            if (r > .95f) {
                val arm = Offset(0f, 3*unit)
                drawLine(Color.White.copy(.68f), point-arm, point+arm, unit)
                drawLine(Color.White.copy(.68f), point-Offset(2*unit,0f), point+Offset(2*unit,0f), unit)
            }
        }
        for ((x,y) in listOf(.19f to .18f, .93f to .36f)) {
            val a = Offset(x*w, y*h)
            val b = a - Offset(.13f*w, -.072f*h)
            drawLine(Brush.linearGradient(listOf(Color.Transparent,Color(0xffffe2b9)),a,b),a,b,unit,StrokeCap.Round)
        }
        val ridge = Path()
        val random = Random(41)
        for ((layer,color) in listOf(0xff714c67,0xff423459,0xff27213e,0xff10111e).withIndex()) {
            ridge.reset()
            ridge.moveTo(0f,h)
            for (i in 0..180) {
                val x = i / 180f
                val edge = kotlin.math.abs(x - .5f) * 2
                val y = .89f + layer * .065f - edge * .21f +
                    .046f * sin(x * 16 + layer * 4) + .013f * sin(x * 39 - layer) + random.nextFloat() * .012f
                ridge.lineTo(x*w,y*h)
                if (layer >= 2 && i % 2 == 0) {
                    val height = (4 + random.nextFloat() * if (layer == 3) 34 else 11) * unit
                    for (tier in 0..3) {
                        val width = height * (.16f - tier * .032f)
                        ridge.lineTo(x*w-width, y*h-height*tier*.19f)
                        ridge.lineTo(x*w, y*h-height*(tier*.19f+.43f))
                        ridge.lineTo(x*w+width, y*h-height*tier*.19f)
                    }
                    ridge.lineTo(x*w, y*h)
                }
            }
            ridge.lineTo(w,h)
            ridge.close()
            drawPath(ridge,Color(color))
        }
        drawRect(Brush.verticalGradient(listOf(Color.Transparent,Color(0xff10111e)),.9f*h,h))
    }
}

@Composable
internal fun Arrow(direction: Int) {
    Canvas(Modifier.size(24.dp)) {
        val x = size.width * .19f * direction
        drawLine(Color.White, center - Offset(x / 2, size.height * .3f), center + Offset(x / 2, 0f), 2.dp.toPx(), StrokeCap.Round)
        drawLine(Color.White, center + Offset(x / 2, 0f), center + Offset(-x / 2, size.height * .3f), 2.dp.toPx(), StrokeCap.Round)
    }
}

@Composable
internal fun TabIcon(index: Int, color: Color) {
    Canvas(Modifier.size(20.dp)) {
        val u = size.width / 20
        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(1.6f * u)
        fun line(x: Float, y: Float, a: Float, b: Float) =
            drawLine(color, Offset(x*u,y*u), Offset(a*u,b*u), stroke.width, StrokeCap.Round)
        when (index) {
            0 -> {
                drawCircle(color, 8*u, style = stroke)
                line(10f,5f,10f,10f)
                line(10f,10f,14f,12f)
            }
            1 -> for ((i,h) in listOf(2,5,8,4,2).withIndex()) line(2f+i*4,10f-h,2f+i*4,10f+h)
            else -> for (i in 0..2) {
                val y = 4f + 6*i
                val x = if (i == 1) 13f else 7f
                line(2f,y,x-2,y)
                line(x+2,y,18f,y)
                drawCircle(color, 2*u, Offset(x*u,y*u), style = stroke)
            }
        }
    }
}
