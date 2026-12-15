package my.id.uzuki_p.afterglow

import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.view.Display
import android.os.PowerManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import java.io.File
import java.io.IOException
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit
import java.util.concurrent.Executors

/** Serialise writes, exports and deletion. No timer, wake lock or new sensor subscription. */
internal object BatteryLog {
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private const val LIMIT = 32 * 1024
    private fun current(ctx: Context) = File(ctx.noBackupFilesDir, "battery.log")
    private fun previous(ctx: Context) = File(ctx.noBackupFilesDir, "battery.old")

    fun record(ctx: Context, event: String) {
        val app = ctx.applicationContext
        val time = OffsetDateTime.now().truncatedTo(ChronoUnit.SECONDS)
        io.execute {
            try {
                val file = current(app)
                val line = "$time $event\n"
                if (file.length() + line.toByteArray().size > LIMIT) {
                    if (!file.renameTo(previous(app))) return@execute
                }
                file.appendText(line)
            } catch (_: IOException) {
                // Diagnostics must never interrupt the clock when storage is full.
            }
        }
    }

    fun toggle(ctx: Context, enabled: Boolean) {
        val prefs = Prefs(ctx)
        prefs.batteryLogging = enabled
        val bm = ctx.getSystemService(BatteryManager::class.java)
        val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val version = ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName
        record(ctx, "logging=$enabled version=$version api=${Build.VERSION.SDK_INT} battery=$level% managerCharging=${bm.isCharging}")
        if (enabled) record(ctx, SmartWake.report(ctx))
    }

    fun read(ctx: Context, destination: android.net.Uri? = null, deliver: (String?) -> Unit) {
        val app = ctx.applicationContext
        io.execute {
            val text = try {
                val report = listOf(previous(app), current(app)).filter { it.exists() }.joinToString("") { it.readText() }
                if (destination != null && report.isNotBlank()) {
                    val out = app.contentResolver.openOutputStream(destination) ?: throw IOException()
                    out.bufferedWriter().use { it.write(report) }
                }
                report
            } catch (_: IOException) {
                null
            } catch (_: SecurityException) {
                null
            }
            main.post { deliver(text) }
        }
    }

    fun clear(ctx: Context, done: (Boolean) -> Unit) {
        val app = ctx.applicationContext
        io.execute {
            val ok = listOf(previous(app), current(app)).all { !it.exists() || it.delete() }
            main.post { done(ok) }
        }
    }
}

/** Lifetime counters for a single display session. Only attached when logging is enabled. */
internal class DisplayTrace(private val view: AodView, source: String, prefs: Prefs) {
    private val start = SystemClock.elapsedRealtime()
    private val cpu = Process.getElapsedCpuTime()
    private var checkpoint = start
    private var blankSince: Long? = null
    private var blankMs = 0L
    private var lastBattery = "unknown"
    var frames = 0
    var motionEvents = 0
    var notificationUpdates = 0

    init {
        event("start source=$source mode=${prefs.displayMode} face=${prefs.face} glow=${prefs.glow} " +
            "sleep=${prefs.displayMode == DisplayMode.Smart || prefs.allowSleep} lock=${if (prefs.displayMode == DisplayMode.Smart) prefs.smartLock else prefs.lockAfterPeek} cooldown=${prefs.wakeCooldown} loop=${prefs.loopFaces} minute=${prefs.animateMinute}")
    }

    fun event(message: String) {
        if (Prefs(view.context).batteryLogging) BatteryLog.record(view.context, message)
    }

    fun state(reason: String) {
        val now = SystemClock.elapsedRealtime()
        if (view.blank && blankSince == null) blankSince = now
        if (!view.blank) {
            blankSince?.let { blankMs += now - it }
            blankSince = null
        }
        event("$reason blank=${view.blank} keepScreenOn=${view.keepScreenOn}")
    }

    fun battery(intent: Intent, level: Int, charging: Boolean) {
        val temp = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1)
        lastBattery = "$level% statusCharging=$charging plugged=$plugged" + if (temp == Int.MIN_VALUE) "" else " tempC=${temp / 10f}"
        sample("battery")
    }

    fun tick() {
        if (SystemClock.elapsedRealtime() - checkpoint >= 15 * 60_000L) sample("checkpoint")
    }

    fun sample(reason: String) {
        val now = SystemClock.elapsedRealtime()
        checkpoint = now
        val dark = blankMs + (blankSince?.let { now - it } ?: 0L)
        val display = displayStatus(view.context, view.display)
        event("$reason $lastBattery elapsedMs=${now-start} blankMs=$dark keepScreenOn=${view.keepScreenOn} " +
            "processCpuMs=${Process.getElapsedCpuTime()-cpu} draws=$frames motionEvents=$motionEvents " +
            "notificationUpdates=$notificationUpdates $display")
    }
}

private fun displayStatus(ctx: Context, display: Display?): String {
    val state = when (display?.state) {
        Display.STATE_OFF -> "OFF"
        Display.STATE_ON -> "ON"
        Display.STATE_DOZE -> "DOZE"
        Display.STATE_DOZE_SUSPEND -> "DOZE_SUSPEND"
        Display.STATE_VR -> "VR"
        Display.STATE_ON_SUSPEND -> "ON_SUSPEND"
        else -> "UNKNOWN"
    }
    val interactive = ctx.getSystemService(PowerManager::class.java).isInteractive
    return "displayState=$state interactive=$interactive displayHz=${display?.refreshRate} modeHz=${display?.mode?.refreshRate}"
}

/** The trigger service outlives the clock, so an OFF transition after onStop is still visible. */
internal class DisplayMonitor(private val ctx: Context, private val onWake: () -> Unit) : DisplayManager.DisplayListener {
    private val manager = ctx.getSystemService(DisplayManager::class.java)
    private var previous: String? = null
    private var state = Display.STATE_UNKNOWN

    fun start() {
        manager.registerDisplayListener(this, Handler(Looper.getMainLooper()))
        onDisplayChanged(Display.DEFAULT_DISPLAY)
    }

    fun stop() = manager.unregisterDisplayListener(this)

    override fun onDisplayChanged(displayId: Int) {
        if (displayId != Display.DEFAULT_DISPLAY) return
        val display = manager.getDisplay(displayId)
        val before = state
        state = display?.state ?: Display.STATE_UNKNOWN
        if (state == Display.STATE_ON) {
            when (before) {
                Display.STATE_OFF, Display.STATE_DOZE, Display.STATE_DOZE_SUSPEND, Display.STATE_ON_SUSPEND -> onWake()
            }
        }
        if (!Prefs(ctx).batteryLogging) return
        val status = displayStatus(ctx, display)
        if (previous == status) return
        previous = status
        BatteryLog.record(ctx, "display $status")
    }

    override fun onDisplayAdded(displayId: Int) = onDisplayChanged(displayId)
    override fun onDisplayRemoved(displayId: Int) = onDisplayChanged(displayId)
}
