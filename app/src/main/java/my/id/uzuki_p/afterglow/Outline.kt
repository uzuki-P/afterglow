package my.id.uzuki_p.afterglow

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import java.io.File

/**
 * Turns a picture into line art for the Peek face, stored as a white-on-transparent PNG.
 * It keeps three things: the drawn ink lines (dark pixels not part of the dark backdrop),
 * the silhouette where the subject meets the backdrop, and strong colour edges inside it.
 */
object Outline {
    private const val WIDTH = 900
    private const val DARK = 70
    /** Half-width, in chamfer units (3 per pixel), above which a dark area counts as backdrop. */
    private const val CORE = 15

    fun file(ctx: Context) = File(ctx.filesDir, "peek_outline.png")

    @Volatile private var cached: Pair<Long, Bitmap>? = null

    /** The saved outline, or null when none is chosen. Decoded once per save. */
    fun load(ctx: Context): Bitmap? {
        val f = file(ctx)
        if (!f.exists()) return null
        val stamp = f.lastModified()
        cached?.let { if (it.first == stamp) return it.second }
        val bmp = BitmapFactory.decodeFile(f.path)?.extractAlpha() ?: return null
        bmp.setHasMipMap(true)
        cached = stamp to bmp
        return bmp
    }

    fun clear(ctx: Context) { file(ctx).delete(); cached = null }

    /** Decode [uri], trace it, and save the result. Run off the main thread. */
    fun make(ctx: Context, uri: Uri) {
        val src = if (android.os.Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val w = info.size.width
                if (w > WIDTH) d.setTargetSize(WIDTH, (info.size.height * WIDTH / w).coerceAtLeast(1))
            }
        } else {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true; inSampleSize = 1 }
            ctx.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, options) }
            options.inJustDecodeBounds = false
            while (options.outWidth / options.inSampleSize > WIDTH * 2) options.inSampleSize *= 2
            val bitmap = ctx.contentResolver.openInputStream(uri).use {
                requireNotNull(BitmapFactory.decodeStream(it, null, options))
            }
            if (bitmap.width <= WIDTH) bitmap else Bitmap.createScaledBitmap(
                bitmap, WIDTH, (bitmap.height * WIDTH / bitmap.width).coerceAtLeast(1), true
            )
        }
        val out = trace(src.copy(Bitmap.Config.ARGB_8888, false))
        file(ctx).outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
        cached = null
    }

    private fun trace(bmp: Bitmap): Bitmap {
        val w = bmp.width; val h = bmp.height; val n = w * h
        val px = IntArray(n).also { bmp.getPixels(it, 0, w, 0, 0, w, h) }
        val lum = IntArray(n)
        for (i in 0 until n) {
            val c = px[i]
            val a = c ushr 24
            // Transparent areas count as backdrop.
            lum[i] = if (a < 128) 0 else (299 * (c shr 16 and 255) + 587 * (c shr 8 and 255) + 114 * (c and 255)) / 1000
        }
        val dark = BooleanArray(n) { lum[it] < DARK }

        // The backdrop: dark areas too thick to be a drawn line, grown back to their edges.
        // Thin dark strokes are ink; thick ones (backdrop, black ribbons) become outlines.
        val toLight = distance(w, h) { !dark[it] }
        val toCore = distance(w, h) { toLight[it] > CORE }
        val bg = BooleanArray(n) { dark[it] && toCore[it] <= CORE + 3 }

        val out = IntArray(n)
        val on = 0xFFFFFFFF.toInt()
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            if (bg[i]) {
                // Silhouette: backdrop touching the subject.
                if (!dark[i - 1] || !dark[i + 1] || !dark[i - w] || !dark[i + w]) out[i] = on
                continue
            }
            if (dark[i]) { out[i] = on; continue }
            // Colour edges, only between light pixels so ink lines are not doubled.
            if (dark[i - 1] || dark[i + 1] || dark[i - w] || dark[i + w]) continue
            if (diff(px[i - 1], px[i + 1]) > 150 || diff(px[i - w], px[i + w]) > 150) out[i] = on
        }

        // Thicken by one pixel so thin lines survive being drawn smaller.
        val thick = out.copyOf()
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            if (out[i] == 0 && (out[i - 1] != 0 || out[i - w] != 0)) thick[i] = on
        }
        System.arraycopy(thick, 0, out, 0, n)

        // Crop to the drawing, keeping the bottom edge so the subject still sits on the ledge.
        var minX = w; var maxX = -1; var minY = h
        for (y in 0 until h) for (x in 0 until w) if (out[y * w + x] != 0) {
            if (x < minX) minX = x; if (x > maxX) maxX = x; if (y < minY) minY = y
        }
        if (maxX < 0) return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        val full = Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
        return Bitmap.createBitmap(full, minX, minY, maxX - minX + 1, h - minY)
    }

    /** Chamfer distance (3 per step, 4 per diagonal) from every pixel to the nearest one in [seed]. */
    private inline fun distance(w: Int, h: Int, seed: (Int) -> Boolean): IntArray {
        val big = Int.MAX_VALUE / 2
        val d = IntArray(w * h) { if (seed(it)) 0 else big }
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            var v = d[i]
            if (x > 0) v = minOf(v, d[i - 1] + 3)
            if (y > 0) {
                v = minOf(v, d[i - w] + 3)
                if (x > 0) v = minOf(v, d[i - w - 1] + 4)
                if (x < w - 1) v = minOf(v, d[i - w + 1] + 4)
            }
            d[i] = v
        }
        for (y in h - 1 downTo 0) for (x in w - 1 downTo 0) {
            val i = y * w + x
            var v = d[i]
            if (x < w - 1) v = minOf(v, d[i + 1] + 3)
            if (y < h - 1) {
                v = minOf(v, d[i + w] + 3)
                if (x < w - 1) v = minOf(v, d[i + w + 1] + 4)
                if (x > 0) v = minOf(v, d[i + w - 1] + 4)
            }
            d[i] = v
        }
        return d
    }

    private fun diff(a: Int, b: Int): Int =
        Math.abs((a shr 16 and 255) - (b shr 16 and 255)) +
            Math.abs((a shr 8 and 255) - (b shr 8 and 255)) +
            Math.abs((a and 255) - (b and 255))
}
