package my.id.uzuki_p.afterglow

import android.app.KeyguardManager
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.TriggerEvent
import android.hardware.TriggerEventListener
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock

/** Owned by the screen-off service. Only one-shot wake sensors remain armed during sleep. */
internal class SmartWake(private val ctx: Context) {
    private val prefs = Prefs(ctx)
    private val power = ctx.getSystemService(PowerManager::class.java)
    private val keyguard = ctx.getSystemService(KeyguardManager::class.java)
    private val sensors = ctx.getSystemService(SensorManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val proximity = sensors.getDefaultSensor(Sensor.TYPE_PROXIMITY)
    private var armed: Sensor? = null
    private var pending: WakeReason? = null
    private var generation = 0
    private var wakeHandled = false
    private var wakeStarted = 0L
    private var lastLaunch = -5000L
    private val enabled get() = prefs.autoStart && prefs.displayMode == DisplayMode.Smart

    private fun log(message: String) {
        if (prefs.batteryLogging) BatteryLog.record(ctx, "smart $message")
    }

    private val trigger = object : TriggerEventListener() {
        override fun onTrigger(event: TriggerEvent) {
            if (armed != event.sensor) return
            armed = null
            log("trigger=${event.sensor.stringType}")
            request(WakeReason.Gesture)
            arm()
        }
    }

    private fun arm() {
        if (!enabled || armed != null || power.isInteractive) return
        for (sensor in candidates(sensors)) {
            if (runCatching { sensors.requestTriggerSensor(trigger, sensor) }.getOrDefault(false)) {
                armed = sensor
                log("armed=${sensor.stringType}")
                return
            }
            log("registration denied=${sensor.stringType}")
        }
        log("no usable wake gesture")
    }

    private fun disarm() {
        armed?.let { sensors.cancelTriggerSensor(trigger, it) }
        armed = null
    }

    fun sync() {
        if (!enabled) {
            close()
            return
        }
        active = this
        if (!prefs.preload || !prefs.systemWake || ScreenCover.isEnabled(ctx)) SleepActivity.dismiss()
        log(report(ctx))
        arm()
        if (!prefs.systemWake) ScreenCover.discardPrepared()
        else if (!power.isInteractive && pending == null && !AodActivity.showing) prepareSleep()
    }

    private fun prepareSleep() {
        if (!enabled || !prefs.systemWake || power.isInteractive || !keyguard.isKeyguardLocked ||
            ScreenCover.isPrepared() || !AodTriggerService.shouldShow(ctx)) return
        if (prefs.preload && !ScreenCover.isEnabled(ctx)) {
            log("request sleep activity")
            SleepActivity.prepare(ctx)
            return
        }
        val attached = ScreenCover.prepareSleep()
        log("sleep cover attached=$attached")
    }

    fun screenOff(skip: Boolean) {
        SleepActivity.dismiss()
        wakeHandled = false
        cancelPending()
        arm()
        if (skip || !prefs.peekOnLock) {
            log("stay asleep skip=$skip peekOnLock=${prefs.peekOnLock}")
            prepareSleep()
        } else request(WakeReason.ScreenOff)
    }

    // OriginOS can report an interactive display before ACTION_SCREEN_ON.
    fun displayOn() {
        if (!power.isInteractive) return
        ScreenCover.guardPrepared()
        if (wakeHandled || !enabled || !prefs.systemWake || pending != null) return
        if (!keyguard.isKeyguardLocked) {
            ScreenCover.discardPrepared()
            return
        }
        screenOn("display")
    }

    fun screenOn(source: String = "broadcast") {
        SleepActivity.waking()
        ScreenCover.guardPrepared()
        try {
            if (wakeHandled) return
            disarm()
            if (!enabled || pending == WakeReason.Gesture) return
            if (pending != null) cancelPending()
            if (!prefs.systemWake || AodActivity.showing || SystemClock.elapsedRealtime() - lastLaunch < 2000) return
            wakeStarted = SystemClock.elapsedRealtime()
            request(WakeReason.SystemWake, source)
        } finally {
            // A successful wake has already transferred ownership to the clock.
            ScreenCover.discardPrepared()
        }
    }

    fun unlocked() {
        SleepActivity.dismiss()
        wakeHandled = true
        cancelPending()
        ScreenCover.uncoverNow()
    }

    private fun eligible(reason: WakeReason) = enabled &&
        canStartPeek(reason, power.isInteractive, keyguard.isKeyguardLocked, AodActivity.showing, prefs.systemWake) &&
        AodTriggerService.shouldShow(ctx)

    private val pocket = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val covered = event.values[0] < event.sensor.maximumRange
            finishCheck(covered)
        }
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }
    private val expired = Runnable {
        log("proximity timeout")
        finishCheck(false)
    }

    private fun request(reason: WakeReason, source: String = "") {
        if (pending != null || !eligible(reason)) {
            log("skipped=$reason pending=$pending interactive=${power.isInteractive} locked=${keyguard.isKeyguardLocked}")
            return
        }
        pending = reason
        if (reason == WakeReason.SystemWake) {
            wakeHandled = true
            val checked = SystemClock.elapsedRealtime()
            val reused = ScreenCover.isPrepared()
            val covered = ScreenCover.coverSystemWake()
            log("system wake cover=$covered reused=$reused source=$source checksMs=${checked - wakeStarted} elapsedMs=${SystemClock.elapsedRealtime() - wakeStarted}")
        }
        if (proximity != null && sensors.registerListener(pocket, proximity, SensorManager.SENSOR_DELAY_NORMAL)) {
            main.postDelayed(expired, 350L)
        } else finishCheck(false)
    }

    private fun finishCheck(covered: Boolean) {
        val reason = pending ?: return
        main.removeCallbacks(expired)
        sensors.unregisterListener(pocket)
        if (covered || !eligible(reason)) {
            if (reason == WakeReason.SystemWake) SleepActivity.dismiss()
            if (reason == WakeReason.SystemWake) ScreenCover.uncoverNow()
            log("skipped=$reason covered=$covered")
            pending = null
            return
        }
        val ticket = generation
        fun launch() {
            if (generation != ticket) return
            pending = null
            if (!eligible(reason)) {
                ScreenCover.uncoverNow()
                log("cancelled=$reason")
                return
            }
            lastLaunch = SystemClock.elapsedRealtime()
            val start = if (reason == WakeReason.SystemWake) wakeStarted else lastLaunch
            log("launch=$reason waitMs=${lastLaunch - start}")
            AodActivity.launchSmart(ctx, reason, start)
        }
        if (power.isInteractive) launch() else ScreenCover.coverThen { launch() }
    }

    private fun cancelPending() {
        if (pending == WakeReason.SystemWake) ScreenCover.uncoverNow()
        generation++
        main.removeCallbacksAndMessages(null)
        sensors.unregisterListener(pocket)
        pending = null
    }

    fun close() {
        SleepActivity.dismiss()
        ScreenCover.discardPrepared()
        cancelPending()
        disarm()
        if (active === this) active = null
    }

    companion object {
        private var active: SmartWake? = null

        fun notifyIfRunning(): Boolean {
            val controller = active ?: return false
            controller.request(WakeReason.Notification)
            return true
        }

        private val gestures = listOf("android.sensor.pick_up_gesture", "android.sensor.glance_gesture",
            "android.sensor.wake_gesture")

        private fun candidates(sm: SensorManager) = sm.getSensorList(Sensor.TYPE_ALL)
            .filter { it.isWakeUpSensor && it.reportingMode == Sensor.REPORTING_MODE_ONE_SHOT && it.stringType in gestures }
            .sortedBy { gestures.indexOf(it.stringType) }

        fun capability(ctx: Context): String {
            val sm = ctx.getSystemService(SensorManager::class.java)
            val available = candidates(sm)
            val gesture = when {
                available.isEmpty() -> "No wake sensor exposed. Try system wake gestures below."
                else -> "Wake sensors found: " + available.joinToString { it.stringType.substringAfterLast('.').replace('_', ' ') } + "."
            }
            return gesture + if (sm.getDefaultSensor(Sensor.TYPE_PROXIMITY) != null)
                " Pocket detection available." else " No proximity sensor."
        }

        fun report(ctx: Context): String {
            val sm = ctx.getSystemService(SensorManager::class.java)
            val prefs = Prefs(ctx)
            val types = sm.getSensorList(Sensor.TYPE_ALL).filter {
                it.isWakeUpSensor && it.reportingMode == Sensor.REPORTING_MODE_ONE_SHOT
            }.map { it.stringType }.distinct()
            return "device=${Build.MANUFACTURER} ${Build.MODEL} build=${Build.DISPLAY} wakeSensors=$types " +
                "proximity=${sm.getDefaultSensor(Sensor.TYPE_PROXIMITY) != null} smartSeconds=${prefs.smartSeconds} " +
                "peekOnLock=${prefs.peekOnLock} preload=${prefs.preload} systemWake=${prefs.systemWake} smartLock=${prefs.smartLock} accessibility=${ScreenCover.isEnabled(ctx)}"
        }
    }
}
