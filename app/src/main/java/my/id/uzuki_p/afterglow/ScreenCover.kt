package my.id.uzuki_p.afterglow

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent

/**
 * Optional accessibility service that hides the lock screen flash.
 *
 * When the display opens from a dark screen, Android turns the screen on and draws its lock
 * screen for a moment before the display covers it. Only an accessibility overlay can sit above
 * the lock screen, so this puts up a plain black window while the screen is still off, opens the
 * display under it, and takes the black window away once the display has drawn.
 */
class ScreenCover : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private var owner: Any? = null
    private var cover: View? = null
    private var prepared = false
    private val drop = Runnable { remove() }

    override fun onServiceConnected() { instance = this }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        remove()
        if (instance === this) instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        remove()
        if (instance === this) instance = null
        super.onDestroy()
    }

    private fun show(then: (() -> Unit)?, sleeping: Boolean = false): Boolean {
        val start = SystemClock.elapsedRealtime()
        handler.removeCallbacks(drop)
        val v = cover ?: object : View(this@ScreenCover) {
            init { setBackgroundColor(Color.BLACK) }

            // Independent fallback if the trigger service misses a wake broadcast.
            override fun onScreenStateChanged(screenState: Int) {
                super.onScreenStateChanged(screenState)
                if (screenState == SCREEN_STATE_ON && getSystemService(PowerManager::class.java).isInteractive) {
                    guardPrepared()
                }
            }
        }.also { v ->
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.OPAQUE,
            ).apply {
                windowAnimations = 0
                if (Build.VERSION.SDK_INT >= 30) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                else if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            try { getSystemService(WindowManager::class.java).addView(v, lp) } catch (_: RuntimeException) { then?.invoke(); return false }
            cover = v
        }
        val token = Any()
        owner = token
        prepared = sleeping
        if (then == null) {
            // Leave the sleeping window static. Check for a wake during addView as well.
            if (!sleeping || getSystemService(PowerManager::class.java).isInteractive) {
                handler.postDelayed(drop, WAKE_TIMEOUT_MS)
            }
            if (Build.VERSION.SDK_INT >= 29 && Prefs(this).batteryLogging) {
                val label = if (sleeping) "sleep cover" else "cover"
                v.viewTreeObserver.registerFrameCommitCallback {
                    if (owner === token) BatteryLog.record(this, "smart $label commitMs=${SystemClock.elapsedRealtime() - start}")
                }
                v.invalidate()
            }
            return true
        }
        // Open the display only once the black window is really on screen, so it is there first.
        var started = false
        val go = Runnable { if (!started) { started = true; then() } }
        if (Build.VERSION.SDK_INT >= 29) v.viewTreeObserver.registerFrameCommitCallback { handler.post(go) }
        v.invalidate()
        handler.postDelayed(go, START_FALLBACK_MS)
        // Never leave the screen black if the display does not come up.
        handler.postDelayed(drop, SAFETY_MS)
        return true
    }

    private fun hide() {
        handler.removeCallbacks(drop)
        handler.postDelayed(drop, UNCOVER_DELAY_MS)
    }

    private fun remove() {
        handler.removeCallbacks(drop)
        val v = cover ?: return
        prepared = false
        cover = null
        owner = null
        try { getSystemService(WindowManager::class.java).removeViewImmediate(v) } catch (_: RuntimeException) {}
    }

    companion object {
        private const val WAKE_TIMEOUT_MS = 1200L
        private const val START_FALLBACK_MS = 120L
        private const val UNCOVER_DELAY_MS = 150L
        private const val SAFETY_MS = 4000L

        @Volatile private var instance: ScreenCover? = null

        /** Covers the screen in black when the service is on, then runs [then]. Without it, runs [then] right away. */
        fun coverThen(then: () -> Unit) {
            instance?.show(then) ?: then()
        }

        fun prepareSleep(): Boolean = instance?.show(null, sleeping = true) == true
        fun isPrepared(): Boolean = instance?.prepared == true
        fun discardPrepared() { instance?.takeIf { it.prepared }?.remove() }
        fun guardPrepared() {
            instance?.takeIf { it.prepared }?.let { it.handler.postDelayed(it.drop, WAKE_TIMEOUT_MS) }
        }

        fun coverSystemWake(): Boolean = instance?.show(null) == true
        fun uncoverNow() { instance?.remove() }

        // A delayed frame or onDestroy from a previous clock must leave a newer cover alone.
        fun currentToken(): Any? = instance?.owner
        fun uncoverNow(token: Any?) { instance?.takeIf { it.owner === token }?.remove() }
        fun uncover(token: Any?) { instance?.takeIf { it.owner === token }?.hide() }

        fun lockScreen(): Boolean {
            if (Build.VERSION.SDK_INT < 28) return false
            return instance?.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) == true
        }

        fun isEnabled(c: Context): Boolean {
            val me = ComponentName(c, ScreenCover::class.java).flattenToString()
            val list = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            return list.split(':').any { it.equals(me, ignoreCase = true) }
        }
    }
}
