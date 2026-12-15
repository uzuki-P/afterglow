package my.id.uzuki_p.afterglow

import android.service.dreams.DreamService

/** The same display as a system screen saver, for docks and chargers. */
class AodDreamService : DreamService() {
    private var trace: DisplayTrace? = null

    override fun onDetachedFromWindow() {
        trace?.sample("screen-saver-stop")
        trace = null
        super.onDetachedFromWindow()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        isScreenBright = false
        val prefs = Prefs(this)
        setContentView(AodView(this).apply {
            AodActivity.preferLowestRefreshRate(window, this)
            if (prefs.batteryLogging) {
                trace = DisplayTrace(this, "screen-saver", prefs)
                this@AodDreamService.trace = trace
            }
            face = prefs.wakeFace()
            accent = prefs.accent.color
            notifications = prefs.notifications
            loopFaces = prefs.loopFaces
            animateMinute = prefs.animateMinute
            alpha = 0.45f + prefs.glow * 0.55f
        })
    }
}
