package io.github.jkusa87art.launcher

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.view.View

/** Tapeta z krótkim przejściem i przyciemnieniem, żeby kafelki i zegar były czytelne na każdym zdjęciu. */
class WallView(c: Context) : View(c) {
    private var old: Bitmap? = null
    private var now: Bitmap? = null
    private var fade = 1f
    private var anim: ValueAnimator? = null
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val shade = Paint()
    private val m = Matrix()

    fun show(b: Bitmap?, animate: Boolean) {
        anim?.cancel()
        old = if (animate) now else null; now = b; fade = if (animate) 0f else 1f
        if (animate) anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 700
            addUpdateListener { fade = it.animatedValue as Float; if (fade >= 1f) old = null; invalidate() }
            start()
        }
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        shade.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), intArrayOf(Color.argb(130, 6, 12, 24), Color.argb(70, 6, 12, 24), Color.argb(170, 6, 12, 24)), floatArrayOf(0f, .3f, 1f), Shader.TileMode.CLAMP)
    }

    private fun put(c: Canvas, b: Bitmap, a: Float) {
        val s = maxOf(width / b.width.toFloat(), height / b.height.toFloat())
        m.setScale(s, s); m.postTranslate((width - b.width * s) / 2, (height - b.height * s) / 2)
        paint.alpha = (a * 255).toInt(); c.drawBitmap(b, m, paint)
    }

    override fun onDraw(c: Canvas) {
        c.drawColor(0xFF0E1626.toInt())
        old?.let { put(c, it, 1f) }
        now?.let { put(c, it, fade); c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), shade) }
    }

    override fun hasOverlappingRendering() = false
}
