package io.github.jkusa87art.launcher.phone

import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.text.format.DateFormat
import android.util.Log
import android.view.DragEvent
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.jkusa87art.launcher.Backup
import io.github.jkusa87art.launcher.Base
import io.github.jkusa87art.launcher.BuildConfig
import io.github.jkusa87art.launcher.Device
import io.github.jkusa87art.launcher.HomeActivity
import io.github.jkusa87art.launcher.Items
import io.github.jkusa87art.launcher.Kind
import io.github.jkusa87art.launcher.Look
import io.github.jkusa87art.launcher.Pin
import io.github.jkusa87art.launcher.Prefs
import io.github.jkusa87art.launcher.R
import io.github.jkusa87art.launcher.Update
import io.github.jkusa87art.launcher.WallView
import io.github.jkusa87art.launcher.Wallpapers
import io.github.jkusa87art.launcher.Win
import io.github.jkusa87art.launcher.car.Sky
import io.github.jkusa87art.launcher.car.Weather
import io.github.jkusa87art.launcher.tabs.Strip
import io.github.jkusa87art.launcher.tabs.Tabs
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.abs
import io.github.jkusa87art.launcher.car.Prefs as SkyPrefs

/** Aplikacja z listy Androida. fold: nazwa do szukania. */
@android.annotation.TargetApi(28)
class Prog(val key: String, val title: String, val icon: Bitmap) { val pkg get() = key.substringBefore('/'); val fold = Find.fold(title) }
@android.annotation.TargetApi(28)
private class Person(val name: String, val id: Long, val look: String, val phone: Boolean)
@android.annotation.TargetApi(28)
private class Drag(val from: Pos, val view: Ico)

/** Ekran główny na telefon i tablet: karta dnia, widżety, ulubione, dolna wyspa ze znakiem Start i menu Start w układzie z Windows. */
@android.annotation.TargetApi(28)
class PhoneActivity : Base() {
    private lateinit var sky: SkyPrefs
    private lateinit var weather: Weather
    private lateinit var wall: WallView
    private lateinit var walls: Wallpapers
    private lateinit var widgets: Widgets
    private lateinit var root: FrameLayout
    private lateinit var home: ScrollView
    private lateinit var column: LinearLayout
    private lateinit var dock: LinearLayout
    private lateinit var credit: TextView
    /** zakładki: w pionie u góry, w poziomie po lewej */
    private lateinit var tabs: FrameLayout
    private var clock: TextView? = null
    private var date: TextView? = null
    private var skyBox: LinearLayout? = null
    private val ui = Handler(Looper.getMainLooper())
    private val work = Executors.newSingleThreadExecutor()
    private var apps: List<Prog> = emptyList()
    private val byKey = HashMap<String, Prog>()
    private val icos = ArrayList<Ico>()
    private var insets = Rect()
    private var front = false
    private var ready = false
    /** otwarte okna nad ekranem głównym: menu Start, folder, ustawienia */
    private val over = ArrayList<View>()
    private val d by lazy { resources.displayMetrics.density }

    private val time = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { showTime(); if (front) { update.tick(); weather.tick() } } }
    private val packages = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { ui.removeCallbacks(again); ui.postDelayed(again, 600) } }
    private val again = Runnable { load() }

    override fun onCreate(b: Bundle?) {
        prefs = Prefs(this)
        Look.load(prefs, when (prefs.mode) { 1 -> false; 2 -> true; else -> resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES })
        setTheme(if (Look.dark) R.style.Phone else R.style.PhoneLight)
        super.onCreate(b)
        if (resources.configuration.smallestScreenWidthDp < 600 && !Device.wide(this)) requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        sky = SkyPrefs(this); update = Update(this); weather = Weather(this, sky) { showSky() }; widgets = Widgets(this)
        root = FrameLayout(this); wall = WallView(this); root.addView(wall, MATCH_PARENT, MATCH_PARENT)
        column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        home = ScrollView(this).apply { isVerticalScrollBarEnabled = false; clipToPadding = false; overScrollMode = View.OVER_SCROLL_NEVER; isFillViewport = true; addView(column, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)) }
        home.viewTreeObserver.addOnScrollChangedListener { repaint() }
        root.addView(home, MATCH_PARENT, MATCH_PARENT)
        dock = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        root.addView(dock, FrameLayout.LayoutParams(MATCH_PARENT, px(64), Gravity.BOTTOM))
        credit = text("", 9, Look.dim).apply { gravity = Gravity.CENTER; alpha = .8f }
        root.addView(credit, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM))
        tabs = FrameLayout(this); root.addView(tabs, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        wall.frame = ::repaint
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
            if (Look.dark) 0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        @Suppress("DEPRECATION") window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN)
        root.setOnApplyWindowInsetsListener { _, i ->
            @Suppress("DEPRECATION") val n = Rect(i.systemWindowInsetLeft, i.systemWindowInsetTop, i.systemWindowInsetRight, i.systemWindowInsetBottom)
            if (n != insets) { insets = n; fit() }; i
        }
        setContentView(root); fit()
        walls = Wallpapers(this, prefs, wall) { credit.text = it }
        registerReceiver(time, IntentFilter().apply { addAction(Intent.ACTION_TIME_TICK); addAction(Intent.ACTION_TIME_CHANGED); addAction(Intent.ACTION_TIMEZONE_CHANGED) })
        registerReceiver(packages, IntentFilter().apply { addAction(Intent.ACTION_PACKAGE_ADDED); addAction(Intent.ACTION_PACKAGE_REMOVED); addAction(Intent.ACTION_PACKAGE_CHANGED); addDataScheme("package") })
        Dots.allow(this); Dots.changed = { ui.post(::dots) }
        // dawna wersja wyłączała ten wpis na telefonie
        packageManager.setComponentEnabledSetting(ComponentName(this, "io.github.jkusa87art.launcher.Home"), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        ready = true; load()
        if (!prefs.dev.getBoolean("welcome", false)) welcome()
        intent.takeIf { it.action == HomeActivity.IMPORT }?.data?.let { bring(it) }
        if (again3) { again3 = false; ui.postDelayed({ if (!isDestroyed) showSettings() }, 250) }
    }

    override fun onStart() { super.onStart(); Strip.hide(); if (Tabs.now != 0) { Tabs.now = 0; if (apps.isNotEmpty()) showTabs() }; walls.start(); widgets.start() }
    override fun onStop() { walls.stop(); widgets.stop(); if (Tabs.now == 0) Tabs.now = -1; if (!isChangingConfigurations) Strip.show(this); super.onStop() }
    override fun onResume() { super.onResume(); front = true; showTime(); dots(); update.back(); update.tick(); weather.tick() }
    override fun onPause() { front = false; super.onPause() }
    override fun onTrimMemory(level: Int) { super.onTrimMemory(level); if (level >= TRIM_MEMORY_UI_HIDDEN) walls.drop() }
    override fun onDestroy() { Dots.changed = null; update.close(); work.shutdown(); ui.removeCallbacksAndMessages(null); unregisterReceiver(time); unregisterReceiver(packages); super.onDestroy() }
    override fun onConfigurationChanged(c: Configuration) {
        super.onConfigurationChanged(c)
        if (prefs.mode == 0 && (c.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES) != Look.dark) return restart()
        closeAll(); walls.again(); build()
    }
    @Deprecated("Deprecated in Java") override fun onBackPressed() { if (over.isNotEmpty()) close(over.last()) else home.smoothScrollTo(0, 0) }
    override fun onNewIntent(i: Intent) {
        super.onNewIntent(i)
        if (i.action == HomeActivity.IMPORT) i.data?.let { bring(it) }
        if (BuildConfig.DEBUG) i.getIntExtra("tab", -1).let { n -> if (n >= 0) ui.postDelayed({ Tabs.open(this, n) }, 500) } // próby na emulatorze
        if (front) { closeAll(); home.smoothScrollTo(0, 0) } else closeAll()
    }
    override fun calm() = front && hasWindowFocus() && over.isEmpty()

    // ---------- pomocnicze ----------

    fun px(v: Int) = (v * d).toInt()
    private fun text(s: CharSequence, size: Int, color: Int = Look.ink, lines: Int = 1) = TextView(this).apply { text = s; textSize = size.toFloat(); setTextColor(color); maxLines = lines; ellipsize = TextUtils.TruncateAt.END; includeFontPadding = false }
    private fun image(r: Int, tint: Int? = Look.ink) = ImageView(this).apply { setImageResource(r); if (tint != null) imageTintList = ColorStateList.valueOf(tint) }
    private fun at(w: Int, h: Int, weight: Float = 0f, top: Int = 0, end: Int = 0) = LinearLayout.LayoutParams(w, h, weight).apply { topMargin = px(top); marginEnd = px(end) }
    private fun say(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
    private fun go(f: () -> Unit) { runCatching(f).onFailure { Log.w("Launcher", "start: $it"); say(getString(R.string.c_fail)) } }
    /** białe karty w szklanym oknie, jak w panelu dnia na Windows */
    private val card: Int get() = if (Look.dark) 0x1FFFFFFF else 0xC8FFFFFF.toInt()
    private val glass: Int get() = Look.alpha(Look.tile, (255 * (100 - prefs.glass) / 100 * if (Look.dark) 7 else 8) / 10)
    private fun frost(v: View, r: Int) = Frost(wall, v, r * d, glass)
    private fun repaint() { for (i in 0 until column.childCount) column.getChildAt(i).let { it.invalidate(); if (it is ViewGroup) for (k in 0 until it.childCount) it.getChildAt(k).invalidate() }; dock.invalidate() }
    private fun cols() = (resources.configuration.screenWidthDp / 92).coerceIn(4, 8)

    private fun fit() {
        val side = px(12)
        val up = Tabs.upright(this); val some = Tabs.on(this); val left = insets.left + side + if (some && up) px(96) else 0
        (tabs.layoutParams as FrameLayout.LayoutParams).run { width = if (up) px(88) else MATCH_PARENT; height = if (up) MATCH_PARENT else px(42); setMargins(insets.left + side, insets.top + px(6), insets.right + side, if (up) maxOf(insets.bottom, px(14)) else 0) }; tabs.requestLayout()
        home.setPadding(left, insets.top + px(8) + if (some && !up) px(48) else 0, insets.right + side, maxOf(insets.bottom, px(14)) + px(84))
        (dock.layoutParams as FrameLayout.LayoutParams).setMargins(left, 0, insets.right + side, maxOf(insets.bottom, px(14)) + px(6)); dock.requestLayout()
        (credit.layoutParams as FrameLayout.LayoutParams).bottomMargin = maxOf(insets.bottom - px(2), px(4)); credit.requestLayout()
        for (v in over) (v.tag as? () -> Unit)?.invoke()
        ui.post(::repaint)
    }

    private fun showTabs() {
        tabs.removeAllViews(); tabs.visibility = if (Tabs.on(this)) View.VISIBLE else View.GONE
        if (Tabs.on(this)) tabs.addView(Tabs.bar(this, Tabs.upright(this), pick = { Tabs.tap(this, it) }, hold = { Tabs.edit(this, it) { showTabs() } }, add = { Tabs.add(this, apps.filter { here(it.key) }.map { it.key to it.title }) { showTabs() } }), MATCH_PARENT, MATCH_PARENT)
        fit()
    }

    private fun load() {
        if (work.isShutdown) return
        work.execute {
            val size = px(56)
            @Suppress("DEPRECATION")
            val l = packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0).filter { it.activityInfo.packageName != packageName }.mapNotNull { r ->
                runCatching { Prog("${r.activityInfo.packageName}/${r.activityInfo.name}", r.loadLabel(packageManager).toString().trim(), Items.draw(r.loadIcon(packageManager), size, size)) }.getOrNull()
            }.distinctBy { it.key }.sortedBy { it.fold }
            ui.post {
                if (isDestroyed) return@post
                apps = l; byKey.clear(); l.forEach { byKey[it.key] = it }
                if (prefs.home == null && l.isNotEmpty()) starter()
                Tabs.forget(); Tabs.seed(this, l.map { it.key })
                build()
            }
        }
    }

    /** Pierwszy układ z tego, co jest w telefonie. */
    private fun starter() {
        fun of(i: Intent): String? { @Suppress("DEPRECATION") return (listOfNotNull(packageManager.resolveActivity(i, 0)) + packageManager.queryIntentActivities(i, 0)).firstNotNullOfOrNull { r -> apps.firstOrNull { it.pkg == r.activityInfo.packageName }?.key } }
        fun cat(c: String) = of(Intent(Intent.ACTION_MAIN).addCategory(c))
        val dock = listOfNotNull(of(Intent(Intent.ACTION_DIAL)), cat(Intent.CATEGORY_APP_MESSAGING), of(Intent(Intent.ACTION_VIEW, Uri.parse("https://pakersoft.com"))) ?: cat(Intent.CATEGORY_APP_BROWSER), of(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))).distinct()
        val rest = listOfNotNull(cat(Intent.CATEGORY_APP_MAPS), cat(Intent.CATEGORY_APP_GALLERY), cat(Intent.CATEGORY_APP_CALENDAR), cat(Intent.CATEGORY_APP_EMAIL), cat(Intent.CATEGORY_APP_MUSIC), cat(Intent.CATEGORY_APP_MARKET), of(Intent(AlarmClock.ACTION_SHOW_ALARMS)), of(Intent(Settings.ACTION_SETTINGS))).distinct() - dock.toSet()
        val own = apps.filter { it.pkg.startsWith("io.github.jkusa87art.") || it.pkg.startsWith("pl.paker.") }.map { it.key } - dock.toSet()
        prefs.dock = Layout.write(dock.map { Cell(listOf(it)) })
        prefs.home = Layout.write((if (own.size > 1) listOf(Cell(own, "Paker")) else own.map { Cell(listOf(it)) }) + (rest - own.toSet()).map { Cell(listOf(it)) })
    }

    private fun here(k: String) = k in byKey && k !in prefs.hidden

    // ---------- ekran główny ----------

    fun build() {
        if (!ready || isDestroyed) return
        column.removeAllViews(); icos.clear()
        column.addView(day(), at(MATCH_PARENT, WRAP_CONTENT))
        val w = resources.configuration.screenWidthDp - 24
        for ((n, x) in prefs.widgets.withIndex()) {
            val (id, h) = x
            val v = widgets.view(id, w, h) ?: continue
            v.setOnLongClickListener { widgetMenu(n); true }
            column.addView(v, at(MATCH_PARENT, px(h), top = 10))
        }
        val cells = Layout.shown(Layout.read(prefs.home), ::here)
        val grid = Grid(this, cols(), px(8), 1.06f).apply { minimumHeight = px(96); setOnDragListener { _, e -> drag(e, Pos(0, 9999), null) } }
        for (c in cells) grid.addView(ico(c.value, Pos(0, c.index), true))
        if (cells.isEmpty() && apps.isNotEmpty()) column.addView(text(getString(R.string.p_empty), 14, Look.dim, 3).apply { gravity = Gravity.CENTER; setPadding(px(24), px(40), px(24), 0) }, at(MATCH_PARENT, WRAP_CONTENT))
        column.addView(grid, at(MATCH_PARENT, WRAP_CONTENT, top = 10))
        column.addView(View(this).apply { setOnLongClickListener { screenMenu(); true }; setOnDragListener { _, e -> drag(e, Pos(0, 9999), null) } }, at(MATCH_PARENT, px(60), 1f))
        island(); showTabs(); showTime(); showSky(); dots()
    }

    private fun ico(c: Cell, p: Pos, label: Boolean): Ico {
        val l = c.keys.mapNotNull { byKey[it] }; val locked = prefs.locked
        return Ico(this, c, c.name ?: l[0].title.removeSuffix(" by Paker"), l.map { it.icon }, label).apply {
            this.locked = !c.folder && c.keys[0] in locked
            background = touch(if (label) frost(this, 18) else null, 18 * d)
            setOnClickListener { if (c.folder) folder(p) else open(l[0].key, this) }
            setOnLongClickListener { v -> v.startDragAndDrop(ClipData.newPlainText("", ""), View.DragShadowBuilder(v), Drag(p, this), 0) }
            setOnDragListener { _, e -> drag(e, p, this) }
            icos += this
        }
    }

    /** Dolna wyspa: znak Start i przypięte programy, tak jak na pasku zadań. */
    private fun island() {
        dock.removeAllViews(); dock.background = frost(dock, 20); dock.setPadding(px(6), 0, px(6), 0)
        dock.addView(FrameLayout(this).apply {
            background = touch(null, 16 * d); isFocusable = true; contentDescription = getString(R.string.p_menu)
            addView(ImageView(context).apply { setImageDrawable(StartMark()) }, FrameLayout.LayoutParams(px(26), px(26), Gravity.CENTER))
            setOnClickListener { start(false) }; setOnLongClickListener { screenMenu(); true }
        }, at(0, MATCH_PARENT, 1f))
        val l = Layout.shown(Layout.read(prefs.dock), ::here)
        for (c in l) dock.addView(ico(c.value, Pos(1, c.index), false), at(0, MATCH_PARENT, 1f))
        dock.addView(FrameLayout(this).apply {
            background = touch(null, 16 * d); isFocusable = true; contentDescription = getString(R.string.search)
            addView(image(R.drawable.i_search, Look.accent), FrameLayout.LayoutParams(px(26), px(26), Gravity.CENTER)); setOnClickListener { start(true) }
        }, at(0, MATCH_PARENT, 1f))
        dock.setOnDragListener { _, e -> drag(e, Pos(1, 9999), null) }
    }

    /** Karta dnia: zegar, data, ustawienia i pogoda, jak w panelu dnia na Windows. */
    private fun day() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; background = frost(this, 20); setPadding(px(8), px(8), px(8), px(8))
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL; background = plate(card, 14 * d); setPadding(px(14), px(10), px(6), px(10))
            clock = text("", 44).apply { typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL); setOnClickListener { go { startActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS)) } } }
            addView(clock, at(WRAP_CONTENT, WRAP_CONTENT, end = 14))
            date = text("", 15, Look.dim, 2).apply { setLineSpacing(px(2).toFloat(), 1f); setOnClickListener { calendar() } }
            addView(date, at(0, WRAP_CONTENT, 1f))
            addView(image(R.drawable.i_gear, Look.dim).apply { setPadding(px(10), px(10), px(10), px(10)); background = touch(null, 22 * d); contentDescription = getString(R.string.launcher_settings); isFocusable = true; setOnClickListener { settings() } }, at(px(44), px(44)))
        }, at(MATCH_PARENT, WRAP_CONTENT))
        skyBox = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        addView(skyBox, at(MATCH_PARENT, WRAP_CONTENT, top = 8))
    }
    private fun calendar() = go { startActivity(Intent(Intent.ACTION_VIEW, CalendarContract.CONTENT_URI.buildUpon().appendPath("time").appendPath("${System.currentTimeMillis()}").build())) }

    private fun showTime() {
        val now = Date(); val l = resources.configuration.locales[0]
        clock?.text = SimpleDateFormat(if (DateFormat.is24HourFormat(this)) "HH:mm" else "h:mm", l).format(now)
        date?.text = SimpleDateFormat("EEEE", l).format(now).replaceFirstChar { it.titlecase(l) } + "\n" + SimpleDateFormat(DateFormat.getBestDateTimePattern(l, "dMMMM"), l).format(now)
    }

    private fun showSky() {
        val b = skyBox ?: return
        b.removeAllViews(); b.setPadding(px(12), px(8), px(8), px(8)); b.background = touch(plate(card, 14 * d), 14 * d); b.setOnClickListener { weatherMenu() }
        val w = sky.weather; val f = weather.now
        b.visibility = if (w == "off") View.GONE else View.VISIBLE
        if (f == null) { b.addView(image(R.drawable.w_part, Look.accent), at(px(24), px(24), end = 10)); b.addView(text(getString(R.string.weather) + if (w == null) "" else "…", 14, Look.dim)); return }
        b.addView(image(Sky.icon(f.code), Look.accent), at(px(32), px(32), end = 8))
        b.addView(text(Sky.degrees(f.temp, weather.fahrenheit), 26), at(WRAP_CONTENT, WRAP_CONTENT, end = 10))
        b.addView(LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(text(getString(Sky.text(f.code)), 13, Look.ink, 2)); w?.split(';')?.getOrNull(2)?.let { addView(text(it, 12, Look.dim), at(WRAP_CONTENT, WRAP_CONTENT, top = 2)) } }, at(0, WRAP_CONTENT, 1f))
        val day = SimpleDateFormat("EEE", resources.configuration.locales[0])
        for (x in f.days.drop(1)) b.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            addView(text(day.format(Date(x.at)), 11, Look.dim)); addView(image(Sky.icon(x.code)), at(px(20), px(20), top = 2)); addView(text("${Sky.degrees(x.high, weather.fahrenheit)} ${Sky.degrees(x.low, weather.fahrenheit)}", 11), at(WRAP_CONTENT, WRAP_CONTENT, top = 2))
        }, at(px(52), WRAP_CONTENT))
    }

    private fun weatherMenu() = menu(getString(R.string.weather), listOf(
        getString(R.string.c_weather_here) to { if (weather.allowed()) setSky("here") else requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), 41) },
        getString(R.string.city) to { input(getString(R.string.city), "") { city(it) } },
        getString(R.string.weather_off) to { setSky("off") }))
    private fun setSky(w: String) { sky.weather = w; weather.changed() }
    private fun city(q: String) {
        val l = resources.configuration.locales[0].language
        if (!work.isShutdown) work.execute {
            val p = Weather.find(l, q)
            ui.post {
                if (isDestroyed) return@post
                if (p.isNullOrEmpty()) say(getString(R.string.city_none))
                else menu(getString(R.string.city), p.map { x -> (if (x.about.isEmpty()) x.name else "${x.name} – ${x.about}") to { setSky(String.format(Locale.ROOT, "%.2f;%.2f;%s", x.lat, x.lon, x.name.replace(';', ' '))) } })
            }
        }
    }

    private fun dots() { val n = if (prefs.sp.getBoolean("dots", true)) Dots.now else emptyMap(); for (i in icos) i.count = i.cell.keys.sumOf { k -> if (here(k)) n[k.substringBefore('/')] ?: 0 else 0 } }

    // ---------- otwieranie i przeciąganie ----------

    private fun open(key: String, v: View?) {
        val run = {
            go {
                val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(ComponentName.unflattenFromString(key)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                startActivity(i, v?.let { ActivityOptions.makeClipRevealAnimation(it, 0, 0, it.width, it.height).toBundle() })
                ui.postDelayed({ closeAll() }, 400)
            }
        }
        if (key in prefs.locked) Pin.guard(this) { run() } else run()
    }

    private fun cells() = listOf(Layout.read(prefs.home), Layout.read(prefs.dock))
    private fun keep(l: List<List<Cell>>) { prefs.home = Layout.write(l[0]); prefs.dock = Layout.write(l[1]); build() }
    private fun change(f: (List<Cell>) -> List<Cell>) = keep(cells().map(f))

    /** Przytrzymanie zaczyna przeciąganie. Upuszczenie w tym samym miejscu otwiera menu aplikacji. */
    private fun drag(e: DragEvent, p: Pos, on: Ico?): Boolean {
        val x = e.localState as? Drag ?: return false
        val side = if (on == null) 1 else if (on === x.view) 9 else if (e.x < on.width * .25f) -1 else if (e.x > on.width * .75f) 1 else if (x.view.cell.folder) (if (e.x < on.width / 2) -1 else 1) else 0
        when (e.action) {
            DragEvent.ACTION_DRAG_STARTED -> x.view.alpha = .35f
            DragEvent.ACTION_DRAG_LOCATION -> {
                on?.mark = when (side) { 0 -> 1; -1 -> 2; 1 -> 3; else -> 0 }
                if (on != null && p.area == 0) { val a = IntArray(2); on.getLocationInWindow(a); val y = a[1] + e.y; if (y < px(150)) home.scrollBy(0, -px(6)) else if (y > root.height - px(170)) home.scrollBy(0, px(6)) }
            }
            DragEvent.ACTION_DRAG_EXITED -> on?.mark = 0
            DragEvent.ACTION_DROP -> { on?.mark = 0; ui.post { if (side == 9) cellMenu(x.from, x.view.cell) else keep(Layout.drop(cells(), x.from, p, side, getString(R.string.p_folder))) } }
            DragEvent.ACTION_DRAG_ENDED -> { x.view.alpha = 1f; on?.mark = 0 }
        }
        return true
    }

    private fun menu(title: String, l: List<Pair<String, () -> Unit>>) { Win(this).setTitle(title).setItems(l.map { it.first }.toTypedArray()) { _, i -> l[i].second() }.show() }

    private fun cellMenu(p: Pos, c: Cell) {
        if (!c.folder) return appMenu(c.keys[0], true)
        menu(c.name!!.ifEmpty { getString(R.string.p_folder) }, listOf(getString(R.string.open) to { folder(p) }, getString(R.string.p_rename) to { rename(p) }, getString(R.string.p_remove) to { change { l -> l.filter { it.keys != c.keys && it != cells()[p.area].getOrNull(p.index) } } }))
    }
    private fun rename(p: Pos) { val c = cells()[p.area].getOrNull(p.index) ?: return; input(getString(R.string.p_rename), c.name.orEmpty()) { n -> closeAll(); keep(cells().mapIndexed { a, l -> l.mapIndexed { i, x -> if (a == p.area && i == p.index) x.copy(name = n) else x } }) } }

    private fun appMenu(key: String, placed: Boolean, pull: Pos? = null) {
        val a = byKey[key] ?: return; val all = cells(); val l = ArrayList<Pair<String, () -> Unit>>()
        l += getString(R.string.open) to { open(key, null) }
        if (pull != null) l += getString(R.string.p_pull) to { closeAll(); keep(all.mapIndexed { i, x -> if (i == pull.area) Layout.pull(x, pull.index, key) else x }) }
        if (all[0].none { key in it.keys }) l += getString(R.string.p_add_home) to { keep(listOf(Layout.add(all[0], key), all[1])) }
        if (all[1].none { key in it.keys } && all[1].size < Layout.DOCK) l += getString(R.string.p_add_dock) to { keep(listOf(all[0], Layout.add(all[1], key))) }
        if (placed) l += getString(R.string.p_off_home) to { closeAll(); change { Layout.remove(it, key) } }
        val locked = key in prefs.locked
        l += getString(if (locked) R.string.unlock else R.string.lock) to { if (prefs.pin == null) pinMenu { prefs.lock(key, true) } else Pin.guard(this) { prefs.lock(key, !locked); build() } }
        l += getString(R.string.hide) to { Pin.guard(this) { prefs.hide(key, a.title); closeAll(); build() } }
        l += getString(R.string.app_info) to { go { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.pkg}"))) } }
        l += getString(R.string.uninstall) to { go { @Suppress("DEPRECATION") startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${a.pkg}"))) } }
        menu(a.title, l)
    }

    private fun screenMenu() = menu(getString(R.string.app_name), listOf(getString(R.string.p_widget) to { pickWidget() }, getString(R.string.wallpaper) to { wallMenu() }, getString(R.string.wall_next) to { walls.next() }, getString(R.string.launcher_settings) to { settings() }))

    private fun widgetMenu(n: Int) {
        val l = prefs.widgets; val (id, h) = l.getOrNull(n) ?: return
        fun put(x: List<Pair<Int, Int>>) { prefs.widgets = x; build() }
        fun tall(by: Int) = put(l.toMutableList().apply { this[n] = id to (h + by).coerceIn(48, 560) })
        fun step(by: Int) = put(l.toMutableList().apply { add(n + by, removeAt(n)) })
        val m = ArrayList<Pair<String, () -> Unit>>()
        m += getString(R.string.p_taller) to { tall(40) }; m += getString(R.string.p_shorter) to { tall(-40) }
        if (n > 0) m += getString(R.string.p_up) to { step(-1) }
        if (n < l.size - 1) m += getString(R.string.p_down) to { step(1) }
        m += getString(R.string.p_remove) to { widgets.drop(id); put(l - l[n]) }
        menu(widgets.manager.getAppWidgetInfo(id)?.loadLabel(packageManager).orEmpty(), m)
    }
    private fun pickWidget() {
        val l = widgets.all().map { i -> val app = runCatching { packageManager.getApplicationInfo(i.provider.packageName, 0).loadLabel(packageManager).toString() }.getOrDefault(""); val n = i.loadLabel(packageManager).orEmpty(); (if (app == n || app.isEmpty()) n else "$app: $n") to i }.sortedBy { Find.fold(it.first) }
        menu(getString(R.string.p_widget), l.map { (n, i) -> n to { closeAll(); widgets.add(i) } })
    }

    // gest w górę otwiera menu Start, w dół pasek powiadomień
    private val fling by lazy { GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
        override fun onFling(a: MotionEvent?, b: MotionEvent, vx: Float, vy: Float): Boolean {
            if (a == null || abs(vy) < abs(vx) * 1.5f || abs(b.y - a.y) < px(60)) return false
            if (vy < 0 && low) start(false) else if (vy > 0 && high) shade()
            return false
        }
    }) }
    private var low = false; private var high = false
    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        if (ready && over.isEmpty()) { if (e.actionMasked == MotionEvent.ACTION_DOWN) { low = !home.canScrollVertically(1); high = !home.canScrollVertically(-1) }; fling.onTouchEvent(e) }
        return super.dispatchTouchEvent(e)
    }
    @SuppressLint("WrongConstant", "PrivateApi") private fun shade() { runCatching { Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(getSystemService("statusbar")) } }

    // ---------- okna ----------

    /** Okno nad ekranem głównym z przyciemnieniem; place ustawia je przy każdej zmianie marginesów i klawiatury. */
    private fun sheet(v: View, place: (FrameLayout.LayoutParams) -> Unit): View {
        val back = FrameLayout(this).apply { setBackgroundColor(if (Look.dark) 0x66000000 else 0x33101828); isClickable = true }
        back.addView(v, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)); v.isClickable = true; v.clipToOutline = true
        val put = { place(v.layoutParams as FrameLayout.LayoutParams); v.requestLayout() }
        back.tag = put; put(); back.setOnClickListener { close(back) }
        root.addView(back, MATCH_PARENT, MATCH_PARENT); over += back
        back.alpha = 0f; back.animate().alpha(1f).setDuration(140).start(); v.translationY = px(36).toFloat(); v.animate().translationY(0f).setDuration(180).start()
        return back
    }
    private fun close(v: View) {
        if (!over.remove(v)) return
        keyboard(false); v.animate().alpha(0f).setDuration(120).withEndAction { root.removeView(v) }.start()
    }
    private fun closeAll() { for (v in over.toList()) close(v) }
    private fun keyboard(on: Boolean, v: View = root) { val m = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager; if (on) { v.requestFocus(); v.postDelayed({ m.showSoftInput(v, 0) }, 120) } else m.hideSoftInputFromWindow(root.windowToken, 0) }
    /** tło okna: tapeta motywu, ta sama co w oknach Menu Start */
    private fun sheetBack(w: Int, h: Int, r: Int): Drawable = androidRound(Look.wall(w, h), r)
    private fun androidRound(b: Bitmap, r: Int): Drawable = object : BitmapDrawable(resources, b) {
        private val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG).apply { shader = android.graphics.BitmapShader(b, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP) }
        private val m = android.graphics.Matrix(); private val box = android.graphics.RectF()
        override fun draw(c: android.graphics.Canvas) { box.set(bounds); m.setScale(box.width() / b.width, box.height() / b.height); p.shader.setLocalMatrix(m); c.drawRoundRect(box, r * d, r * d, p) }
        override fun getOutline(o: android.graphics.Outline) = o.setRoundRect(bounds, r * d)
    }

    private fun field(hint: String) = EditText(this).apply { this.hint = hint; textSize = 16f; setTextColor(Look.ink); setHintTextColor(Look.dim); background = null; setSingleLine(); setPadding(px(10), 0, px(4), 0) }

    private fun input(title: String, old: String, done: (String) -> Unit) {
        val e = EditText(this).apply { setText(old); setSelection(old.length); setTextColor(Look.ink); setSingleLine(); inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES; imeOptions = EditorInfo.IME_ACTION_DONE }
        var w: AlertDialog? = null
        val f = { val s = e.text.toString().trim(); w?.dismiss(); if (s.isNotEmpty()) done(s) }
        e.setOnEditorActionListener { _, _, _ -> f(); true }
        w = Win(this).setTitle(title).setView(FrameLayout(this).apply { setPadding(px(20), px(6), px(20), 0); addView(e) }).setPositiveButton(android.R.string.ok) { _, _ -> f() }.setNegativeButton(android.R.string.cancel, null).create()
        w.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE); w.show(); e.requestFocus()
    }

    /** Menu Start jak na Windows: po lewej lista programów, po prawej skróty, na dole wyszukiwarka. Przy wpisywaniu lista zajmuje całą szerokość. */
    private fun start(type: Boolean) {
        if (over.isNotEmpty()) return
        var list: List<Any> = emptyList()
        val rows = object : BaseAdapter() {
            override fun getCount() = list.size
            override fun getItem(i: Int) = list[i]
            override fun getItemId(i: Int) = i.toLong()
            override fun getViewTypeCount() = 2
            override fun getItemViewType(i: Int) = if (list[i] is Prog) 0 else 1
            override fun getView(i: Int, old: View?, parent: ViewGroup): View = when (val x = list[i]) {
                is Prog -> (old as? LinearLayout ?: line(28)).apply { (getChildAt(0) as ImageView).setImageBitmap(x.icon); (getChildAt(1) as TextView).text = x.title }
                is Person -> (old as? LinearLayout ?: line(22)).apply { mark(R.drawable.i_person); (getChildAt(1) as TextView).text = x.name; more(if (x.phone) R.drawable.i_phone else 0) { call(x) } }
                else -> { val p = x as Pair<*, *>; (old as? LinearLayout ?: line(22)).apply { mark(p.first as Int); (getChildAt(1) as TextView).text = p.second as String; more(0) {} } }
            }
            private fun LinearLayout.mark(r: Int) = (getChildAt(0) as ImageView).run { setImageResource(r); imageTintList = ColorStateList.valueOf(Look.accent) }
            private fun LinearLayout.more(r: Int, f: () -> Unit) { while (childCount > 2) removeViewAt(2); if (r != 0) addView(image(r, Look.accent).apply { setPadding(px(10), px(10), px(10), px(10)); background = touch(null, 21 * d); contentDescription = getString(R.string.p_call); setOnClickListener { f() } }, at(px(42), px(42))) }
        }
        val panel = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(px(8), px(8), px(8), px(8)); background = sheetBack(240, 380, 22) }
        val left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = plate(if (Look.dark) Look.alpha(Look.tile, 0xD8) else 0xF2FFFFFF.toInt(), 14 * d); setPadding(px(4), px(6), px(4), px(8)) }
        val right = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(px(8), px(6), 0, 0) }
        val find = field(getString(R.string.search)).apply { contentDescription = getString(R.string.p_search); imeOptions = EditorInfo.IME_ACTION_GO or EditorInfo.IME_FLAG_NO_EXTRACT_UI; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS }
        fun tap(x: Any, v: View?) { when (x) { is Prog -> open(x.key, v); is Person -> go { startActivity(Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.getLookupUri(x.id, x.look))) }; is Pair<*, *> -> if (x.first == R.drawable.i_person) requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 42) else web(find.text.toString()) } }
        fun search() {
            val raw = find.text.toString().trim(); val q = Find.fold(raw); val hidden = prefs.hidden
            val shown = apps.filter { it.key !in hidden }
            list = if (q.isEmpty()) shown else shown.map { it to Find.rank(it.fold, q) }.filter { it.second >= 0 }.sortedBy { it.second }.map { it.first } + people(raw) +
                listOfNotNull((R.drawable.i_person to getString(R.string.p_contacts)).takeIf { checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED }, R.drawable.i_web to getString(R.string.p_web, raw))
            right.visibility = if (q.isEmpty() && insets.bottom < px(160)) View.VISIBLE else View.GONE
            rows.notifyDataSetChanged()
        }
        again2 = ::search
        find.addTextChangedListener(object : TextWatcher { override fun afterTextChanged(s: Editable?) = search(); override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}; override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {} })
        find.setOnEditorActionListener { _, _, _ -> if (find.text.isNotBlank()) list.firstOrNull()?.let { tap(it, null) }; true }
        left.addView(ListView(this).apply {
            adapter = rows; divider = null; isVerticalScrollBarEnabled = false; isFastScrollEnabled = true; selector = touch(null, 12 * d)
            setOnItemClickListener { _, v, i, _ -> tap(list[i], v) }
            setOnItemLongClickListener { _, _, i, _ -> (list[i] as? Prog)?.let { x -> appMenu(x.key, cells().any { l -> l.any { x.key in it.keys } }); true } ?: false }
        }, at(MATCH_PARENT, 0, 1f))
        left.addView(View(this).apply { setBackgroundColor(if (Look.dark) 0xFF263147.toInt() else 0xFFE1E6EE.toInt()) }, at(MATCH_PARENT, maxOf(1, px(1))))
        left.addView(LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; background = plate(0, 12 * d, Look.accent, px(2)); setPadding(px(12), 0, px(6), 0); addView(image(R.drawable.i_search, Look.accent), at(px(20), px(20))); addView(find, at(0, MATCH_PARENT, 1f)) },
            at(MATCH_PARENT, px(46), top = 8).apply { marginStart = px(4); marginEnd = px(4) })
        fun link(r: Int, t: Int, f: () -> Unit) = right.addView(line(20).apply { (getChildAt(0) as ImageView).run { setImageResource(r); imageTintList = ColorStateList.valueOf(Look.accent) }; (getChildAt(1) as TextView).run { setText(t); textSize = 13f; maxLines = 2 }; setPadding(px(8), 0, px(4), 0); background = touch(null, 10 * d); setOnClickListener { f() } }, at(MATCH_PARENT, px(44)))
        fun act(i: Intent) = go { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        link(R.drawable.i_photo, R.string.p_photos) { act(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_GALLERY)) }
        link(R.drawable.i_camera, R.string.p_camera) { act(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) }
        link(R.drawable.i_person, R.string.p_people) { act(Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI)) }
        link(R.drawable.i_calendar, R.string.p_calendar) { calendar() }
        link(R.drawable.i_down, R.string.p_downloads) { act(Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS)) }
        right.addView(View(this).apply { setBackgroundColor(Look.alpha(Look.dim, 60)) }, at(MATCH_PARENT, maxOf(1, px(1)), top = 6))
        link(R.drawable.i_wifi, R.string.network) { act(Intent(Settings.ACTION_WIFI_SETTINGS)) }
        link(R.drawable.i_gear, R.string.p_phone_settings) { act(Intent(Settings.ACTION_SETTINGS)) }
        link(R.drawable.i_more, R.string.more_paker) { act(packageManager.getLaunchIntentForPackage("io.github.jkusa87art.pakermenedzer") ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://pakersoft.com/"))) }
        right.addView(View(this), at(1, 0, 1f))
        right.addView(LinearLayout(this).apply { gravity = Gravity.CENTER; background = touch(plate(card, 12 * d), 12 * d); addView(image(R.drawable.i_tune, Look.accent), at(px(18), px(18), end = 6)); addView(text(getString(R.string.p_look), 13)); isFocusable = true; setOnClickListener { closeAll(); settings() } }, at(MATCH_PARENT, px(46)))
        panel.addView(left, at(0, MATCH_PARENT, 1.55f)); panel.addView(right, at(0, MATCH_PARENT, 1f))
        sheet(panel) { p ->
            val typing = insets.bottom > px(160)
            p.gravity = Gravity.BOTTOM; p.height = minOf(px(620), root.height.coerceAtLeast(px(500)) - insets.top - px(20) - if (typing) insets.bottom else insets.bottom + px(84))
            p.setMargins(insets.left + px(10), 0, insets.right + px(10), if (typing) insets.bottom + px(6) else maxOf(insets.bottom, px(14)) + px(78))
            right.visibility = if (typing || find.text.isNotEmpty()) View.GONE else View.VISIBLE
        }
        search(); if (type) keyboard(true, find)
    }
    private var again2: (() -> Unit)? = null

    private fun line(icon: Int) = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; minimumHeight = px(46); setPadding(px(10), px(4), px(6), px(4)); addView(ImageView(context), at(px(icon), px(icon), end = 10)); addView(text("", 15, Look.ink, 2), at(0, WRAP_CONTENT, 1f)) }
    private fun web(q: String) = go { startActivity(Intent(Intent.ACTION_WEB_SEARCH).putExtra(android.app.SearchManager.QUERY, q).takeIf { it.resolveActivity(packageManager) != null } ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(q)))) }

    private fun people(q: String): List<Person> {
        if (q.length < 2 || checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return emptyList()
        return runCatching {
            val c = ContactsContract.Contacts.CONTENT_FILTER_URI.buildUpon().appendPath(q).build()
            contentResolver.query(c, arrayOf("_id", "lookup", "display_name", "has_phone_number"), null, null, null)!!.use { r -> ArrayList<Person>().apply { while (r.moveToNext() && size < 5) add(Person(r.getString(2) ?: continue, r.getLong(0), r.getString(1), r.getInt(3) != 0)) } }
        }.onFailure { Log.w("Launcher", "kontakty: $it") }.getOrDefault(emptyList())
    }
    /** Otwiera telefon z wpisanym numerem. Dzwoni dopiero użytkownik. */
    private fun call(p: Person) {
        val n = runCatching { contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, arrayOf("data1"), "contact_id = ?", arrayOf("${p.id}"), "is_super_primary DESC, is_primary DESC")!!.use { r -> ArrayList<String>().apply { while (r.moveToNext()) r.getString(0)?.let(::add) } } }.getOrDefault(emptyList()).distinctBy { it.filter(Char::isDigit).takeLast(9) }
        fun dial(x: String) = go { startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", x, null))) }
        if (n.size > 1) menu(p.name, n.map { x -> x to { dial(x) } }) else n.firstOrNull()?.let(::dial)
    }

    private fun folder(p: Pos) {
        val c = Layout.shown(cells()[p.area], ::here).firstOrNull { it.index == p.index }?.value ?: return
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(px(14), px(16), px(14), px(14)); background = sheetBack(260, 220, 24) }
        box.addView(text(c.name!!.ifEmpty { getString(R.string.p_folder) }, 18).apply { typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setOnClickListener { rename(p) } }, at(MATCH_PARENT, WRAP_CONTENT))
        val grid = Grid(this, 4, px(6), 1.15f)
        for (k in c.keys) { val x = byKey[k] ?: continue; grid.addView(Ico(this, Cell(listOf(k)), x.title.removeSuffix(" by Paker"), listOf(x.icon), true).apply { locked = k in prefs.locked; count = if (prefs.sp.getBoolean("dots", true)) Dots.now[x.pkg] ?: 0 else 0; background = touch(plate(card, 14 * d), 14 * d); setOnClickListener { open(k, this) }; setOnLongClickListener { appMenu(k, true, p); true } }) }
        box.addView(ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(grid, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)) }, at(MATCH_PARENT, WRAP_CONTENT, top = 14))
        val cell = (minOf(resources.displayMetrics.widthPixels - px(24), px(460)) - px(46)) / 4 * 1.15f
        val rows = ((c.keys.size + 3) / 4).coerceAtMost(4)
        sheet(box) { l -> l.width = minOf(resources.displayMetrics.widthPixels - px(24), px(460)); l.height = (rows * (cell + px(6))).toInt() + px(72); l.gravity = Gravity.CENTER }
    }

    // ---------- ustawienia ----------

    private fun section(b: LinearLayout, t: Int) = b.addView(text(getString(t), 14).apply { typeface = Typeface.DEFAULT_BOLD }, at(MATCH_PARENT, WRAP_CONTENT, top = 18))
    private fun button(t: String, on: Boolean, f: () -> Unit) = text(t, 14, if (on) Look.onAccent else Look.ink, 2).apply { gravity = Gravity.CENTER; setPadding(px(6), px(4), px(6), px(4)); minimumHeight = px(42); background = touch(plate(if (on) Look.accent else card, 12 * d), 12 * d); isFocusable = true; setOnClickListener { f() } }
    private fun choice(b: LinearLayout, l: List<String>, now: Int, pick: (Int) -> Unit) = b.addView(LinearLayout(this).apply { l.forEachIndexed { i, t -> addView(button(t, i == now) { pick(i) }, at(0, MATCH_PARENT, 1f, end = if (i < l.size - 1) 8 else 0)) } }, at(MATCH_PARENT, px(44), top = 8))
    private fun row(b: LinearLayout, t: String, v: String = "", f: () -> Unit) = b.addView(LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(px(14), px(8), px(14), px(8)); minimumHeight = px(48); background = touch(plate(card, 12 * d), 12 * d); isFocusable = true; addView(text(t, 15, Look.ink, 2), at(0, WRAP_CONTENT, 1f, end = 10)); if (v.isNotEmpty()) addView(text(v, 14, Look.accent, 2).apply { gravity = Gravity.END }, at(WRAP_CONTENT, WRAP_CONTENT)); setOnClickListener { f() } }, at(MATCH_PARENT, WRAP_CONTENT, top = 6))
    private fun onOff(v: Boolean) = getString(if (v) R.string.on else R.string.off)

    /** Po zmianie wyglądu ekran powstaje od nowa, a ustawienia zostają otwarte. */
    private fun redo() { again3 = true; restart() }

    private fun settings() = Pin.guard(this) { showSettings() }
    private fun showSettings() {
        closeAll()
        val b = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(px(14), px(14), px(14), px(20)) }
        b.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; addView(image(R.drawable.ic_launcher, null), at(px(44), px(44), end = 10))
            addView(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; addView(text(getString(R.string.app_name), 20).apply { typeface = Typeface.DEFAULT_BOLD }); addView(text("${BuildConfig.VERSION_NAME} · pakersoft.com", 12, Look.dim), at(WRAP_CONTENT, WRAP_CONTENT, top = 3)) }, at(0, WRAP_CONTENT, 1f))
            addView(image(R.drawable.i_close).apply { setPadding(px(10), px(10), px(10), px(10)); background = touch(null, 22 * d); contentDescription = getString(android.R.string.cancel); setOnClickListener { closeAll() } }, at(px(44), px(44)))
        }, at(MATCH_PARENT, WRAP_CONTENT))
        section(b, R.string.mode); choice(b, listOf(R.string.m_system, R.string.m_light, R.string.m_dark).map(::getString), prefs.mode) { prefs.mode = it; redo() }
        section(b, R.string.theme)
        b.addView(Grid(this, 3, px(8), .62f).apply {
            for (i in 0..5) addView(FrameLayout(context).apply {
                val (x, y) = Look.pair(i, Look.dark); val a = Look.accentOf(i, prefs.color, Look.dark)
                background = touch(android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR, intArrayOf(x, y)).apply { cornerRadius = 12 * d; setStroke(px(if (i == prefs.skin) 3 else 1), if (i == prefs.skin) a else Look.alpha(Look.dim, 70)) }, 12 * d)
                addView(ImageView(context).apply { setImageDrawable(StartMark(a)) }, FrameLayout.LayoutParams(px(20), px(20), Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = px(13) })
                addView(text(getString(Look.NAMES[i]), 13, Look.ink, 1).apply { gravity = Gravity.CENTER }, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM).apply { bottomMargin = px(9) })
                isFocusable = true; contentDescription = getString(Look.NAMES[i]); setOnClickListener { prefs.skin = i; redo() }
            })
        }, at(MATCH_PARENT, WRAP_CONTENT, top = 8))
        if (prefs.skin == 0) { section(b, R.string.color); b.addView(LinearLayout(this).apply { for (i in 0..4) addView(View(context).apply { background = touch(plate(Look.accentOf(0, i, Look.dark), 20 * d, Look.ink, if (i == prefs.color) px(3) else 0), 20 * d); contentDescription = getString(Look.COLORS[i]); isFocusable = true; setOnClickListener { prefs.color = i; redo() } }, at(px(40), px(40), end = 14)) }, at(MATCH_PARENT, WRAP_CONTENT, top = 8)) }
        section(b, R.string.p_look)
        row(b, getString(R.string.wallpaper), getString(WALLS.firstOrNull { it.first == prefs.wall }?.second ?: R.string.wall_photos)) { wallMenu() }
        if (prefs.wall == 0 || prefs.wall == 3) { val t = listOf(5, 15, 60, 1440); val n = listOf(R.string.min_5, R.string.min_15, R.string.hour_1, R.string.day_1).map(::getString)
            row(b, getString(R.string.wall_every), n.getOrElse(t.indexOf(prefs.minutes)) { "" }) { menu(getString(R.string.wall_every), n.mapIndexed { i, s -> s to { prefs.minutes = t[i]; walls.changed(); showSettings() } }) } }
        row(b, getString(R.string.glass), "${prefs.glass}%") { menu(getString(R.string.glass), (0..10).map { i -> "${i * 10}%" to { prefs.glass = i * 10; build(); showSettings() } }) }
        row(b, getString(R.string.frost), onOff(prefs.frost)) { prefs.frost = !prefs.frost; walls.again(); showSettings() }
        row(b, getString(R.string.weather), when (val w = sky.weather) { null, "off" -> getString(R.string.off); "here" -> getString(R.string.on); else -> w.split(';').getOrElse(2) { "" } }) { closeAll(); weatherMenu() }
        section(b, R.string.tabs)
        row(b, getString(R.string.tabs), onOff(Tabs.on(this))) { Tabs.turn(this, !Tabs.on(this)); showTabs(); showSettings() }
        if (Tabs.on(this)) row(b, getString(R.string.t_over), onOff(Tabs.allowed(this))) { Tabs.permit(this) }
        section(b, R.string.app_list)
        row(b, getString(R.string.p_widget)) { pickWidget() }
        val dots = Dots.on(this) && prefs.sp.getBoolean("dots", true)
        row(b, getString(R.string.p_dots), onOff(dots)) { if (Dots.on(this)) { prefs.sp.edit().putBoolean("dots", !dots).apply(); dots(); showSettings() } else askDots() }
        row(b, getString(R.string.pin_lock), onOff(prefs.pin != null)) { pinMenu {} }
        val hidden = prefs.hiddenNames()
        row(b, getString(R.string.hidden), "${hidden.size}") { if (hidden.isNotEmpty()) menu(getString(R.string.hidden_pick), hidden.map { (k, n) -> n to { prefs.show(k); build(); showSettings() } }) }
        section(b, R.string.launcher_settings)
        if (!HomeActivity.isHome(this)) row(b, getString(R.string.p_home_set)) { if (!askHome(1)) say(getString(R.string.c_fail)) }
        row(b, getString(R.string.kind), getString(R.string.k_phone)) { kindMenu() }
        row(b, getString(R.string.language), prefs.lang?.let { Locale(it).getDisplayLanguage(Locale(it)) } ?: getString(R.string.language_system)) { language { redo() } }
        row(b, getString(R.string.backup_save)) { Backup.save(this, prefs) }
        row(b, getString(R.string.backup_load)) { Backup.load(this, prefs) { restart() } }
        row(b, getString(R.string.reset)) { Win(this).setMessage(R.string.reset_ask).setPositiveButton(R.string.reset) { _, _ -> prefs.resetLayout(); prefs.home = null; prefs.dock = null; closeAll(); load() }.setNegativeButton(android.R.string.cancel, null).show() }
        row(b, getString(R.string.up_check)) { closeAll(); update.check(true) }
        row(b, getString(R.string.feedback)) { go { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://pakersoft.com/feedback/index.html#app=launcher&version=${BuildConfig.VERSION_NAME}&platform=Android&lang=${if (Locale.getDefault().language == "pl") "pl" else "en"}"))) } }
        row(b, getString(R.string.about)) { Win(this).setTitle("${getString(R.string.app_name)} ${BuildConfig.VERSION_NAME}").setMessage(getString(R.string.about_text) + "\n\n${getString(R.string.weather)}: MET Norway (CC BY 4.0), Wikipedia").setPositiveButton(android.R.string.ok, null).show() }
        val s = ScrollView(this).apply { isVerticalScrollBarEnabled = false; background = sheetBack(240, 440, 24); addView(b) }
        sheet(s) { l -> l.width = minOf(resources.displayMetrics.widthPixels - px(20), px(560)); l.gravity = Gravity.CENTER_HORIZONTAL; l.topMargin = insets.top + px(10); l.bottomMargin = maxOf(insets.bottom, px(10)) + px(6) }
    }

    private fun wallMenu() = menu(getString(R.string.wallpaper), WALLS.map { (n, t) -> getString(t) to {
        if (n == 3) go { @Suppress("DEPRECATION") startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true), 43) }
        else { prefs.wall = n; walls.changed(); if (over.isNotEmpty()) showSettings() }
    } })

    private fun askDots() { Win(this).setTitle(R.string.p_dots).setMessage(R.string.p_dots_how).setNegativeButton(android.R.string.cancel, null).setNeutralButton(R.string.app_info) { _, _ -> go { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) } }
        .setPositiveButton(android.R.string.ok) { _, _ ->
            val one = Intent("android.settings.NOTIFICATION_LISTENER_DETAIL_SETTINGS").putExtra("android.provider.extra.NOTIFICATION_LISTENER_COMPONENT_NAME", Dots.name(this).flattenToString())
            if (Build.VERSION.SDK_INT < 30 || runCatching { startActivity(one) }.isFailure) go { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        }.show() }

    private fun pinMenu(then: () -> Unit) {
        val w = Win(this).setTitle(R.string.pin_lock).setMessage(R.string.p_pin).setNegativeButton(android.R.string.cancel, null).setPositiveButton(R.string.pin_set) { _, _ -> Pin.setNew(this) { then(); build(); if (over.isNotEmpty()) showSettings() } }
        if (prefs.pin != null) w.setNeutralButton(R.string.pin_off) { _, _ -> prefs.pin = null; prefs.sp.edit().remove("locked").apply(); build(); if (over.isNotEmpty()) showSettings() }
        w.show()
    }

    private fun language(done: () -> Unit) {
        val k = "en pl de fr es it pt nl cs sk uk ru tr zh".split(' ')
        menu(getString(R.string.language), listOf(getString(R.string.language_system) to { prefs.lang = null; done() }) + k.map { c -> Locale(c).let { l -> l.getDisplayLanguage(l).replaceFirstChar { it.titlecase(l) } } to { prefs.lang = c; done() } })
    }

    /** Pierwsze uruchomienie: animowana ikona, język i rodzaj urządzenia. */
    private fun welcome() {
        val b = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(px(22), px(22), px(22), px(22)); background = sheetBack(240, 380, 24) }
        b.addView(ImageView(this).apply { val a = runCatching { ImageDecoder.decodeDrawable(ImageDecoder.createSource(resources, R.raw.ikona)) }.getOrNull(); if (a != null) setImageDrawable(a) else setImageResource(R.drawable.ic_launcher); (a as? AnimatedImageDrawable)?.run { repeatCount = AnimatedImageDrawable.REPEAT_INFINITE; start() } }, at(px(132), px(132)))
        b.addView(text(getString(R.string.app_name), 24).apply { typeface = Typeface.DEFAULT_BOLD }, at(WRAP_CONTENT, WRAP_CONTENT, top = 12))
        b.addView(text(getString(R.string.p_welcome), 15, Look.dim, 8).apply { gravity = Gravity.CENTER; setLineSpacing(px(3).toFloat(), 1f) }, at(MATCH_PARENT, WRAP_CONTENT, top = 10))
        row(b, getString(R.string.language), prefs.lang?.let { Locale(it).getDisplayLanguage(Locale(it)) } ?: getString(R.string.language_system)) { language { restart() } }
        row(b, getString(R.string.kind), getString(R.string.k_phone)) { kindMenu() }
        fun end() { prefs.dev.edit().putBoolean("welcome", true).apply(); if (Device.saved(this) == null) Device.save(this, Kind.PHONE); closeAll() }
        b.addView(button(getString(R.string.p_home_set), true) { end(); if (!askHome(1)) say(getString(R.string.c_fail)) }, at(MATCH_PARENT, px(48), top = 16))
        b.addView(button(getString(R.string.later), false) { end() }, at(MATCH_PARENT, px(44), top = 8))
        sheet(b) { l -> l.width = minOf(resources.displayMetrics.widthPixels - px(28), px(460)); l.height = WRAP_CONTENT; l.gravity = Gravity.CENTER }.setOnClickListener(null)
    }

    private fun bring(u: Uri) = Pin.guard(this) { Backup.ask(this, prefs, u) { restart() } }

    override fun onRequestPermissionsResult(code: Int, names: Array<out String>, r: IntArray) {
        super.onRequestPermissionsResult(code, names, r)
        if (r.firstOrNull() != PackageManager.PERMISSION_GRANTED) return
        if (code == 41) setSky("here") else if (code == 42) again2?.invoke()
    }

    @Deprecated("Deprecated in Java") override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(code, result, data)
        if (code == Widgets.BIND || code == Widgets.SETUP) return widgets.result(code, result == RESULT_OK)
        if (code == 43 && result == RESULT_OK && data != null) return ownPhotos(data.clipData?.let { c -> (0 until c.itemCount).map { c.getItemAt(it).uri } } ?: listOfNotNull(data.data))
        val u = data?.data ?: return
        if (code == Backup.SAVE) Backup.write(this, prefs, u) else if (code == Backup.LOAD) Backup.ask(this, prefs, u) { restart() }
    }

    /** Wybrane zdjęcia zostają w programie w rozmiarze ekranu, więc nie potrzebuje on dostępu do galerii. */
    private fun ownPhotos(l: List<Uri>) {
        if (l.isEmpty() || work.isShutdown) return
        val max = maxOf(root.width, root.height).coerceAtLeast(1600)
        work.execute {
            val dir = File(filesDir, "own").apply { mkdirs() }; val old = dir.listFiles().orEmpty().toList(); val stamp = System.currentTimeMillis(); var n = 0
            for (u in l.take(20)) runCatching {
                val b = ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, u)) { dec, i, _ -> dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE; val k = max / maxOf(1, minOf(i.size.width, i.size.height) * 2).toFloat(); if (k < 1) dec.setTargetSize((i.size.width * k * 2).toInt().coerceIn(1, i.size.width), (i.size.height * k * 2).toInt().coerceIn(1, i.size.height)) }
                File(dir, "$stamp-${"%02d".format(Locale.ROOT, n)}.jpg").outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }; b.recycle(); n++
            }.onFailure { Log.w("Launcher", "własne zdjęcie: $it") }
            ui.post { if (isDestroyed) return@post; if (n > 0) { old.forEach { it.delete() }; prefs.wall = 3; walls.changed() } else say(getString(R.string.c_fail)); if (over.isNotEmpty()) showSettings() }
        }
    }

    companion object { private var again3 = false // ustawienia otwarte przed zmianą wyglądu
        private val WALLS = listOf(0 to R.string.wall_photos, 4 to R.string.wall_theme, 3 to R.string.p_wall_pick, 2 to R.string.wall_black) }
}
