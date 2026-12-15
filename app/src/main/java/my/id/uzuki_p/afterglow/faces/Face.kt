package my.id.uzuki_p.afterglow.faces

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import java.time.LocalDateTime
import kotlin.math.pow

/**
 * Everything a face may show. Faces animate only while [intro] or [change] is below 1:
 * once when the display appears, and briefly when the minute turns. Then they hold still.
 */
data class FaceState(
    val now: LocalDateTime,
    val battery: Int,
    val charging: Boolean,
    val accent: Int,
    val use24h: Boolean,
    /** Entrance progress, 0..1. */
    val intro: Float = 1f,
    /** Seconds since the entrance began, clamped to its length. */
    val introSec: Float = 0f,
    /** Minute-turn progress, 0..1. */
    val change: Float = 1f,
    val continuous: Boolean = false,
)

interface FaceRenderer {
    val introSeconds: Float get() = 2.6f
    /** 0 means the face has no minute-turn transition. */
    val changeSeconds: Float get() = 0f
    /** Lowest y the last draw used, so the display can fit notifications underneath. */
    val contentBottom: Float get() = 0f

    /** Draw the face; [u] is width/360 so previews and full screen scale alike. */
    fun draw(c: Canvas, w: Float, h: Float, u: Float, s: FaceState)
}

enum class Face(val label: String, val blurb: String) {
    Tesseract("Tesseract", "A cube turns inside another, linked by threads of light."),
    Helix("Helix", "Twin strands twist around a ladder of glowing beads."),
    Atlas("Atlas", "A tiny globe spins under a tilted axis."),
    Halo("Halo", "A doughnut of stardust tumbles into view."),
    Crystal("Crystal", "A cut gemstone rotates to catch the light."),
    Knot("Knot", "A trefoil threads itself through three loops."),
    Tunnel("Tunnel", "A corridor of light rushes past the clock."),
    Saturn("Saturn", "Rings swing around a striped planet."),
    Pendulum("Pendulum", "Five suspended beads trade a swinging impulse."),
    Lantern("Lantern", "A ribbed paper lantern sways on its cord."),
    Fountain("Fountain", "Droplets arc out of a rippling pool."),
    Dandelion("Dandelion", "A breeze carries seeds away from a puff of silk."),
    Beacon("Beacon", "A lighthouse sweeps its beam across the sea."),
    Kite("Kite", "A diamond kite climbs with a fluttering tail."),
    Eclipse("Eclipse", "A dark moon slips across a radiant sun."),
    Spool("Spool", "A looping line draws a five-pointed rosette."),
    Equalizer("Equalizer", "A bank of glowing bars dances to a silent beat."),
    Snow("Snow", "Six branches grow into a frost crystal."),
    Ripple("Ripple", "A falling drop sends rings across still water."),
    Aurora("Aurora", "Curtains of light ripple above a star field."),
    Bloom("Bloom", "Two rings of petals unfurl around a glowing centre."),
    Vinyl("Vinyl", "A record spins up as the needle finds the groove."),
    Jelly("Medusa", "A little jellyfish rises, trailing six ribbons."),
    Gate("Torii", "A shrine gate rises in front of a setting sun."),
    Tape("Mixtape", "The reels of a pocket cassette turn together."),
    Peaks("Summit", "A mountain range draws itself beneath a rising moon."),
    Sand("Hourglass", "Grains fall through a glass that turns each minute."),
    Bit("Byte", "A pixel ghost floats in and glances sideways."),
    Wings("Moth", "A luna moth opens its wings under a crescent."),
    Sonar("Sonar", "A circular scan picks out three distant echoes."),
    Lyra("Lyra", "Stars trace a cat, then its eyes blink at each new minute."),
    Crane("Origami", "A paper crane unfolds and beats its wings."),
    Pulse("Pulse", "A signal sweeps across a tiny oscilloscope."),
    Fireflies("Fireflies", "A swarm gathers into the time, and regroups each minute."),
    Tide("Tide", "The hour fills like a harbour gauge as the minutes rise."),
    Orrery("Orrery", "Hour and minute orbit a battery sun."),
    Spoken("Spoken", "The time, the way you would say it out loud."),
    Horizon("Horizon", "The sun or tonight's moon, crossing the sky."),
    Draft("Draft", "A pen drafts the time on a blueprint, measured and titled with the date."),
    Stdout("Stdout", "A terminal types a command and prints the time."),
    Neko("Neko", "A cat drawn in one line naps on the time, and blinks at you."),
    Peek("Peek", "A cat-eared girl, or your own picture, pops up over the time."),
    ;

    val loopMillis: Int get() = when (this) {
        Tesseract, Atlas, Crystal, Halo, Knot, Snow, Spool -> 10000
        Helix, Saturn, Beacon, Eclipse, Aurora, Vinyl, Sand -> 6000
        Tunnel, Lantern, Dandelion, Kite, Ripple, Tape, Jelly, Sonar, Wings -> 4000
        Pendulum, Fountain, Equalizer -> 2400
        else -> 0
    }

    fun renderer(ctx: Context): FaceRenderer = when (this) {
        Tesseract, Helix, Atlas, Halo, Crystal,
        Knot, Tunnel, Saturn, Pendulum, Lantern,
        Fountain, Dandelion, Beacon, Kite, Eclipse,
        Spool, Equalizer, Snow, Ripple, Aurora -> VignetteFace(ctx, this)
        Bloom, Vinyl, Jelly, Gate, Tape, Peaks, Sand, Bit, Wings, Sonar -> VignetteFace(ctx, this)
        Lyra, Crane, Pulse -> SketchFace(ctx, this)
        Fireflies -> FirefliesFace(ctx)
        Tide -> TideFace(ctx)
        Orrery -> OrreryFace(ctx)
        Spoken -> SpokenFace(ctx)
        Horizon -> HorizonFace(ctx)
        Draft -> DraftFace(ctx)
        Stdout -> StdoutFace(ctx)
        Neko -> SillFace(ctx, SillFace.Sitter.Cat)
        Peek -> SillFace(ctx, SillFace.Sitter.Peek)
    }
}

/** Shared night palette. Secondary ink stays dim so the accent carries the time. */
object Ink {
    const val ASH = 0xFF7C776F.toInt()
    const val SOOT = 0xFF2E2C2A.toInt()

    fun withAlpha(color: Int, a: Float): Int =
        Color.argb((Color.alpha(color) * a.coerceIn(0f, 1f)).toInt(), Color.red(color), Color.green(color), Color.blue(color))
}

object Ease {
    fun clamp01(x: Float) = x.coerceIn(0f, 1f)
    /** Progress of [p] through the window [from, to], clamped. */
    fun span(p: Float, from: Float, to: Float) = clamp01((p - from) / (to - from))
    fun outCubic(x: Float) = 1 - (1 - x).pow(3)
    fun inOutCubic(x: Float) = if (x < 0.5f) 4 * x * x * x else 1 - (-2 * x + 2).pow(3) / 2
    fun outBack(x: Float): Float {
        val c1 = 1.70158f; val c3 = c1 + 1
        return 1 + c3 * (x - 1).pow(3) + c1 * (x - 1).pow(2)
    }
    fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
}

internal fun minuteKey(s: FaceState) = s.now.hour * 60 + s.now.minute

internal fun hourText(s: FaceState): String {
    val h = s.now.hour
    return if (s.use24h) "%02d".format(h) else ((h + 11) % 12 + 1).toString()
}

internal fun clockText(s: FaceState): String =
    if (s.use24h) "%02d:%02d".format(s.now.hour, s.now.minute)
    else "%d:%02d".format((s.now.hour + 11) % 12 + 1, s.now.minute)

private val DAYS = arrayOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
private val MONTHS = arrayOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")

internal fun dateText(s: FaceState): String =
    "${DAYS[s.now.dayOfWeek.value - 1]} ${s.now.dayOfMonth} ${MONTHS[s.now.monthValue - 1]}"

/** Writes into [out] the first [t] (0..1) of every contour of [src], so outlines draw themselves on. */
internal fun trimPath(src: android.graphics.Path, t: Float, out: android.graphics.Path) {
    out.reset()
    if (t <= 0f) return
    if (t >= 1f) { out.addPath(src); return }
    val pm = android.graphics.PathMeasure(src, false)
    do { pm.getSegment(0f, pm.length * t, out, true) } while (pm.nextContour())
}

/** Day of the year, and how many days the year has. */
internal fun dayOfYear(s: FaceState) = s.now.dayOfYear to s.now.toLocalDate().lengthOfYear()
