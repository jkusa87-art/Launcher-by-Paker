package io.github.jkusa87art.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.os.Build

/** Matowe szkło: jedna mała, rozmyta kopia tapety na każdą zmianę tapety. Kafelki rysują z niej tylko swój fragment, więc działa to na każdym Androidzie i nie obciąża telewizora. */
object Glass {
    private const val W = 240

    /** Kopia przycięta tak jak tapeta na ekranie w x h, z tym samym przyciemnieniem. */
    fun soft(b: Bitmap, w: Int, h: Int): Bitmap {
        val hh = maxOf(1, W * h / w)
        val hard = Build.VERSION.SDK_INT >= 26 && b.config == Bitmap.Config.HARDWARE
        val src = if (hard) b.copy(Bitmap.Config.ARGB_8888, false) else b
        val out = Bitmap.createBitmap(W, hh, Bitmap.Config.ARGB_8888)
        val s = maxOf(W / src.width.toFloat(), hh / src.height.toFloat())
        val m = Matrix().apply { setScale(s, s); postTranslate((W - src.width * s) / 2, (hh - src.height * s) / 2) }
        val c = Canvas(out); c.drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG))
        if (hard) src.recycle()
        val p = IntArray(W * hh)
        out.getPixels(p, 0, W, 0, 0, W, hh); out.setPixels(blur(p, W, hh, 5), 0, W, 0, 0, W, hh)
        c.drawRect(0f, 0f, W.toFloat(), hh.toFloat(), Paint().apply { shader = WallView.shade(hh) })
        return out
    }

    /** Trzy przejścia średnią w poziomie i w pionie: w praktyce rozmycie Gaussa. Obraz bez przezroczystości. Testy w GlassTest. */
    fun blur(src: IntArray, w: Int, h: Int, r: Int): IntArray {
        var a = src.copyOf(); var b = IntArray(a.size)
        repeat(3) {
            line(a, b, w, h, 1, w, r); line(b, a, h, w, w, 1, r)
        }
        return a
    }

    private fun line(a: IntArray, o: IntArray, n: Int, lines: Int, step: Int, next: Int, r: Int) {
        val k = 2 * r + 1
        for (l in 0 until lines) {
            val at = l * next
            var x = 0; var y = 0; var z = 0
            for (i in -r..r) { val c = a[at + i.coerceIn(0, n - 1) * step]; x += c shr 16 and 255; y += c shr 8 and 255; z += c and 255 }
            for (i in 0 until n) {
                o[at + i * step] = (255 shl 24) or ((x + r) / k shl 16) or ((y + r) / k shl 8) or ((z + r) / k)
                val p = a[at + minOf(i + r + 1, n - 1) * step]; val q = a[at + maxOf(i - r, 0) * step]
                x += (p shr 16 and 255) - (q shr 16 and 255); y += (p shr 8 and 255) - (q shr 8 and 255); z += (p and 255) - (q and 255)
            }
        }
    }
}
