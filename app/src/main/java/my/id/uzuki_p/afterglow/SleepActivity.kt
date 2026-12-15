package my.id.uzuki_p.afterglow

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.View
import java.lang.ref.WeakReference

/** A static black window, without a wake request, sensors or a running clock. */
class SleepActivity : Activity() {
    private val interactive get() = getSystemService(PowerManager::class.java).isInteractive

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        if (intent.getLongExtra("generation", -1) != generation || !requested || interactive ||
            !getSystemService(KeyguardManager::class.java).isKeyguardLocked ||
            !AodTriggerService.shouldShow(this)) {
            finish()
            return
        }
        current = WeakReference(this)
        val black = View(this)
        black.setBackgroundColor(android.graphics.Color.BLACK)
        setContentView(black)
        if (Prefs(this).batteryLogging) {
            BatteryLog.record(this, "preload created")
            if (Build.VERSION.SDK_INT >= 29) {
                black.viewTreeObserver.registerFrameCommitCallback {
                    BatteryLog.record(this, "preload frame interactive=$interactive")
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (!isFinishing && interactive) waking()
    }

    override fun onDestroy() {
        if (current?.get() === this) current = null
        super.onDestroy()
    }

    companion object {
        private var current: WeakReference<SleepActivity>? = null
        private var generation = 0L
        private var requested = false
        private val main = Handler(Looper.getMainLooper())
        private val timeout = Runnable { dismiss() }

        fun prepare(context: Context) {
            if (requested) return
            requested = true
            generation++
            try {
                context.startActivity(Intent(context, SleepActivity::class.java)
                    .putExtra("generation", generation)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
            } catch (e: SecurityException) {
                dismiss()
                if (Prefs(context).batteryLogging) BatteryLog.record(context, "preload denied")
            }
        }

        // Bound the wait even if Android suppresses the clock launch.
        fun waking() {
            if (!requested) return
            requested = false
            main.postDelayed(timeout, 1200L)
        }

        fun dismiss() {
            requested = false
            main.removeCallbacks(timeout)
            current?.get()?.finish()
            current = null
        }
    }
}
