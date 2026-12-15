package my.id.uzuki_p.afterglow.faces

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import my.id.uzuki_p.afterglow.Fonts

/**
 * The time as words, set large and left-aligned. On appearing, and whenever the
 * phrase changes, the letters ink in one by one: each starts hairline-thin and
 * swells to its resting weight.
 */
class SpokenFace(private val ctx: Context) : FaceRenderer {
    override var contentBottom = 0f
        private set
    override val introSeconds = 2.4f
    override val changeSeconds = 2.4f

    private val word = Paint(Paint.ANTI_ALIAS_FLAG)
    private val hedge = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Fonts.fraunces(ctx, 200, 144, soft = 100) }
    private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Fonts.fraunces(ctx, 380, 14) }

    private var phraseKey = ""
    private var revealing = false

    override fun draw(c: Canvas, w: Float, h: Float, u: Float, s: FaceState) {
        val (qualifier, lines) = phrase(s.now.hour, s.now.minute)
        val key = (qualifier ?: "") + lines.joinToString(" ")
        // Reveal progress: the entrance, or a fresh reveal when the words change.
        if (key != phraseKey && phraseKey.isNotEmpty()) revealing = true
        phraseKey = key
        val reveal = when {
            s.intro < 1f -> s.intro
            revealing -> s.change
            else -> 1f
        }
        if (reveal >= 1f) revealing = false

        val left = 34 * u
        val maxW = w - left * 2
        word.typeface = Fonts.fraunces(ctx, REST, 144, soft = 100, wonk = 1)
        var size = 76 * u
        word.textSize = size
        val widest = lines.maxOf { word.measureText(it) }
        if (widest > maxW) size *= maxW / widest
        word.textSize = size
        hedge.textSize = size * 0.42f
        val lead = size * 1.02f

        val chars = lines.sumOf { it.length } + (qualifier?.length ?: 0)
        val per = 0.55f / chars.coerceAtLeast(1)
        var index = 0

        val blockH = lines.size * lead + (if (qualifier != null) hedge.textSize * 1.6f else 0f)
        var y = h * 0.40f - blockH / 2
        if (qualifier != null) {
            y += hedge.textSize
            val a = Ease.span(reveal, 0f, 0.25f)
            hedge.color = Ink.withAlpha(Ink.ASH, a)
            c.drawText(qualifier, left + size * 0.04f, y, hedge)
            y += hedge.textSize * 0.6f
            index += qualifier.length
        }
        for (line in lines) {
            y += lead
            var x = left
            for (ch in line) {
                val start = 0.1f + index * per
                val t = Ease.outCubic(Ease.span(reveal, start, start + 0.3f))
                index++
                val str = ch.toString()
                // Advance by the resting weight so letters never shift once placed.
                word.typeface = Fonts.fraunces(ctx, REST, 144, soft = 100, wonk = 1)
                val adv = word.measureText(str)
                if (t > 0f) {
                    val wght = (THIN + (REST - THIN) * t).toInt() / 10 * 10
                    word.typeface = Fonts.fraunces(ctx, wght, 144, soft = 100, wonk = 1)
                    word.color = Ink.withAlpha(s.accent, t)
                    c.drawText(str, x, y + (1 - t) * 10 * u, word)
                }
                x += adv
            }
        }

        val tail = Ease.span(reveal, 0.75f, 1f)
        small.textSize = 22 * u
        small.color = Ink.withAlpha(s.accent, tail)
        y += 50 * u
        c.drawText(period(s.now.hour), left + 2 * u, y, small)
        small.textSize = 16 * u
        small.color = Ink.withAlpha(Ink.ASH, if (s.intro < 1f) tail else 1f)
        y += 28 * u
        c.drawText("${clockText(s)}, ${dateText(s)}", left + 2 * u, y, small)
        contentBottom = y + 6 * u
    }

    companion object {
        private const val THIN = 100
        private const val REST = 300
        private val NUM = arrayOf("", "five", "ten", "quarter", "twenty", "twenty-five", "half")
        private val HOURS = arrayOf("twelve", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven")

        /** Returns an optional hedge ("almost", "just after") and the big lines. */
        fun phrase(hour: Int, minute: Int): Pair<String?, List<String>> {
            val nearest = ((minute + 2) / 5) * 5
            val diff = minute - nearest
            val qualifier = when { diff < 0 -> "almost"; diff > 0 -> "just after"; else -> null }
            val target = if (nearest > 30) (hour + 1) % 24 else hour
            val name = hourName(target, exact = nearest % 60 == 0)
            val lines = when {
                nearest == 0 || nearest == 60 -> if (name == "midnight" || name == "noon") listOf(name) else listOf(name, "o'clock")
                nearest <= 30 -> listOf(NUM[nearest / 5], "past", name)
                else -> listOf(NUM[(60 - nearest) / 5], "to", name)
            }
            return qualifier to lines
        }

        private fun hourName(h: Int, exact: Boolean): String = when {
            exact && h == 0 -> "midnight"
            exact && h == 12 -> "noon"
            else -> HOURS[h % 12]
        }

        fun period(hour: Int): String = when (hour) {
            in 5..11 -> "in the morning"
            in 12..16 -> "in the afternoon"
            in 17..20 -> "in the evening"
            else -> "at night"
        }
    }
}
