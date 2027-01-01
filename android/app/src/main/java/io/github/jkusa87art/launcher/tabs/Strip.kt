package io.github.jkusa87art.launcher.tabs

import android.annotation.SuppressLint
import android.content.ComponentCallbacks
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.FrameLayout
import io.github.jkusa87art.launcher.Device
import io.github.jkusa87art.launcher.Look
import io.github.jkusa87art.launcher.R
import io.github.jkusa87art.launcher.car.Prefs
import kotlin.math.abs

/**
 * Zakładki nad innymi aplikacjami: wąski uchwyt przy krawędzi (w pionie u góry, w poziomie po lewej), a po dotknięciu pasek zakładek.
 * Działa tylko za zgodą użytkownika na wyświetlanie nad innymi aplikacjami. Nie widzi ani nie zapisuje tego, co jest pod spodem.
 */
@android.annotation.TargetApi(28)
object Strip : ComponentCallbacks {
    private val ui = Handler(Looper.getMainLooper())
    private var c: Context? = null
    private var grip: View? = null
    private var bar: View? = null

    /** Launcher zszedł z ekranu. */
    fun show(a: Context) {
        val x = a.applicationContext
        if (c != null || !Tabs.on(x) || !Tabs.allowed(x) || Tabs.list(x).isEmpty()) return
        c = x; x.registerComponentCallbacks(this); hold()
    }
    fun hide() { val x = c ?: return; c = null; x.unregisterComponentCallbacks(this); ui.removeCallbacksAndMessages(null); drop() }

    private fun wm(x: Context) = x.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private fun drop() { val x = c ?: Device.app; for (v in listOfNotNull(grip, bar)) runCatching { wm(x).removeViewImmediate(v) }; grip = null; bar = null }
    private fun put(x: Context, v: View, w: Int, h: Int, flags: Int, g: Int, f: (WindowManager.LayoutParams) -> Unit = {}): Boolean {
        val p = WindowManager.LayoutParams(w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or flags, PixelFormat.TRANSLUCENT).apply { gravity = g; title = "Zakładki"; f(this) }
        return runCatching { wm(x).addView(v, p) }.onFailure { Log.w("CarLauncher", "pasek zakładek: $it") }.isSuccess
    }

    /** Uchwyt: dotknięcie otwiera zakładki, przesunięcie wzdłuż krawędzi zmienia jego miejsce. */
    @SuppressLint("ClickableViewAccessibility")
    private fun hold() {
        val x = c ?: return; drop()
        val k = Tabs.unit(x); val up = Tabs.upright(x); val m = x.resources.displayMetrics
        val long = (96 * k).toInt(); val thin = (16 * k).toInt(); val space = (if (up) m.heightPixels else m.widthPixels) - long
        val sp = Prefs(x).dev; val key = if (up) "gripY" else "gripX"; var part = sp.getFloat(key, if (up) .8f else .5f)
        val color = Tabs.list(x).getOrNull(Tabs.now - 1)?.let { Tab.TINTS[it.tint] } ?: Look.accent
        val v = object : View(x) {
            private val p = Paint(Paint.ANTI_ALIAS_FLAG)
            override fun onDraw(g: Canvas) {
                val t = 5 * k; val r = t / 2
                for ((c2, s) in listOf(0xB3FFFFFF.toInt() to 1.5f * k, Look.alpha(color, 0xE6) to 0f)) { p.color = c2; if (up) g.drawRoundRect(2 * k - s, 8 * k - s, 2 * k + t + s, height - 8 * k + s, r + s, r + s, p) else g.drawRoundRect(8 * k - s, 2 * k - s, width - 8 * k + s, 2 * k + t + s, r + s, r + s, p) }
            }
        }
        v.contentDescription = x.getString(R.string.tabs)
        var from = 0f; var start = 0f; var moved = false; val slop = 10 * k
        v.setOnTouchListener { _, e ->
            val at = if (up) e.rawY else e.rawX
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { from = at; start = part; moved = false }
                MotionEvent.ACTION_MOVE -> if (moved || abs(at - from) > slop) {
                    moved = true; part = (start + (at - from) / maxOf(1, space)).coerceIn(0f, 1f)
                    val p = v.layoutParams as WindowManager.LayoutParams; if (up) p.y = (part * space).toInt() else p.x = (part * space).toInt(); runCatching { wm(x).updateViewLayout(v, p) }
                }
                MotionEvent.ACTION_UP -> if (moved) sp.edit().putFloat(key, part).apply() else open()
            }
            true
        }
        if (put(x, v, if (up) thin else long, if (up) long else thin, WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, Gravity.TOP or Gravity.LEFT) { if (up) it.y = (part * space).toInt() else it.x = (part * space).toInt() }) grip = v
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun open() {
        val x = c ?: return; drop()
        val k = Tabs.unit(x); val up = Tabs.upright(x); val m = (8 * k).toInt()
        val back = Runnable { hold() }
        val v = FrameLayout(x).apply {
            background = GradientDrawable().apply { setColor(Look.alpha(Look.back, 0xF0)); cornerRadius = 20 * k; setStroke(maxOf(1, k.toInt()), 0x40808080) }; setPadding(m, m, m, m)
            addView(Tabs.bar(x, up, pick = { n -> if (n != Tabs.now) { Log.i("CarLauncher", "pasek: $n"); Tabs.open(x, n) }; if (c != null) hold() }), FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
            setOnTouchListener { _, e -> if (e.actionMasked == MotionEvent.ACTION_OUTSIDE) { ui.removeCallbacks(back); ui.post(back) }; false }
        }
        if (put(x, v, WRAP_CONTENT, WRAP_CONTENT, WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH, if (up) Gravity.LEFT or Gravity.CENTER_VERTICAL else Gravity.TOP or Gravity.CENTER_HORIZONTAL) { if (up) it.x = m / 2 else it.y = m / 2 }) bar = v
        ui.removeCallbacksAndMessages(null); ui.postDelayed(back, 6000)
    }

    override fun onConfigurationChanged(n: Configuration) { ui.removeCallbacksAndMessages(null); ui.postDelayed({ hold() }, 300) }
    @Deprecated("Deprecated in Java") override fun onLowMemory() {}
}
