package io.github.jkusa87art.launcher

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.view.View

/** Tapeta z krótkim przejściem i przyciemnieniem, żeby kafelki i zegar były czytelne na każdym zdjęciu. */
class WallView(c: Context) : View(c) {
    private var old: Bitmap? = null
    private var now: Bitmap? = null
    private var softOld: Bitmap? = null
    private var soft: Bitmap? = null
    /** kafelki z matowym szkłem rysują się razem z przejściem tapety */
    var frame: () -> Unit = {}
    private var fade = 1f
    private var anim: ValueAnimator? = null
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val shade = Paint()
    private val m = Matrix()

    fun show(b: Bitmap?, s: Bitmap?, animate: Boolean) {
        anim?.cancel()
        old = if (animate) now else null; softOld = if (animate) soft else null; now = b; soft = s; fade = if (animate) 0f else 1f
        if (animate) anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 700
            addUpdateListener { fade = it.animatedValue as Float; if (fade >= 1f) { old = null; softOld = null }; invalidate(); frame() }
            start()
        }
        invalidate(); frame()
    }

    private val all = RectF()
    /** Rozmyta tapeta pod kafelkiem, który leży w punkcie x, y ekranu. false = nie ma czego rysować. */
    fun glass(c: Canvas, x: Float, y: Float): Boolean {
        val a = softOld; val b = soft
        if (a == null && b == null) return false
        c.save(); c.translate(-x, -y); all.set(0f, 0f, width.toFloat(), height.toFloat())
        if (a != null) { paint.alpha = 255; c.drawBitmap(a, null, all, paint) }
        if (b != null) { paint.alpha = (fade * 255).toInt(); c.drawBitmap(b, null, all, paint) }
        c.restore()
        return true
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        shade.shader = shade(h)
    }

    private fun put(c: Canvas, b: Bitmap, a: Float) {
        val s = maxOf(width / b.width.toFloat(), height / b.height.toFloat())
        m.setScale(s, s); m.postTranslate((width - b.width * s) / 2, (height - b.height * s) / 2)
        paint.alpha = (a * 255).toInt(); c.drawBitmap(b, m, paint)
    }

    override fun onDraw(c: Canvas) {
        c.drawColor(Look.back)
        old?.let { put(c, it, 1f) }
        now?.let { put(c, it, fade); c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), shade) }
    }

    override fun hasOverlappingRendering() = false

    companion object {
        /** góra (zegar) i dół (napisy rzędów) ciemniejsze, środek zdjęcia prawie bez zmian */
        fun shade(h: Int) = (if (Look.dark) intArrayOf(Color.argb(150, 6, 12, 24), Color.argb(66, 6, 12, 24), Color.argb(96, 6, 12, 24), Color.argb(185, 6, 12, 24)) else intArrayOf(Color.argb(150, 255, 255, 255), Color.argb(96, 255, 255, 255), Color.argb(96, 255, 255, 255), Color.argb(150, 255, 255, 255)))
            .let { LinearGradient(0f, 0f, 0f, h.toFloat(), it, floatArrayOf(0f, .28f, .6f, 1f), Shader.TileMode.CLAMP) }
    }
}
