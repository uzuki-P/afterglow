package my.id.uzuki_p.afterglow

import android.content.Context
import android.content.SharedPreferences
import my.id.uzuki_p.afterglow.faces.Face

/** Accents are warm-to-cool night lights; sodium is easiest on dark-adapted eyes. */
enum class Accent(val label: String, val color: Int) {
    Sodium("Sodium", 0xFFFFB04A.toInt()),
    Quartz("Quartz", 0xFFF0A6C4.toInt()),
    Lichen("Lichen", 0xFFB5D48A.toInt()),
    Glacier("Glacier", 0xFF8FC3FF.toInt()),
    Bone("Bone", 0xFFE8E2D4.toInt()),
}

enum class DisplayMode(val label: String) {
    Always("Always"),
    TapOnly("Tap"),
    TapOrRaise("Tap or raise"),
    Smart("Smart");

    companion object {
        fun fromStored(value: String?) = when (value) {
            "Tap" -> TapOrRaise // Legacy combined mode.
            else -> entries.firstOrNull { it.name == value } ?: Always
        }
    }
}

enum class NotificationStyle(val label: String) {
    Off("Off"),
    Icons("Icons"),
    Details("Details"),
}

class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("afterglow", Context.MODE_PRIVATE)

    var batteryLogging: Boolean
        get() = sp.getBoolean("batteryLogging", false)
        set(v) = sp.edit().putBoolean("batteryLogging", v).apply()

    var savedFaces: Set<Face>
        get() {
            val names = sp.getStringSet("savedFaces", emptySet()).orEmpty()
            return Face.entries.filterTo(mutableSetOf()) { it.name in names }
        }
        set(value) = sp.edit().putStringSet("savedFaces", value.map { it.name }.toSet()).apply()

    var shuffleSaved: Boolean
        get() = sp.getBoolean("shuffleSaved", false)
        set(value) = sp.edit().putBoolean("shuffleSaved", value).apply()

    fun wakeFace(): Face {
        if (!shuffleSaved) return face
        val pool = savedFaces
        if (pool.isEmpty()) return face
        val last = sp.getString("lastShuffle", null)
        val next = pool.filter { it.name != last }.randomOrNull() ?: pool.first()
        sp.edit().putString("lastShuffle", next.name).apply()
        return next
    }

    var face: Face
        get() = Face.entries.firstOrNull { it.name == sp.getString("face", null) } ?: Face.Fireflies
        set(v) = sp.edit().putString("face", v.name).apply()

    var accent: Accent
        get() = Accent.entries.firstOrNull { it.name == sp.getString("accent", null) } ?: Accent.Sodium
        set(v) = sp.edit().putString("accent", v.name).apply()

    /** Show the display automatically whenever the screen turns off. */
    var autoStart: Boolean
        get() = sp.getBoolean("autoStart", false)
        set(v) = sp.edit().putBoolean("autoStart", v).apply()

    var onlyWhileCharging: Boolean
        get() = sp.getBoolean("onlyCharging", false)
        set(v) = sp.edit().putBoolean("onlyCharging", v).apply()

    /** What the display shows of waiting notifications. Older installs stored a plain on/off. */
    var notifications: NotificationStyle
        get() = NotificationStyle.entries.firstOrNull { it.name == sp.getString("notifications", null) }
            ?: if (sp.getBoolean("showNotifications", true)) NotificationStyle.Icons else NotificationStyle.Off
        set(v) = sp.edit().putString("notifications", v.name).apply()

    /** Always lit, or dark until the screen is tapped or the phone is raised. */
    var displayMode: DisplayMode
        get() = DisplayMode.fromStored(sp.getString("displayMode", null))
        set(v) = sp.edit().putString("displayMode", v.name).apply()

    var smartSeconds: Int
        get() = sp.getInt("smartSeconds", 10).takeIf { it in smartDurations } ?: 10
        set(v) = sp.edit().putInt("smartSeconds", v).apply()

    var smartLock: Boolean
        get() = sp.getBoolean("smartLock", false)
        set(v) = sp.edit().putBoolean("smartLock", v).apply()

    var peekOnLock: Boolean
        get() = sp.getBoolean("peekOnLock", true)
        set(v) = sp.edit().putBoolean("peekOnLock", v).apply()

    var preload: Boolean
        get() = sp.getBoolean("preload", false)
        set(v) = sp.edit().putBoolean("preload", v).apply()

    var systemWake: Boolean
        get() = sp.getBoolean("systemWake", false)
        set(v) = sp.edit().putBoolean("systemWake", v).apply()

    var lockAfterPeek: Boolean
        get() = sp.getBoolean("lockAfterPeek", false)
        set(v) = sp.edit().putBoolean("lockAfterPeek", v).apply()

    var wakeCooldown: Boolean
        get() = sp.getBoolean("wakeCooldown", true)
        set(v) = sp.edit().putBoolean("wakeCooldown", v).apply()

    var allowSleep: Boolean
        get() = sp.getBoolean("allowSleep", false)
        set(v) = sp.edit().putBoolean("allowSleep", v).apply()

    var quietHours: Boolean
        get() = sp.getBoolean("quietHours", false)
        set(v) = sp.edit().putBoolean("quietHours", v).apply()

    var quietStart: Int
        get() = sp.getInt("quietStart", 23 * 60)
        set(v) = sp.edit().putInt("quietStart", v).apply()

    var quietEnd: Int
        get() = sp.getInt("quietEnd", 7 * 60)
        set(v) = sp.edit().putInt("quietEnd", v).apply()

    /** Nudge the always-lit display a few pixels each minute against burn-in. */
    var shiftPixels: Boolean
        get() = sp.getBoolean("shiftPixels", true)
        set(v) = sp.edit().putBoolean("shiftPixels", v).apply()

    /** Light the display briefly when a new notification arrives. */
    var wakeOnNotification: Boolean
        get() = sp.getBoolean("wakeOnNotification", true)
        set(v) = sp.edit().putBoolean("wakeOnNotification", v).apply()

    /** 0..1, mapped onto window brightness and paint alpha. */
    var glow: Float
        get() = sp.getFloat("glow", 0.55f)
        set(v) = sp.edit().putFloat("glow", v).apply()

    var loopFaces: Boolean
        get() = sp.getBoolean("loopFaces", false)
        set(v) = sp.edit().putBoolean("loopFaces", v).apply()

    var animateMinute: Boolean
        get() = sp.getBoolean("animateMinute", true)
        set(v) = sp.edit().putBoolean("animateMinute", v).apply()

    /** Below this battery level the display stays dark unless charging. */
    var batteryFloor: Int
        get() = sp.getInt("batteryFloor", 15)
        set(v) = sp.edit().putInt("batteryFloor", v).apply()
}
