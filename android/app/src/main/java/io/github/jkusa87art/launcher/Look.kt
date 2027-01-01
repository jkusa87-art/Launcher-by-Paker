package io.github.jkusa87art.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.cos
import kotlin.math.sin

/**
 * Jedna paleta całego ekosystemu Paker. Klasyczny: kolory strony pakersoft.com i Menedżerów (strona/strona.css).
 * Pozostałe pięć: motywy Menu Start i Paska Zadań by Paker na Windows (Start-Menu-by-Paker/src/motywy.h), te same nazwy i wzory.
 * Tabela kolorów jest w STANDARD.md na stronie. Zmianę trzeba wprowadzić wszędzie naraz.
 */
object Look {
    private class Skin(val d1: Int, val d2: Int, val l1: Int, val l2: Int, val ad: Int, val al: Int)
    private val SKINS = listOf(
        Skin(0xFF141B2A.toInt(), 0xFF0B101B.toInt(), 0xFFFFFFFF.toInt(), 0xFFF6F7FA.toInt(), 0xFFF97316.toInt(), 0xFFF97316.toInt()),
        Skin(0xFF321A4E.toInt(), 0xFF1C163E.toInt(), 0xFFF7EEFF.toInt(), 0xFFFFF3E2.toInt(), 0xFFF4B43A.toInt(), 0xFF8438B8.toInt()),
        Skin(0xFF28282B.toInt(), 0xFF18181A.toInt(), 0xFFF3F2F0.toInt(), 0xFFE5E4E2.toInt(), 0xFFF78018.toInt(), 0xFFBE4C08.toInt()),
        Skin(0xFF08324E.toInt(), 0xFF06223E.toInt(), 0xFFE4F4FC.toInt(), 0xFFDEEEFA.toInt(), 0xFF40C8E2.toInt(), 0xFF006892.toInt()),
        Skin(0xFF143426.toInt(), 0xFF0E2420.toInt(), 0xFFECF7EB.toInt(), 0xFFE2F0E6.toInt(), 0xFF86D464.toInt(), 0xFF247430.toInt()),
        Skin(0xFF521C38.toInt(), 0xFF2A1842.toInt(), 0xFFFFEEE2.toInt(), 0xFFFCE6F0.toInt(), 0xFFFF8862.toInt(), 0xFFBE3642.toInt()),
    )
    private val ACC = intArrayOf(0xFFF97316.toInt(), 0xFF2563C9.toInt(), 0xFFC02A6B.toInt(), 0xFF0F7C80.toInt(), 0xFF6A4BC4.toInt())
    val NAMES = listOf(R.string.sk_0, R.string.sk_1, R.string.sk_2, R.string.sk_3, R.string.sk_4, R.string.sk_5)
    val COLORS = listOf(R.string.col_0, R.string.col_1, R.string.col_2, R.string.col_3, R.string.col_4)

    var dark = true; private set
    private var skin = 0
    /** kolor wyróżnienia */
    var accent = ACC[0]; private set
    /** kolory tła: kafelki i okna, dół tła */
    var tile = SKINS[0].d1; private set
    var back = SKINS[0].d2; private set
    /** wybrany kafelek na telewizorze */
    val focus: Int get() = mix(tile, if (dark) 0xFFFFFFFF.toInt() else 0xFF000000.toInt(), .2f)
    val ink: Int get() = if (dark) 0xFFF3F6FB.toInt() else 0xFF101828.toInt()
    val dim: Int get() = if (dark) 0xFFB3BFD3.toInt() else 0xFF4B5870.toInt()

    /** napis na tle w kolorze wyróżnienia */
    val onAccent: Int get() = if ((accent shr 16 and 255) * 299 + (accent shr 8 and 255) * 587 + (accent and 255) * 114 < 125_000) 0xFFFFFFFF.toInt() else 0xFF101828.toInt()

    fun load(p: Prefs, dark: Boolean) {
        this.dark = dark; skin = p.skin; val s = SKINS[skin]
        accent = accentOf(skin, p.color, dark); tile = if (dark) s.d1 else s.l1; back = if (dark) s.d2 else s.l2
    }
    /** Na ciemnym tle ciemniejsze kolory są rozjaśnione, żeby były widoczne. */
    fun accentOf(skin: Int, color: Int, dark: Boolean) = if (skin == 0) ACC[color].let { if (dark && color > 0) mix(it, 0xFFFFFFFF.toInt(), .3f) else it } else if (dark) SKINS[skin].ad else SKINS[skin].al
    fun pair(skin: Int, dark: Boolean) = SKINS[skin].let { if (dark) it.d1 to it.d2 else it.l1 to it.l2 }

    fun mix(a: Int, b: Int, k: Float): Int {
        var v = 255 shl 24
        for (s in intArrayOf(16, 8, 0)) { val x = a shr s and 255; val y = b shr s and 255; v = v or ((x + (y - x) * k + .5f).toInt().coerceIn(0, 255) shl s) }
        return v
    }
    fun alpha(c: Int, a: Int) = (c and 0xFFFFFF) or (a.coerceIn(0, 255) shl 24)

    private fun rnd(i: Int, k: Int): Float { var v = i * 7919 + k * 104729 + 13; v = v xor (v shl 13); v = v xor (v ushr 17); v = v xor (v shl 5); return ((v and 0x7FFFFFFF) % 1000) / 1000f }

    /** Tapeta motywu: przejście kolorów i delikatny wzór, ten sam pomysł co na pasku zadań. */
    fun wall(w: Int, h: Int): Bitmap {
        val base = if (dark) 0xFF0B101B.toInt() else 0xFFEEF1F7.toInt()
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val g = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        p.shader = if (skin == 0) LinearGradient(0f, 0f, 0f, h.toFloat(), base, base, Shader.TileMode.CLAMP) else LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), tile, back, Shader.TileMode.CLAMP)
        g.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p); p.shader = null
        val u = minOf(w, h) / 100f
        fun ink(a: Int) { p.color = alpha(accent, a) }
        when (skin) {
            0 -> { // poświata z Pulpitu Paker na stronie
                fun glow(x: Float, y: Float, c: Int) { p.shader = RadialGradient(x * w, y * h, .62f * maxOf(w, h), c, alpha(c, 0), Shader.TileMode.CLAMP); g.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p); p.shader = null }
                glow(.12f, 0f, if (dark) 0xFF4A2A18.toInt() else 0xFFFFD9B8.toInt()); glow(1f, 1f, if (dark) 0xFF17335C.toInt() else 0xFFB9D4F5.toInt())
            }
            1 -> for (i in 0 until 70) { // gwiazdki
                val s = u * (.5f + 1.7f * rnd(i, 1)); val x = w * rnd(i, 2); val y = h * rnd(i, 3); val path = Path()
                for (k in 0..7) { val r = if (k % 2 == 1) s * .34f else s; val f = k * .7853982f; if (k == 0) path.moveTo(x + r, y) else path.lineTo(x + r * cos(f), y + r * sin(f)) }
                path.close(); ink(((if (dark) 50 else 40) + 110 * rnd(i, 4)).toInt()); g.drawPath(path, p)
            }
            2 -> { p.color = if (dark) 0x0DFFFFFF else 0x0D000000; var x = -h.toFloat(); val k = u * 14
                while (x < w) { val path = Path().apply { moveTo(x, h.toFloat()); lineTo(x + h, 0f); lineTo(x + h + k / 2, 0f); lineTo(x + k / 2, h.toFloat()); close() }; g.drawPath(path, p); x += k } }
            3 -> for (n in 0..3) { val path = Path().apply { moveTo(0f, h.toFloat()) }; for (x in 0..w step 4) path.lineTo(x.toFloat(), h * (.52f + n * .12f) + u * 4 * sin(x / (u * (15 - n * 2)) + n * 2)); path.lineTo(w.toFloat(), h.toFloat()); path.close(); ink(if (dark) 20 else 16); g.drawPath(path, p) }
            4 -> for (n in 0..1) for (i in -1..(w / (u * 8)).toInt() + 1) { // las
                val t = h * (.14f + .12f * rnd(i + 5, 1 + n)) * (1.5f - n * .5f); val x = i * u * 8 + u * 5 * rnd(i + 5, 3 + n); val path = Path()
                for (k in 0..2) { val y = h - t + t * .26f * k; val r = t * (.13f + .05f * k); path.moveTo(x, y); path.lineTo(x + r, y + t * .5f); path.lineTo(x - r, y + t * .5f); path.close() }
                ink(if (dark) 20 + n * 10 else 16 + n * 8); g.drawPath(path, p)
            }
            5 -> { for (n in 0..3) { ink(if (dark) 24 else 18); val r = u * (18 + n * 16); g.drawOval(RectF(w * .5f - r, h * .7f - r, w * .5f + r, h * .7f + r), p) } // słońce nad wodą
                p.color = alpha(back, 200); g.drawRect(0f, h * .7f, w.toFloat(), h.toFloat(), p); for (n in 0..5) { ink(if (dark) 46 else 36); val y = h * (.72f + n * .035f); val r = u * (30 - n * 3); g.drawRect(w * .5f - r, y, w * .5f + r, y + u * .5f, p) } }
        }
        return b
    }
}
