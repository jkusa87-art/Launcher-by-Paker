package io.github.jkusa87art.launcher

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import kotlin.math.abs

/** Wycina z banera jednolite ciemne tło, żeby przezroczystość kafelka dotyczyła samej ramki, a nie napisów i ikon. */
object Art {
    private const val TOL = 3

    /** Kolor tła (bez kanału alfa) albo -1, gdy baner nie ma jednolitego ciemnego tła. Jasne zostają: ich napisy bywają ciemne. */
    fun flat(p: IntArray, w: Int, h: Int): Int {
        if (w < 8 || h < 8) return -1
        val k = p[w + 1]
        if (k ushr 24 < 250 || (k shr 16 and 255) * 3 + (k shr 8 and 255) * 6 + (k and 255) > 700) return -1
        var all = 0; var same = 0
        fun at(i: Int) { all++; if (p[i] ushr 24 >= 250 && far(p[i], k) <= TOL) same++ }
        for (x in 1 until w - 1) { at(w + x); at((h - 2) * w + x) }
        for (y in 1 until h - 1) { at(y * w + 1); at(y * w + w - 2) }
        return if (same * 100 >= all * 98) k and 0xFFFFFF else -1
    }

    private fun far(a: Int, b: Int) = maxOf(abs((a shr 16 and 255) - (b shr 16 and 255)), abs((a shr 8 and 255) - (b shr 8 and 255)), abs((a and 255) - (b and 255)))

    /** Tło znika, a punkty na jego brzegu (wygładzone krawędzie liter) tracą domieszkę koloru tła. */
    fun cut(p: IntArray, w: Int, h: Int, k: Int): IntArray {
        val back = BooleanArray(p.size) { p[it] ushr 24 >= 250 && far(p[it], k) <= TOL }
        val out = p.copyOf()
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            if (back[i]) { out[i] = 0; continue }
            var edge = false
            for (yy in maxOf(0, y - 1)..minOf(h - 1, y + 1)) for (xx in maxOf(0, x - 1)..minOf(w - 1, x + 1)) if (back[yy * w + xx]) edge = true
            if (!edge) continue
            var a = 0f
            for (s in intArrayOf(16, 8, 0)) { val c = p[i] shr s and 255; val b = k shr s and 255; a = maxOf(a, if (c >= b) (c - b) / maxOf(1f, 255f - b) else (b - c) / maxOf(1f, b.toFloat())) }
            if (a < .004f) { out[i] = 0; continue }
            var v = (a * 255 + .5f).toInt().coerceIn(0, 255) shl 24
            for (s in intArrayOf(16, 8, 0)) { val c = p[i] shr s and 255; val b = k shr s and 255; v = v or (((c - b) / a + b + .5f).toInt().coerceIn(0, 255) shl s) }
            out[i] = v
        }
        return out
    }

    /** Baner bez tła, z lekkim cieniem dla czytelności na jasnej tapecie. Gdy nie ma co wyciąć, zostaje bez zmian. */
    fun clear(b: Bitmap, density: Float): Bitmap {
        val w = b.width; val h = b.height; val p = IntArray(w * h)
        b.getPixels(p, 0, w, 0, 0, w, h)
        val k = flat(p, w, h); if (k < 0) return b
        val cut = Bitmap.createBitmap(cut(p, w, h, k), w, h, Bitmap.Config.ARGB_8888)
        val at = IntArray(2)
        val shade = cut.extractAlpha(Paint().apply { maskFilter = BlurMaskFilter(2 * density, BlurMaskFilter.Blur.NORMAL) }, at)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(out).apply { drawBitmap(shade, at[0].toFloat(), at[1].toFloat(), Paint().apply { color = 0xA0000000.toInt() }); drawBitmap(cut, 0f, 0f, null) }
        return out
    }
}
