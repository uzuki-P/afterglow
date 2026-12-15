package my.id.uzuki_p.afterglow

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.drawable.Drawable
import android.os.BatteryManager
import android.os.SystemClock
import android.view.Choreographer
import android.text.TextPaint
import android.text.TextUtils
import android.text.format.DateFormat
import android.view.View
import my.id.uzuki_p.afterglow.faces.Ease
import my.id.uzuki_p.afterglow.faces.Face
import my.id.uzuki_p.afterglow.faces.FaceRenderer
import my.id.uzuki_p.afterglow.faces.FaceState
import my.id.uzuki_p.afterglow.faces.Ink
import java.time.LocalDateTime

/**
 * Draws one face plus the notification footer. Redraws once a minute, and shifts
 * everything a few pixels each minute so no pixel stays lit in the same place.
 */
class AodView(context: Context) : View(context) {
    var face: Face = Face.Fireflies
        set(v) { if (field != v || !rendererReady) { field = v; renderer = v.renderer(context); rendererReady = true; replay() } }
    var accent: Int = Accent.Sodium.color
        set(v) { field = v; invalidate() }
    /** A fixed time for previews; null follows the clock. */
    var frozenTime: LocalDateTime? = null
        set(v) { field = v; invalidate() }
    var notifications = NotificationStyle.Off
        set(v) { field = v; invalidate() }
    /** Pocket mode: draw nothing at all. Uncovering restarts motion. */
    var blank = false
        set(v) {
            if (field == v) return
            field = v
            updateSubscription()
            if (v) invalidate() else replay()
        }
    var shiftPixels = true
    var animateMinute = true
    var loopFaces = false
        set(value) {
            if (field == value) return
            field = value
            if (face.loopMillis > 0) replay()
        }

    private var rendererReady = false
    private var introStart = SystemClock.uptimeMillis()
    private var changeStart = 0L
    private var lastKey = -1
    private var looping = false
    private val frame = Choreographer.FrameCallback { looping = false; invalidate() }

    /** Restart the face's built-in animation or loop. */
    fun replay() {
        introStart = SystemClock.uptimeMillis()
        changeStart = 0L
        invalidate()
    }

    private var renderer: FaceRenderer = face.renderer(context).also { rendererReady = true }
    private var battery = 100
    private var charging = false
    private var waiting = NotificationWatcher.Snapshot()
    private val tint = HashMap<Int, PorterDuffColorFilter>()
    private val footer = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.fraunces(context, 380, 14)
        textAlign = android.graphics.Paint.Align.CENTER
    }

    internal var trace: DisplayTrace? = null
    var checkPolicy: (() -> Unit)? = null
    private val ticker = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            // Battery broadcasts arrive every few seconds while charging (voltage, temperature);
            // only redraw when what the face shows actually changed.
            if (i.action == Intent.ACTION_BATTERY_CHANGED && !readBattery(i)) return
            trace?.tick()
            checkPolicy?.invoke()
            invalidate()
        }
    }
    private val iconListener: (NotificationWatcher.Snapshot) -> Unit = { snap -> post { trace?.let { it.notificationUpdates++ }; waiting = snap; invalidate() } }
    private val rowTitle = TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { typeface = Fonts.fraunces(context, 420, 14) }
    private val rowText = TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { typeface = Fonts.fraunces(context, 340, 14) }

    init { setBackgroundColor(Color.BLACK) }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        context.registerReceiver(ticker, f)?.let { readBattery(it, initial = true) }
        checkPolicy?.invoke()
        updateSubscription()
        replay()
    }

    private fun updateSubscription() {
        if (isAttachedToWindow && !blank && notifications != NotificationStyle.Off) {
            NotificationWatcher.Store.listen(iconListener)
        } else {
            NotificationWatcher.Store.unlisten(iconListener)
        }
    }

    override fun onDetachedFromWindow() {
        Choreographer.getInstance().removeFrameCallback(frame)
        looping = false
        context.unregisterReceiver(ticker)
        NotificationWatcher.Store.unlisten(iconListener)
        super.onDetachedFromWindow()
    }

    /** Returns whether the shown level or charging state changed. */
    private fun readBattery(i: Intent, initial: Boolean = false): Boolean {
        val before = battery to charging
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        if (level >= 0) battery = level * 100 / scale
        val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val changed = (battery to charging) != before
        if (initial || changed) trace?.battery(i, battery, charging)
        return changed
    }

    override fun onDraw(canvas: Canvas) {
        trace?.let { it.frames++ }
        if (blank) return
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0f) return
        val u = w / 360f
        val now = frozenTime ?: LocalDateTime.now()
        val nowMs = SystemClock.uptimeMillis()
        val key = now.hour * 60 + now.minute
        if (lastKey != -1 && key != lastKey) changeStart = nowMs
        lastKey = key

        val r = renderer
        val motionEnabled = android.animation.ValueAnimator.areAnimatorsEnabled()
        val period = face.loopMillis
        val continuous = loopFaces && motionEnabled && period > 0
        val introLen = if (motionEnabled && !continuous) r.introSeconds else 0f
        val introSec = if (introLen > 0f) ((nowMs - introStart) / 1000f).coerceIn(0f, introLen) else introLen
        val intro = if (introLen > 0f) introSec / introLen else 1f
        val changeLen = r.changeSeconds
        val change = if (continuous) {
            val elapsed = nowMs - introStart
            (elapsed.coerceAtLeast(0L) % period) / period.toFloat()
        } else if (!motionEnabled || !animateMinute || changeLen <= 0f || changeStart == 0L) 1f
            else ((nowMs - changeStart) / 1000f / changeLen).coerceIn(0f, 1f)
        val state = FaceState(now, battery, charging, accent, DateFormat.is24HourFormat(context), intro, introSec, change, continuous)

        canvas.save()
        if (shiftPixels) {
            val m = now.hour * 60 + now.minute
            canvas.translate(((m * 7) % 13 - 6) * u, ((m * 5) % 17 - 8) * u)
        }
        r.draw(canvas, w, h, u, state)
        drawFooter(canvas, w, h, u, state)
        canvas.restore()

        // Keep drawing frames only while something is moving; then hold still.
        if ((intro < 1f || change < 1f) && isAttachedToWindow && !looping) {
            looping = true
            // Cap steady motion around 15 fps. Entrances and minute turns keep their normal cadence.
            if (continuous) Choreographer.getInstance().postFrameCallbackDelayed(frame, 60L)
            else Choreographer.getInstance().postFrameCallback(frame)
        }
    }

    private fun drawFooter(c: Canvas, w: Float, h: Float, u: Float, s: FaceState) {
        val y = h * 0.86f
        val shown = if (notifications != NotificationStyle.Off) waiting.icons.take(6) else emptyList()
        val fade = Ease.span(s.intro, 0.8f, 1f)
        if (notifications == NotificationStyle.Details) drawDetails(c, w, y - 18 * u - 22 * u, u, fade)
        if (shown.isNotEmpty()) {
            val size = (18 * u).toInt()
            val gap = 14 * u
            val total = shown.size * size + (shown.size - 1) * gap
            var x = (w - total) / 2
            val filter = tint.getOrPut(Ink.ASH) { PorterDuffColorFilter(Ink.ASH, PorterDuff.Mode.SRC_IN) }
            for (d in shown) {
                val dr = d.constantState?.newDrawable()?.mutate() ?: d
                dr.setBounds(x.toInt(), (y - size).toInt(), x.toInt() + size, y.toInt())
                dr.colorFilter = filter
                dr.alpha = (255 * fade).toInt()
                dr.draw(c)
                x += size + gap
            }
        }
        val note = when {
            s.charging && s.battery >= 100 -> "Charged"
            s.charging -> "Charging, ${s.battery}%"
            s.battery <= 20 -> "${s.battery}% battery"
            else -> null
        }
        if (note != null) {
            footer.color = Ink.withAlpha(if (s.charging) Ink.ASH else s.accent, fade)
            footer.textSize = 15 * u
            c.drawText(note, w / 2, y + 34 * u, footer)
        }
    }

    /** The newest notifications, one line of title and one of text each, stacked up from [bottom]. */
    private fun drawDetails(c: Canvas, w: Float, bottom: Float, u: Float, fade: Float) {
        val items = waiting.items
        if (items.isEmpty() || fade <= 0f) return
        val rowH = 44 * u
        val top = renderer.contentBottom + 20 * u
        val rows = minOf(items.size, ((bottom - top) / rowH).toInt())
        if (rows <= 0) return
        val iconSize = (16 * u).toInt()
        val left = 44 * u
        val textLeft = left + iconSize + 12 * u
        val maxW = w - textLeft - left
        rowTitle.textSize = 15 * u
        rowText.textSize = 13.5f * u
        rowTitle.color = Ink.withAlpha(0xFFD9D3C5.toInt(), fade)
        rowText.color = Ink.withAlpha(Ink.ASH, fade)
        val filter = tint.getOrPut(Ink.ASH) { PorterDuffColorFilter(Ink.ASH, PorterDuff.Mode.SRC_IN) }
        var y = bottom - rows * rowH
        for (item in items.take(rows)) {
            val titleY = y + 16 * u
            val dr = item.icon.constantState?.newDrawable()?.mutate() ?: item.icon
            val iy = (titleY - 13 * u).toInt()
            dr.setBounds(left.toInt(), iy, left.toInt() + iconSize, iy + iconSize)
            dr.colorFilter = filter
            dr.alpha = (255 * fade).toInt()
            dr.draw(c)
            val title = TextUtils.ellipsize(item.title, rowTitle, maxW, TextUtils.TruncateAt.END)
            c.drawText(title, 0, title.length, textLeft, titleY, rowTitle)
            if (item.text.isNotEmpty()) {
                val text = TextUtils.ellipsize(item.text, rowText, maxW, TextUtils.TruncateAt.END)
                c.drawText(text, 0, text.length, textLeft, titleY + 19 * u, rowText)
            }
            y += rowH
        }
    }
}
