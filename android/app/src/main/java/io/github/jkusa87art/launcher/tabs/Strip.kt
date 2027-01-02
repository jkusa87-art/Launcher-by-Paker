package io.github.jkusa87art.launcher.tabs

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Point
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
import java.util.Locale
import kotlin.math.abs

/**
 * Zakładki nad innymi aplikacjami. W samochodzie stale widoczny mały pasek z pulpitem i zakładkami, który można schować do uchwytu.
 * Na telefonie wąski uchwyt przy krawędzi (w pionie u góry, w poziomie po lewej), a po dotknięciu pasek zakładek.
 * Działa tylko za zgodą użytkownika na wyświetlanie nad innymi aplikacjami. Nie widzi ani nie zapisuje tego, co jest pod spodem.
 */
@android.annotation.TargetApi(28)
object Strip {
    private val ui = Handler(Looper.getMainLooper())
    private var c: Context? = null
    private var grip: View? = null
    private var bar: View? = null

    /** ile ekranów launchera jest widocznych; przez chwilę bywają dwa, a uchwyt na pulpicie jest niepotrzebny */
    private var home = 0
    /** Launcher na ekranie. true: trzeba odświeżyć pasek, bo otwarta była inna zakładka. */
    fun enter(): Boolean { home++; hide(); io.github.jkusa87art.launcher.car.Split.drop(); return (Tabs.now != 0).also { Tabs.desk(); Tabs.arrived() } }
    fun leave(a: Activity) { if (--home > 0 || a.isChangingConfigurations) return; home = 0; if (Tabs.now == 0) Tabs.now = -1
        k = Tabs.unit(a); base = Point().also { @Suppress("DEPRECATION") a.windowManager.defaultDisplay.getRealSize(it) }; wide = base.x > base.y
        show(a.applicationContext)
    }

    private fun show(app: Context) {
        val x = Prefs(app).lang?.let { l -> app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocale(Locale(l)) }) } ?: app
        if (c != null || Device.kind(app) == io.github.jkusa87art.launcher.Kind.TV || !Tabs.on(x) || !Tabs.allowed(x) || (Tabs.list(x).isEmpty() && !car(x))) return
        c = x; sense(x); hold()
    }
    fun hide() { val x = c ?: return; c = null; ui.removeCallbacksAndMessages(null); drop(); line?.let { runCatching { wm(x).removeViewImmediate(it) } }; line = null }

    /** Miara i rozmiar ekranu z widocznego launchera: program w tle dostaje nieaktualne, a po obrocie wie tylko, w którą stronę. */
    private var k = 1f
    private var base = Point()
    private var wide = false
    private fun size() = if (wide == base.x > base.y) base else Point(base.y, base.x)
    /** Niewidoczna linia na całą szerokość, przez którą przechodzi dotyk: po jej długości widać, że ekran się obrócił. */
    private var line: View? = null
    private fun sense(x: Context) {
        val v = object : View(x) {
            override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
                val now = abs(w - maxOf(base.x, base.y)) < abs(w - minOf(base.x, base.y))
                if (now != wide) { wide = now; ui.removeCallbacksAndMessages(null); ui.postDelayed({ hold() }, 200) }
            }
        }
        if (put(x, v, WindowManager.LayoutParams.MATCH_PARENT, 1, WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, Gravity.TOP or Gravity.LEFT) { it.alpha = 0f; it.title = "Linia" }) line = v
    }
    private fun wm(x: Context) = x.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private fun drop() { val x = c ?: Device.app; for (v in listOfNotNull(grip, bar)) runCatching { wm(x).removeViewImmediate(v) }; grip = null; bar = null }
    private fun put(x: Context, v: View, w: Int, h: Int, flags: Int, g: Int, f: (WindowManager.LayoutParams) -> Unit = {}): Boolean {
        val p = WindowManager.LayoutParams(w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or flags, PixelFormat.TRANSLUCENT).apply { gravity = g; title = "Zakładki"; f(this) }
        return runCatching { wm(x).addView(v, p) }.onFailure { Log.w("CarLauncher", "pasek zakładek: $it") }.isSuccess
    }

    private const val OPEN = "stripOpen"
    private fun car(x: Context) = Device.kind(x) == io.github.jkusa87art.launcher.Kind.CAR
    private fun turn(x: Context, v: Boolean) { Prefs(x).dev.edit().putBoolean(OPEN, v).apply(); ui.post { hold() } }

    /** Mały pasek w samochodzie: dotknięcie otwiera zakładkę, przesunięcie wzdłuż krawędzi zmienia jego miejsce. */
    private fun column(x: Context) {
        val up = wide; val last = size(); val edge = if (up) last.y else last.x; val m = (4 * k).toInt(); val slop = 12 * k
        val sp = Prefs(x).dev; val key = if (up) "barY" else "barX"; var part = sp.getFloat(key, 1f); var space = 1; val tall = up && Prefs(x).tall
        val list = Tabs.mini(x, up, k, { n -> Log.i("CarLauncher", "pasek: $n"); Tabs.open(x, n); ui.post { if (c != null) hold() } }, { a -> Tabs.beside(x, a); ui.post { if (c != null) hold() } }) { turn(x, false) }
        val v = object : FrameLayout(x) {
            var from = 0f; var start = 0f; var drag = false
            override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
                val at = if (up) e.rawY else e.rawX
                if (e.actionMasked == MotionEvent.ACTION_DOWN) { from = at; start = part; drag = false }
                else if (e.actionMasked == MotionEvent.ACTION_MOVE && space > slop && abs(at - from) > slop) drag = true // pasek na cały ekran tylko się przewija
                return drag
            }
            @SuppressLint("ClickableViewAccessibility")
            override fun onTouchEvent(e: MotionEvent): Boolean {
                val at = if (up) e.rawY else e.rawX
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> return true
                    MotionEvent.ACTION_MOVE -> if (drag || abs(at - from) > slop) { drag = true; part = (start + (at - from) / maxOf(1, space)).coerceIn(0f, 1f); val p = layoutParams as WindowManager.LayoutParams; if (up) p.y = (part * space).toInt() else p.x = (part * space).toInt(); runCatching { wm(x).updateViewLayout(this, p) } }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (drag) { drag = false; sp.edit().putFloat(key, part).apply() }
                }
                return true
            }
        }
        v.background = GradientDrawable().apply { setColor(Look.alpha(Look.back, 0xD0)); if (!tall) cornerRadius = 15 * k; setStroke(maxOf(1, k.toInt()), 0x40808080) }; v.setPadding(m, m, m, m)
        v.addView(list, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.BOTTOM))
        v.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        val long = minOf(if (up) v.measuredHeight else v.measuredWidth, edge - 2 * m).let { if (tall) edge else it }; space = edge - long
        if (put(x, v, if (up) WRAP_CONTENT else long, if (tall) WindowManager.LayoutParams.MATCH_PARENT else if (up) long else WRAP_CONTENT, WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, Gravity.TOP or Gravity.LEFT) { if (up) { it.x = if (tall) 0 else m / 2; it.y = (part * space).toInt() } else { it.y = m / 2; it.x = (part * space).toInt() } }) bar = v
    }

    /** Uchwyt: dotknięcie otwiera zakładki, przesunięcie wzdłuż krawędzi zmienia jego miejsce. */
    @SuppressLint("ClickableViewAccessibility")
    private fun hold() {
        val x = c ?: return; drop()
        if (car(x) && Prefs(x).dev.getBoolean(OPEN, true)) return column(x)
        val last = size(); val up = wide
        val long = (96 * k).toInt(); val thin = (16 * k).toInt(); val space = (if (up) last.y else last.x) - long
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
                MotionEvent.ACTION_UP -> if (moved) sp.edit().putFloat(key, part).apply() else if (car(x)) turn(x, true) else open()
            }
            true
        }
        if (put(x, v, if (up) thin else long, if (up) long else thin, WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, Gravity.TOP or Gravity.LEFT) { if (up) it.y = (part * space).toInt() else it.x = (part * space).toInt() }) grip = v
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun open() {
        val x = c ?: return; drop()
        val up = wide; val m = (8 * k).toInt()
        val back = Runnable { hold() }
        val v = FrameLayout(x).apply {
            background = GradientDrawable().apply { setColor(Look.alpha(Look.back, 0xF0)); cornerRadius = 20 * k; setStroke(maxOf(1, k.toInt()), 0x40808080) }; setPadding(m, m, m, m)
            addView(Tabs.bar(x, up, k, pick = { n -> if (n != Tabs.now) { Log.i("CarLauncher", "pasek: $n"); Tabs.open(x, n) }; if (c != null) hold() }), FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
            setOnTouchListener { _, e -> if (e.actionMasked == MotionEvent.ACTION_OUTSIDE) { ui.removeCallbacks(back); ui.post(back) }; false }
        }
        if (put(x, v, WRAP_CONTENT, WRAP_CONTENT, WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH, if (up) Gravity.LEFT or Gravity.CENTER_VERTICAL else Gravity.TOP or Gravity.CENTER_HORIZONTAL) { if (up) it.x = m / 2 else it.y = m / 2 }) bar = v
        ui.removeCallbacksAndMessages(null); ui.postDelayed(back, 6000)
    }
}
