package io.github.jkusa87art.launcher.phone

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextPaint
import android.text.TextUtils
import android.view.View
import android.view.ViewGroup
import io.github.jkusa87art.launcher.Look
import io.github.jkusa87art.launcher.R
import io.github.jkusa87art.launcher.WallView

/** Matowe szkło pod widokiem: rozmyty fragment tapety z miejsca, w którym widok stoi, i kolor motywu. */
@android.annotation.TargetApi(28)
class Frost(private val wall: WallView, private val host: View, private val r: Float, private val tint: Int) : Drawable() {
    private val at = IntArray(2); private val base = IntArray(2)
    private val path = Path(); private val box = RectF()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = if (Look.dark) 0x30FFFFFF else 0x66FFFFFF }

    override fun draw(c: Canvas) {
        box.set(bounds); path.rewind(); path.addRoundRect(box, r, r, Path.Direction.CW)
        host.getLocationInWindow(at); wall.getLocationInWindow(base)
        c.save(); c.clipPath(path); wall.glass(c, (at[0] - base[0]).toFloat(), (at[1] - base[1]).toFloat()); c.restore()
        p.color = tint; c.drawPath(path, p)
        edge.strokeWidth = host.resources.displayMetrics.density; val i = edge.strokeWidth / 2; box.inset(i, i); c.drawRoundRect(box, r, r, edge)
    }
    override fun setAlpha(a: Int) {}
    override fun setColorFilter(f: ColorFilter?) {}
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Tło z efektem dotknięcia. */
@android.annotation.TargetApi(28)
fun touch(back: Drawable?, r: Float): RippleDrawable = RippleDrawable(ColorStateList.valueOf(if (Look.dark) 0x40FFFFFF else 0x24000000), back, GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = r })
fun plate(color: Int, r: Float, line: Int = 0, width: Int = 0) = GradientDrawable().apply { setColor(color); cornerRadius = r; if (width > 0) setStroke(width, line) }

/** Znak Start: trzy kwadraty w kolorze wyróżnienia i jeden w kolorze tekstu, jak na pasku zadań w Windows. */
@android.annotation.TargetApi(28)
class StartMark(private val color: Int = Look.accent) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun draw(c: Canvas) {
        val s = minOf(bounds.width(), bounds.height()).toFloat(); val x = bounds.exactCenterX() - s / 2; val y = bounds.exactCenterY() - s / 2; val k = s * .46f; val r = s * .07f
        for (i in 0..3) { p.color = if (i == 3) Look.ink else color; val a = x + (i % 2) * (s - k); val b = y + (i / 2) * (s - k); c.drawRoundRect(a, b, a + k, b + k, r, r, p) }
    }
    override fun setAlpha(a: Int) {}
    override fun setColorFilter(f: ColorFilter?) {}
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Równa siatka o stałej liczbie kolumn. */
@android.annotation.TargetApi(28)
class Grid(c: Context, private val cols: Int, private val gap: Int, private val ratio: Float) : ViewGroup(c) {
    override fun onMeasure(ws: Int, hs: Int) {
        val w = MeasureSpec.getSize(ws); val cw = (w - gap * (cols - 1)) / cols; val ch = (cw * ratio).toInt()
        for (i in 0 until childCount) getChildAt(i).measure(MeasureSpec.makeMeasureSpec(cw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(ch, MeasureSpec.EXACTLY))
        val rows = (childCount + cols - 1) / cols
        setMeasuredDimension(w, maxOf(suggestedMinimumHeight, if (rows == 0) 0 else rows * ch + (rows - 1) * gap))
    }
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        for (i in 0 until childCount) { val v = getChildAt(i); val x = i % cols * (v.measuredWidth + gap); val y = i / cols * (v.measuredHeight + gap); v.layout(x, y, x + v.measuredWidth, y + v.measuredHeight) }
    }
}

/** Aplikacja albo folder na ekranie głównym i na dolnym pasku, rysowane jednym widokiem. */
@android.annotation.TargetApi(28)
@SuppressLint("ViewConstructor")
class Ico(c: Context, val cell: Cell, val title: String, private val pics: List<Bitmap>, private val label: Boolean) : View(c) {
    private val d = resources.displayMetrics.density
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Look.ink; textSize = 12 * resources.displayMetrics.scaledDensity.coerceAtMost(d * 1.3f); textAlign = Paint.Align.CENTER }
    private val pic = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG); private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val box = RectF()
    private val lock = c.getDrawable(R.drawable.i_lock)!!.mutate()
    var locked = false
    var count = 0; set(v) { if (field != v) { field = v; say(); invalidate() } }
    /** podświetlenie przy przeciąganiu: 1 środek (folder), 2 przed, 3 za */
    var mark = 0; set(v) { if (field != v) { field = v; invalidate() } }

    init { isClickable = true; isLongClickable = true; isFocusable = true; say() }
    private fun say() { contentDescription = if (count > 0) "$title, $count" else title }

    override fun onDraw(c: Canvas) {
        val line = if (label) 20 * d else 0f
        val s = minOf(width * .62f, (height - line) * .74f, 56 * d); val x = (width - s) / 2; val y = (height - line - s) / 2 + if (label) 2 * d else 0f
        if (cell.folder) {
            box.set(x, y, x + s, y + s); p.color = if (Look.dark) 0x2EFFFFFF else 0xB0FFFFFF.toInt(); c.drawRoundRect(box, s * .24f, s * .24f, p)
            val k = s * .36f; val g = s * .09f
            for (i in 0 until minOf(4, pics.size)) { val a = x + g + (i % 2) * (k + g); val b = y + g + (i / 2) * (k + g); box.set(a, b, a + k, b + k); c.drawBitmap(pics[i], null, box, pic) }
        } else pics.firstOrNull()?.let { box.set(x, y, x + s, y + s); c.drawBitmap(it, null, box, pic) }
        if (label) c.drawText(TextUtils.ellipsize(title, text, width - 8 * d, TextUtils.TruncateAt.END).toString(), width / 2f, height - 9 * d, text)
        if (count > 0) { val r = 6.5f * d; p.color = Look.accent; c.drawCircle(x + s - r * .5f, y + r * .5f, r, p); p.color = Color.WHITE; p.textSize = 9 * d; p.textAlign = Paint.Align.CENTER; p.isFakeBoldText = true; c.drawText(if (count > 9) "9+" else "$count", x + s - r * .5f, y + r * .5f + 3.2f * d, p) }
        if (locked) { val r = 9 * d; val cx = x + s - r * .4f; val cy = y + s - r * .6f; p.color = Look.tile; c.drawCircle(cx, cy, r, p); lock.setTint(Look.accent); lock.setBounds((cx - r * .7f).toInt(), (cy - r * .7f).toInt(), (cx + r * .7f).toInt(), (cy + r * .7f).toInt()); lock.draw(c) }
        if (mark == 1) { p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f * d; p.color = Look.accent; box.set(2 * d, 2 * d, width - 2 * d, height - 2 * d); c.drawRoundRect(box, 16 * d, 16 * d, p); p.style = Paint.Style.FILL }
        if (mark > 1) { p.color = Look.accent; val a = if (mark == 2) 0f else width - 3.5f * d; c.drawRoundRect(a, 8 * d, a + 3.5f * d, height - 8 * d, 2 * d, 2 * d, p) }
    }
    override fun getAccessibilityClassName(): CharSequence = "android.widget.Button"
}
