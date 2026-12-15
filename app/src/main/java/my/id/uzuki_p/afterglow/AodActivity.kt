package my.id.uzuki_p.afterglow

import android.app.Activity
import android.app.KeyguardManager
import android.os.Build
import android.os.SystemClock
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.TriggerEvent
import android.hardware.TriggerEventListener
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.Window
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import java.lang.ref.WeakReference
import kotlin.math.acos
import kotlin.math.sqrt

/**
 * The always-on display. Double-tap to return to the lock screen.
 */
class AodActivity : Activity(), SensorEventListener {
    private lateinit var view: AodView
    private var sensors: SensorManager? = null
    private val handler = Handler(Looper.getMainLooper())

    private var mode = DisplayMode.Always
    private val tapMode get() = mode != DisplayMode.Always
    private var listening = false
    private var motion: Sensor? = null
    private val pickup = object : TriggerEventListener() {
        override fun onTrigger(event: TriggerEvent) {
            if (event.sensor != motion) return
            motion = null
            if (listening && !near && !awake) peek("pickup")
        }
    }
    /** Started by a notification while the screen was off: let the screen time out afterwards. */
    private var brief = false
    private var allowSleep = false
    private var awake = true
    private var near = false

    /** Smoothed gravity, and where it pointed when the display last went dark. */
    private val gravity = FloatArray(3)
    private var haveGravity = false
    private var rest: FloatArray? = null

    private var coverToken = ScreenCover.currentToken()
    private var systemWakeStart: Long? = null
    private var peekMs = PEEK_MS
    private var lockAfterPeek = false
    private val sleep = Runnable {
        awake = false
        rest = null
        applyBlank("timeout")
        if (lockAfterPeek && listening && hasWindowFocus() && !isFinishing &&
            getSystemService(KeyguardManager::class.java).isKeyguardLocked &&
            AodTriggerService.shouldShow(this)
        ) {
            // Leave the activity visible until Android turns off the display. Its screen-off
            // receiver ignores this transition, so the clock cannot immediately reopen.
            val accepted = ScreenCover.lockScreen()
            view.trace?.event("lock requested accepted=$accepted")
        } else if (lockAfterPeek) {
            view.trace?.event("lock skipped: clock not active on lock screen")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showing = true
        current = WeakReference(this)
        val prefs = Prefs(this)
        mode = prefs.displayMode
        brief = intent.getBooleanExtra(EXTRA_BRIEF, false)
        if (intent.getStringExtra(EXTRA_SOURCE) == WakeReason.SystemWake.name) {
            systemWakeStart = intent.getLongExtra(EXTRA_WAKE_TIME, SystemClock.elapsedRealtime())
        }
        val smart = mode == DisplayMode.Smart
        if (smart) peekMs = prefs.smartSeconds * 1000L
        allowSleep = smart || brief || (tapMode && prefs.allowSleep)
        lockAfterPeek = !intent.getBooleanExtra(EXTRA_MANUAL, false) &&
            (if (smart) prefs.smartLock else tapMode && prefs.allowSleep && prefs.lockAfterPeek)
        window.attributes = window.attributes.apply {
            // Lowest usable backlight, nudged up by the glow setting.
            screenBrightness = 0.004f + prefs.glow * 0.12f
        }
        view = AodView(this).apply {
            preferLowestRefreshRate(window, this)
            if (prefs.batteryLogging) {
                val source = intent.getStringExtra(EXTRA_SOURCE) ?: when {
                    brief -> "notification"
                    intent.getBooleanExtra(EXTRA_MANUAL, false) -> "preview"
                    else -> "screen-off"
                }
                trace = DisplayTrace(this, source, prefs)
            }
            if (!intent.getBooleanExtra(EXTRA_MANUAL, false)) {
                checkPolicy = {
                    if (!AodTriggerService.allowedNow(this@AodActivity, prefs)) {
                        trace?.event("stop requested by power or quiet hours policy")
                        keepScreenOn = false
                        finish()
                    }
                }
            }
            blank = true
            accent = prefs.accent.color
            notifications = prefs.notifications
            loopFaces = prefs.loopFaces
            animateMinute = prefs.animateMinute
            // Burn-in shifting only matters when the display stays lit; short peeks hold still.
            shiftPixels = prefs.shiftPixels && !tapMode && !brief
            alpha = 0f
        }
        setContentView(view)
        view.animate().alpha(0.45f + prefs.glow * 0.55f).setDuration(350).start()
        hideBars()

        val detector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean { view.trace?.event("double-tap"); finish(); return true }
        })
        view.setOnTouchListener { v, e ->
            // A tap on the dark screen wakes it and also counts toward a double-tap,
            // so a double-tap exits straight from dark.
            detector.onTouchEvent(e)
            if (e.action == MotionEvent.ACTION_UP) {
                v.performClick()
                if (!awake && !isFinishing) peek("tap")
            }
            if (e.action == MotionEvent.ACTION_DOWN) handler.removeCallbacks(sleep)
            if (awake && (e.action == MotionEvent.ACTION_UP || e.action == MotionEvent.ACTION_CANCEL)) schedule()
            true
        }

        sensors = getSystemService(SensorManager::class.java)
        if (tapMode && !smart && !intent.getBooleanExtra(EXTRA_PEEK, false) && !brief) {
            awake = false
            applyBlank("initial")
            if (lockAfterPeek) schedule()
        } else peek("initial")
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        coverToken = ScreenCover.currentToken()
        if (intent.getBooleanExtra(EXTRA_MANUAL, false)) {
            lockAfterPeek = false
            view.face = Prefs(this).face
        }
        if (intent.getBooleanExtra(EXTRA_PEEK, false)) peek("new-intent")
    }

    /** Show the clock now; in tap mode (or a brief visit) it goes dark again after a few seconds. */
    private fun peek(reason: String) {
        awake = true
        applyBlank(reason)
        schedule()
    }

    private fun schedule() {
        handler.removeCallbacks(sleep)
        if (tapMode || brief) handler.postDelayed(sleep, peekMs)
    }

    private fun applyBlank(reason: String) {
        val blank = near || !awake
        if (!blank && view.blank) {
            val prefs = Prefs(this)
            view.face = if (intent.getBooleanExtra(EXTRA_MANUAL, false)) prefs.face else prefs.wakeFace()
        }
        view.blank = blank
        view.keepScreenOn = !allowSleep || !view.blank
        view.trace?.state(reason)
        updateMotion()
    }

    private fun hideBars() {
        WindowCompat.getInsetsController(window, window.decorView).let {
            it.hide(WindowInsetsCompat.Type.systemBars())
            it.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun onResume() {
        super.onResume()
        // A biometric unlock can complete between the service check and activity creation.
        if (systemWakeStart != null && !getSystemService(KeyguardManager::class.java).isKeyguardLocked) {
            view.trace?.event("system wake cancelled after unlock")
            ScreenCover.uncoverNow(coverToken)
            finish()
            return
        }
        showing = true
        val sm = sensors ?: return
        sm.getDefaultSensor(Sensor.TYPE_PROXIMITY)?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
        listening = true
        updateMotion()
    }

    private fun updateMotion() {
        val sm = sensors ?: return
        if (!listening || mode != DisplayMode.TapOrRaise || awake || near) {
            motion?.let {
                if (it.reportingMode == Sensor.REPORTING_MODE_ONE_SHOT) sm.cancelTriggerSensor(pickup, it)
                else sm.unregisterListener(this, it)
            }
            motion = null
            haveGravity = false
            rest = null
            return
        }
        if (motion != null) return
        // Some devices expose a dedicated one-shot pickup sensor to apps.
        val trigger = sm.getSensorList(Sensor.TYPE_ALL).firstOrNull {
            it.stringType == "android.sensor.pick_up_gesture" && it.reportingMode == Sensor.REPORTING_MODE_ONE_SHOT
        }
        if (trigger != null && runCatching { sm.requestTriggerSensor(pickup, trigger) }.getOrDefault(false)) {
            motion = trigger
            view.trace?.event("sensor=pickup")
        } else {
            motion = sm.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            motion?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
            view.trace?.event("motionSensorType=${motion?.type}")
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // The display is now in front of the lock screen, so the black cover can go.
        if (hasFocus) {
            SleepActivity.dismiss()
            val start = systemWakeStart
            if (start == null) ScreenCover.uncover(coverToken)
            else {
                view.trace?.event("system wake focusMs=${SystemClock.elapsedRealtime() - start}")
                systemWakeStart = null
                // Wait for the clock window to draw before removing the temporary cover.
                if (Build.VERSION.SDK_INT >= 29 && view.isHardwareAccelerated) {
                    val token = coverToken
                    view.viewTreeObserver.registerFrameCommitCallback { ScreenCover.uncoverNow(token) }
                    view.invalidate()
                } else ScreenCover.uncover(coverToken)
            }
        }
    }

    override fun onPause() {
        listening = false
        updateMotion()
        sensors?.unregisterListener(this)
        super.onPause()
    }

    override fun onStop() {
        view.trace?.sample("stop")
        super.onStop()
        // Leaving the display (unlock, notification tap, screen off) ends it; it comes back next screen-off.
        lastHidden = System.currentTimeMillis()
        if (!isChangingConfigurations) finish()
    }

    override fun onDestroy() {
        handler.removeCallbacks(sleep)
        ScreenCover.uncover(coverToken)
        showing = false
        lastHidden = System.currentTimeMillis()
        if (current?.get() === this) current = null
        super.onDestroy()
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_PROXIMITY -> {
                val covered = event.values[0] < event.sensor.maximumRange
                if (near == covered) return
                near = covered
                applyBlank(if (near) "covered" else "uncovered")
            }
            else -> if (event.sensor == motion) onGravity(event.values)
        }
    }

    /** Wakes the display when the phone tilts well away from where it lay when it went dark. */
    private fun onGravity(v: FloatArray) {
        view.trace?.let { it.motionEvents++ }
        if (!haveGravity) { v.copyInto(gravity, 0, 0, 3); haveGravity = true }
        else for (i in 0..2) gravity[i] += (v[i] - gravity[i]) * 0.5f
        val len = sqrt(gravity[0] * gravity[0] + gravity[1] * gravity[1] + gravity[2] * gravity[2])
        if (len < 1f) return
        val g = FloatArray(3) { gravity[it] / len }
        if (awake) return
        val base = rest ?: run { rest = g; return }
        val dot = (g[0] * base[0] + g[1] * base[1] + g[2] * base[2]).coerceIn(-1f, 1f)
        if (!near && Math.toDegrees(acos(dot).toDouble()) > RAISE_DEGREES) peek("raise")
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    companion object {
        private const val EXTRA_WAKE_TIME = "wakeTime"
        private const val EXTRA_SOURCE = "wakeSource"
        private const val EXTRA_MANUAL = "manual"
        private const val EXTRA_PEEK = "peek"
        private const val EXTRA_BRIEF = "brief"
        private const val PEEK_MS = 10_000L
        private const val RAISE_DEGREES = 35.0

        @Volatile var showing = false
        /** When the display last went away; a screen-off right after means "really off". */
        @Volatile var lastHidden = 0L
        private var current: WeakReference<AodActivity>? = null
        private val cooldown = NotificationCooldown()

        /** Request the lowest rate at native resolution. The system can override this vote. */
        fun preferLowestRefreshRate(window: Window, clock: AodView) {
            @Suppress("DEPRECATION")
            val display = window.windowManager.defaultDisplay ?: return
            val cur = display.mode
            val modes = display.supportedModes.filter {
                it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight
            }
            val slowest = modes.minByOrNull { it.refreshRate } ?: return
            window.attributes = window.attributes.apply {
                if (Build.VERSION.SDK_INT >= 30) {
                    preferredDisplayModeId = 0
                    preferredRefreshRate = slowest.refreshRate
                } else preferredDisplayModeId = slowest.modeId
            }
            if (Build.VERSION.SDK_INT >= 35) {
                clock.requestedFrameRate = android.view.View.REQUESTED_FRAME_RATE_CATEGORY_LOW
            }
            if (Prefs(clock.context).batteryLogging) {
                BatteryLog.record(clock.context, "requestedHz=${slowest.refreshRate} availableHz=${modes.map { it.refreshRate }}")
            }
        }

        internal fun dismissSmartOnUnlock() {
            val clock = current?.get() ?: return
            if (clock.mode != DisplayMode.Smart || clock.intent.getBooleanExtra(EXTRA_MANUAL, false)) return
            clock.handler.removeCallbacks(clock.sleep)
            clock.view.trace?.event("dismissed on unlock")
            clock.finish()
        }

        internal fun launchSmart(c: Context, reason: WakeReason, started: Long) {
            c.startActivity(Intent(c, AodActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                .putExtra(EXTRA_SOURCE, reason.name)
                .putExtra(EXTRA_WAKE_TIME, started)
                .putExtra(EXTRA_PEEK, true))
        }

        /** Opens the display with the clock lit, even in tap mode. */
        fun showNow(c: Context) {
            c.startActivity(Intent(c, AodActivity::class.java).putExtra(EXTRA_MANUAL, true).putExtra(EXTRA_PEEK, true))
        }

        /** A new notification arrived: light the display if it is dark, when that is turned on. */
        fun onNewNotification(c: Context) {
            val prefs = Prefs(c)
            if (!prefs.autoStart || !prefs.wakeOnNotification) return
            val open = current?.get()
            val active = open != null && showing && !open.isFinishing
            if (!active && c.getSystemService(PowerManager::class.java).isInteractive) return
            if (!AodTriggerService.shouldShow(c)) return
            if (!cooldown.accept(SystemClock.elapsedRealtime(), prefs.wakeCooldown)) {
                if (prefs.batteryLogging) BatteryLog.record(c, "notification wake suppressed by cooldown")
                return
            }
            if (active) {
                open.peek("notification")
                return
            }
            if (prefs.displayMode == DisplayMode.Smart && SmartWake.notifyIfRunning()) return
            ScreenCover.coverThen {
                c.startActivity(Intent(c, AodActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                    .putExtra(EXTRA_PEEK, true).putExtra(EXTRA_BRIEF, true))
            }
        }
    }
}
