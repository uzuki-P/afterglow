package my.id.uzuki_p.afterglow

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import java.time.LocalTime

/**
 * Watches for the screen turning off and brings up the display. If the display was
 * on screen when the screen went off, the power button was pressed on purpose, so it stays dark.
 */
class AodTriggerService : Service() {

    private val smart by lazy { SmartWake(this) }
    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.action == Intent.ACTION_USER_PRESENT) {
                smart.unlocked()
                AodActivity.dismissSmartOnUnlock()
                return
            }
            if (i.action == Intent.ACTION_SCREEN_ON) {
                smart.screenOn()
                return
            }
            if (i.action != Intent.ACTION_SCREEN_OFF) return
            val sinceHidden = System.currentTimeMillis() - AodActivity.lastHidden
            val skip = AodActivity.showing || sinceHidden < 2000
            if (Prefs(c).displayMode == DisplayMode.Smart) {
                smart.screenOff(skip)
                return
            }
            if (skip) return
            if (!shouldShow(c)) return
            ScreenCover.coverThen {
                c.startActivity(Intent(c, AodActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Always-on display", NotificationManager.IMPORTANCE_MIN).apply {
            description = "Keeps Afterglow ready for when the screen turns off"
            setShowBadge(false)
        })
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_aod)
            .setContentTitle("Afterglow is ready")
            .setContentText("Shows the clock when the screen turns off")
            .setContentIntent(open)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(1, n)
        registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF).apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        })
    }

    private var monitor: DisplayMonitor? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val prefs = Prefs(this)
        if (!prefs.batteryLogging && !(prefs.displayMode == DisplayMode.Smart && prefs.systemWake)) {
            monitor?.stop()
            monitor = null
        } else if (monitor == null) {
            monitor = DisplayMonitor(this, smart::displayOn).also { it.start() }
        }
        smart.sync()
        return START_STICKY
    }

    override fun onDestroy() {
        smart.close()
        monitor?.stop()
        unregisterReceiver(screenOff)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL = "aod"

        fun shouldShow(c: Context): Boolean {
            val prefs = Prefs(c)
            if (!Settings.canDrawOverlays(c)) return false
            val audio = c.getSystemService(AudioManager::class.java)
            val mode = audio.mode
            if (mode == AudioManager.MODE_RINGTONE || mode == AudioManager.MODE_IN_CALL ||
                mode == AudioManager.MODE_IN_COMMUNICATION) return false
            return allowedNow(c, prefs)
        }

        fun allowedNow(c: Context, prefs: Prefs): Boolean {
            val now = LocalTime.now()
            if (prefs.quietHours && inQuietHours(now.hour * 60 + now.minute, prefs.quietStart, prefs.quietEnd)) return false
            val bm = c.getSystemService(BatteryManager::class.java)
            val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            return powerAllowsDisplay(bm.isCharging, prefs.onlyWhileCharging, level, prefs.batteryFloor)
        }

        fun sync(c: Context) {
            val i = Intent(c, AodTriggerService::class.java)
            if (Prefs(c).autoStart && Settings.canDrawOverlays(c)) c.startForegroundService(i) else c.stopService(i)
        }
    }
}
