package my.id.uzuki_p.afterglow

internal fun inQuietHours(minute: Int, start: Int, end: Int): Boolean =
    if (start < end) minute in start until end else minute >= start || minute < end

internal fun powerAllowsDisplay(charging: Boolean, chargingOnly: Boolean, level: Int, floor: Int) =
    charging || (!chargingOnly && level !in 0 until floor)

/** A rejected wake never extends the cooldown. All calls run on the main thread. */
internal class NotificationCooldown {
    private var nextWake = 0L

    fun accept(now: Long, enabled: Boolean): Boolean {
        if (enabled && now < nextWake) return false
        nextWake = if (enabled) now + 60_000L else 0L
        return true
    }
}

internal val smartDurations = listOf(5, 10, 15, 30, 60)

internal enum class WakeReason { ScreenOff, Gesture, SystemWake, Notification }

internal fun canStartPeek(
    reason: WakeReason, interactive: Boolean, locked: Boolean, showing: Boolean, systemWake: Boolean,
): Boolean {
    if (showing) return false
    return when (reason) {
        WakeReason.SystemWake -> systemWake && interactive && locked
        WakeReason.Gesture -> !interactive || locked
        WakeReason.ScreenOff, WakeReason.Notification -> !interactive
    }
}
