package io.github.jkusa87art.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.HorizontalScrollView
import android.widget.ScrollView

/** kolor wyróżnienia z motywu */
val ORANGE: Int get() = Look.accent

/** Kafelek rysowany w całości jednym widokiem: na słabym telewizorze to dużo taniej niż kilka widoków na kafelek. */
@Suppress("DEPRECATION")
class Tile(c: Context, val item: Item, private val small: Boolean, private val wall: WallView? = null) : View(c) {
    private val d = resources.displayMetrics.density
    private val r = 9 * d
    private val name = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 13 * d; isFakeBoldText = true; setShadowLayer(3 * d, 0f, d, SHADE) }
    private val sub = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFC3CEDF.toInt(); textSize = 11 * d; setShadowLayer(3 * d, 0f, d, SHADE) }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3 * d; color = ORANGE }
    private val shade = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = d }
    private val pic = Paint(Paint.FILTER_BITMAP_FLAG)
    private val glyph = if (item.icon != 0) c.getDrawable(item.icon)?.mutate() else null
    private val box = RectF()
    private var text: StaticLayout? = null

    private val lock = if (item.locked) c.getDrawable(R.drawable.i_lock) else null

    init {
        isFocusable = true; isClickable = true; isLongClickable = true
        if (android.os.Build.VERSION.SDK_INT >= 26) defaultFocusHighlightEnabled = false
        contentDescription = if (item.sub.isEmpty()) item.title else "${item.title}, ${item.sub}"
        outlineProvider = object : ViewOutlineProvider() { override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, r) }
        clipToOutline = true
        if (item.dim) alpha = .6f
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { edge.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), 0x70FFFFFF, 0x1CFFFFFF, Shader.TileMode.CLAMP) }

    private val at = FloatArray(2)
    /** Miejsce kafelka na ekranie, bez powiększenia wybranego kafelka. */
    private fun place() {
        at[0] = left.toFloat(); at[1] = top.toFloat()
        var p = parent as? View
        while (p != null && p !== wall?.parent) { at[0] += p.left - p.scrollX.toFloat(); at[1] += p.top - p.scrollY.toFloat(); p = p.parent as? View }
    }
    /** Po przewinięciu pod szkłem jest inny fragment tapety; kafelki poza ekranem pomijamy. */
    fun moved() { place(); val w = wall ?: return; if (at[0] < w.width && at[0] + width > 0 && at[1] < w.height && at[1] + height > 0) invalidate() }

    override fun onFocusChanged(on: Boolean, dir: Int, from: Rect?) {
        super.onFocusChanged(on, dir, from)
        val s = if (on) 1.09f else 1f
        animate().scaleX(s).scaleY(s).setDuration(110).start()
        translationZ = if (on) 6 * d else 0f
        invalidate()
    }

    private fun lay(w: Int): StaticLayout {
        text?.let { if (it.width == w) return it }
        // najwyżej dwa wiersze, reszta skrócona wielokropkiem
        val lines = if (item.sub.isEmpty()) 2 else 1
        val s = StaticLayout.Builder.obtain(item.title, 0, item.title.length, name, w).setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END).setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
        text = s
        return s
    }

    override fun onDraw(c: Canvas) {
        val art = item.art
        val h = height.toFloat()
        val a = 255 * (100 - glass) / 100 // wybrany kafelek zawsze jest wyraźniejszy
        place()
        if (wall?.glass(c, at[0], at[1]) == true) {
            c.drawColor(if (isFocused) Look.alpha(Look.focus, maxOf(a * 6 / 10, 120)) else Look.alpha(Look.tile, a * 6 / 10))
            c.drawColor(0x12FFFFFF)
            val i = edge.strokeWidth / 2; c.drawRoundRect(i, i, width - i, h - i, r - i, r - i, edge)
        } else c.drawColor(if (isFocused) Look.alpha(Look.focus, maxOf(a, 200)) else Look.alpha(Look.tile, a))
        if (art != null && item.wide) {
            // plakat pionowy przycinamy do kafelka zamiast rozciągać
            val k = maxOf(width / art.width.toFloat(), h / art.height); val w = art.width * k; val hh = art.height * k
            box.set((width - w) / 2, (h - hh) / 2, (width + w) / 2, (h + hh) / 2); c.drawBitmap(art, null, box, pic)
        } else {
            val s = (if (small) 24 else 40) * d
            val x = 11 * d
            if (art != null) { box.set(x, (h - s) / 2, x + s, (h + s) / 2); c.drawBitmap(art, null, box, pic) }
            glyph?.let {
                it.setBounds(x.toInt(), ((h - s) / 2).toInt(), (x + s).toInt(), ((h + s) / 2).toInt())
                it.setTint(SHADE); c.save(); c.translate(0f, d); it.draw(c); c.restore()
                it.setTint(if (isFocused) ORANGE else Color.WHITE); it.draw(c)
            }
            val tx = x + s + 9 * d
            val w = (width - tx - 8 * d).toInt()
            if (w > 0) {
                val t = lay(w)
                val all = t.height + if (item.sub.isEmpty()) 0f else 15 * d
                c.save(); c.translate(tx, (h - all) / 2); t.draw(c)
                if (item.sub.isNotEmpty()) c.drawText(TextUtils.ellipsize(item.sub, sub, w.toFloat(), TextUtils.TruncateAt.END).toString(), 0f, t.height + 11 * d, sub)
                c.restore()
            }
        }
        lock?.let { val s = (16 * d).toInt(); val m = (5 * d).toInt(); shade.color = 0xB0101722.toInt(); c.drawCircle(width - m - s / 2f, m + s / 2f, s * .75f, shade); it.setTint(ORANGE); it.setBounds(width - m - s, m, width - m, m + s); it.draw(c) }
        if (isFocused) { val i = ring.strokeWidth / 2; c.drawRoundRect(i, i, width - i, h - i, r - i, r - i, ring) }
    }

    override fun getAccessibilityClassName(): CharSequence = "android.widget.Button"

    companion object {
        private const val SHADE = 0x99000000.toInt()
        /** przezroczystość ramek w procentach, wspólna dla wszystkich kafelków */
        var glass = 0
    }
}

/** Przewija dopiero, gdy wybrany rząd jest nisko: na starcie zegar zostaje cały. */
class Rows(c: Context) : ScrollView(c) {
    init { isVerticalScrollBarEnabled = false; isFocusable = false; clipChildren = false; clipToPadding = false; overScrollMode = OVER_SCROLL_NEVER }
    override fun computeScrollDeltaToGetChildRectOnScreen(r: Rect): Int {
        val max = (getChildAt(0)?.height ?: 0) + paddingTop + paddingBottom - height
        return (r.centerY() + paddingTop - height * 2 / 3).coerceIn(0, maxOf(0, max)) - scrollY
    }
}

class Strip(c: Context) : HorizontalScrollView(c) {
    init { isHorizontalScrollBarEnabled = false; isFocusable = false; clipChildren = false; clipToPadding = false; overScrollMode = OVER_SCROLL_NEVER }
    override fun computeScrollDeltaToGetChildRectOnScreen(r: Rect): Int {
        val max = (getChildAt(0)?.width ?: 0) + paddingLeft + paddingRight - width
        return (r.centerX() + paddingLeft - width / 2).coerceIn(0, maxOf(0, max)) - scrollX
    }
}

fun ViewGroup.add(v: View, w: Int, h: Int, set: (ViewGroup.MarginLayoutParams.() -> Unit)? = null) {
    addView(v, w, h)
    if (set != null) { (v.layoutParams as ViewGroup.MarginLayoutParams).set(); v.requestLayout() }
}
