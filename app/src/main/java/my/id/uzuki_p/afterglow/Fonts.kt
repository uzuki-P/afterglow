package my.id.uzuki_p.afterglow

import android.content.Context
import android.graphics.Typeface

/** Variable fonts are instanced once per axis setting and cached. */
object Fonts {
    private val cache = HashMap<String, Typeface>()

    fun fraunces(ctx: Context, wght: Int, opsz: Int = 144, soft: Int = 100, wonk: Int = 0): Typeface =
        load(ctx, "fonts/Fraunces.ttf", "'wght' $wght, 'opsz' $opsz, 'SOFT' $soft, 'WONK' $wonk")

    fun shoulders(ctx: Context, wght: Int, opsz: Int = 72): Typeface =
        load(ctx, "fonts/BigShoulders.ttf", "'wght' $wght, 'opsz' $opsz")

    private fun load(ctx: Context, path: String, axes: String): Typeface = synchronized(cache) {
        cache.getOrPut("$path|$axes") {
            Typeface.Builder(ctx.assets, path).setFontVariationSettings(axes).build()
                ?: Typeface.DEFAULT
        }
    }
}
