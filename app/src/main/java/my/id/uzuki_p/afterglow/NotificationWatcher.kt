package my.id.uzuki_p.afterglow

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Collects what the display shows of waiting notifications: one small icon per app, and
 * the newest few notifications as the lock screen would show them. Also lights the
 * display when a new notification arrives while it is dark.
 */
class NotificationWatcher : NotificationListenerService() {

    /** One notification line on the display. Text is already redacted when it should be. */
    data class Item(val key: String, val icon: Drawable, val title: String, val text: String)

    data class Snapshot(val icons: List<Drawable> = emptyList(), val items: List<Item> = emptyList())

    private var known = HashSet<String>()
    private val handler = Handler(Looper.getMainLooper())
    private var rebuildPending = false
    private val rebuild = Runnable { rebuildPending = false; refresh() }

    override fun onListenerConnected() {
        known = active().mapTo(HashSet()) { it.key }
        Store.requestRefresh = ::refresh
        refresh()
    }
    override fun onListenerDisconnected() { Store.requestRefresh = null; handler.removeCallbacks(rebuild); rebuildPending = false; Store.publish(Snapshot()) }
    override fun onDestroy() { Store.requestRefresh = null; handler.removeCallbacks(rebuild); super.onDestroy() }
    override fun onNotificationRemoved(sbn: StatusBarNotification?) { sbn?.let { known -= it.key }; refreshSoon() }

    /**
     * Progress bars, timers and media notifications repost many times a second. Rebuilding the
     * snapshot loads every app's icon and redraws the display, so rebuild at most once per delay.
     */
    private fun refreshSoon() {
        if (rebuildPending || !Store.hasListeners) return
        rebuildPending = true
        handler.postDelayed(rebuild, REFRESH_DELAY_MS)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?, rankingMap: RankingMap?) {
        val isNew = sbn != null && known.add(sbn.key)
        refreshSoon()
        if (sbn == null || !isNew) return
        val r = Ranking()
        val ranked = rankingMap?.getRanking(sbn.key, r) == true
        if (shows(sbn) && (!ranked || (!r.isAmbient && r.matchesInterruptionFilter() && visibility(sbn, r) != Notification.VISIBILITY_SECRET))) {
            AodActivity.onNewNotification(this)
        }
    }

    private fun active(): Array<StatusBarNotification> =
        try { activeNotifications ?: emptyArray() } catch (_: Exception) { emptyArray() }

    /** Notifications worth showing at all: other apps', dismissible, not a group header. */
    private fun shows(sbn: StatusBarNotification): Boolean =
        sbn.packageName != packageName && sbn.isClearable &&
            sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0

    private fun visibility(sbn: StatusBarNotification, r: Ranking): Int =
        (if (Build.VERSION.SDK_INT >= 31) r.lockscreenVisibilityOverride else Ranking.VISIBILITY_NO_OVERRIDE)
            .takeIf { it != Ranking.VISIBILITY_NO_OVERRIDE } ?: sbn.notification.visibility

    private fun refresh() {
        if (!Store.hasListeners) return
        val list = active().sortedByDescending { it.postTime }
        known = list.mapTo(HashSet()) { it.key }
        val ranking = currentRanking
        val lockShows = secure("lock_screen_show_notifications", 1) != 0
        val allowPrivate = secure("lock_screen_allow_private_notifications", 1) != 0

        val icons = LinkedHashMap<String, Drawable>()
        val items = ArrayList<Item>()
        for (sbn in list) {
            val n = sbn.notification
            val alone = n.flags and Notification.FLAG_GROUP_SUMMARY != 0 && list.none { it !== sbn && it.groupKey == sbn.groupKey }
            if (!shows(sbn) && !(alone && sbn.packageName != packageName && sbn.isClearable)) continue
            val icon = try { n.smallIcon?.loadDrawable(createPackageContext(sbn.packageName, 0)) } catch (_: Exception) { null } ?: continue
            icons.putIfAbsent(sbn.packageName, icon)

            if (!lockShows || items.size >= MAX_ITEMS) continue
            val r = Ranking()
            val ranked = ranking?.getRanking(sbn.key, r) == true
            if (ranked && (r.isAmbient || !r.matchesInterruptionFilter())) continue
            val vis = if (ranked) visibility(sbn, r) else n.visibility
            if (vis == Notification.VISIBILITY_SECRET) continue
            val redact = vis == Notification.VISIBILITY_PRIVATE && !allowPrivate
            val app = appLabel(sbn.packageName)
            val shown = if (redact) n.publicVersion else n
            val title = shown?.let(::titleOf)?.takeIf { it.isNotBlank() } ?: app ?: continue
            val text = if (redact && shown == null) "Contents hidden" else shown?.let(::textOf).orEmpty()
            items += Item(sbn.key, icon, title, text)
        }
        Store.publish(Snapshot(icons.values.toList(), items))
    }

    private fun titleOf(n: Notification): String =
        n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()

    private fun textOf(n: Notification): String {
        val e = n.extras
        val messages = e.getParcelableArray(Notification.EXTRA_MESSAGES)
        val last = (messages?.lastOrNull() as? android.os.Bundle)?.getCharSequence("text")
        return (last ?: e.getCharSequence(Notification.EXTRA_TEXT) ?: e.getCharSequence(Notification.EXTRA_BIG_TEXT))
            ?.toString()?.replace('\n', ' ')?.trim().orEmpty()
    }

    private fun appLabel(pkg: String): String? = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (_: Exception) { null }

    /** Lock screen privacy settings; some builds refuse to share them, so assume the defaults. */
    private fun secure(key: String, default: Int): Int =
        try { Settings.Secure.getInt(contentResolver, key, default) } catch (_: Exception) { default }

    object Store {
        private val listeners = mutableSetOf<(Snapshot) -> Unit>()
        var requestRefresh: (() -> Unit)? = null
        val hasListeners get() = synchronized(listeners) { listeners.isNotEmpty() }
        @Volatile var current = Snapshot(); private set

        fun publish(s: Snapshot) {
            current = s
            synchronized(listeners) { listeners.toList() }.forEach { it(s) }
        }
        fun listen(l: (Snapshot) -> Unit) {
            val first = synchronized(listeners) { listeners.add(l) && listeners.size == 1 }
            if (first) requestRefresh?.invoke() else l(current)
        }
        fun unlisten(l: (Snapshot) -> Unit) {
            synchronized(listeners) {
                if (listeners.remove(l) && listeners.isEmpty()) current = Snapshot()
            }
        }
    }

    companion object {
        private const val MAX_ITEMS = 3
        private const val REFRESH_DELAY_MS = 750L

        fun isGranted(ctx: Context): Boolean {
            val flat = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners") ?: return false
            val me = ComponentName(ctx, NotificationWatcher::class.java).flattenToString()
            return flat.split(":").any { it == me }
        }
    }
}
