package io.github.jkusa87art.launcher.car

import android.Manifest
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.speech.RecognizerIntent
import android.text.InputType
import android.text.TextUtils
import android.text.format.DateFormat
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import io.github.jkusa87art.launcher.Base
import io.github.jkusa87art.launcher.BuildConfig
import io.github.jkusa87art.launcher.Device
import io.github.jkusa87art.launcher.Look
import io.github.jkusa87art.launcher.R
import io.github.jkusa87art.launcher.Update
import io.github.jkusa87art.launcher.WallView
import io.github.jkusa87art.launcher.Wallpapers
import io.github.jkusa87art.launcher.Win
import io.github.jkusa87art.launcher.tabs.Strip
import io.github.jkusa87art.launcher.tabs.Tabs
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/** Aplikacja z menu: „pakiet/aktywność”, nazwa i ikona. */
@android.annotation.TargetApi(28)
class Prog(val key: String, val label: String, val icon: Drawable) { val pkg get() = key.substringBefore('/') }

@android.annotation.TargetApi(28)
class CarActivity : Base() {
    private lateinit var car: Prefs
    private lateinit var wall: WallView
    private lateinit var walls: Wallpapers
    private lateinit var weather: Weather
    private lateinit var sky: LinearLayout
    private lateinit var root: LinearLayout
    private lateinit var clock: TextView
    private lateinit var date: TextView
    private var apps: List<Prog> = emptyList()
    private val byKey = HashMap<String, Prog>()
    private val ui = Handler(Looper.getMainLooper())
    private val work = Executors.newSingleThreadExecutor()
    private var front = false
    private var box: AlertDialog? = null
    private var starting = false

    private val time = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { showTime(); if (front) { update.tick(); weather.tick() } } }
    private val packages = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { ui.removeCallbacks(again); ui.postDelayed(again, 700) } }
    private val again = Runnable { load() }

    override fun onCreate(b: Bundle?) {
        setTheme(R.style.Car)
        super.onCreate(b)
        prefs = io.github.jkusa87art.launcher.Prefs(this); car = Prefs(this); Look.load(prefs, true)
        update = Update(this); sky = LinearLayout(this); weather = Weather(this, car) { showSky() }
        root = LinearLayout(this); wall = WallView(this)
        val all = FrameLayout(this).apply { addView(wall, MATCH_PARENT, MATCH_PARENT); addView(root, MATCH_PARENT, MATCH_PARENT) }
        root.setOnApplyWindowInsetsListener { v, i ->
            @Suppress("DEPRECATION") v.setPadding(i.systemWindowInsetLeft + u(if (car.guard) 92 else 20), i.systemWindowInsetTop + u(10), i.systemWindowInsetRight + u(16), i.systemWindowInsetBottom + u(10)); i
        }
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        setContentView(all)
        walls = Wallpapers(this, prefs, wall) {}
        build()
        registerReceiver(time, IntentFilter().apply { addAction(Intent.ACTION_TIME_TICK); addAction(Intent.ACTION_TIME_CHANGED); addAction(Intent.ACTION_TIMEZONE_CHANGED) })
        registerReceiver(packages, IntentFilter().apply { addAction(Intent.ACTION_PACKAGE_ADDED); addAction(Intent.ACTION_PACKAGE_REMOVED); addAction(Intent.ACTION_PACKAGE_CHANGED); addDataScheme("package") })
        load()
        moved()
        if (BuildConfig.DEBUG) test(intent)
    }

    override fun onStart() { super.onStart(); Strip.hide(); if (Tabs.now != 0) { Tabs.now = 0; if (apps.isNotEmpty()) build() }; walls.start() }
    override fun onStop() { walls.stop(); if (Tabs.now == 0) Tabs.now = -1; if (!isChangingConfigurations) Strip.show(this); super.onStop() }
    override fun onTrimMemory(level: Int) { super.onTrimMemory(level); if (level >= TRIM_MEMORY_UI_HIDDEN) walls.drop() }


    override fun onNewIntent(i: Intent) { super.onNewIntent(i); if (BuildConfig.DEBUG) test(i) }
    /** Tylko wersja debug, do prób na emulatorze. */
    private fun test(i: Intent) { Pair2.of(i.getStringExtra("set"))?.let { p -> ui.postDelayed({ open(p, i.getIntExtra("way", 1)) }, 500) }
        i.getIntExtra("tab", -1).let { n -> if (n >= 0) ui.postDelayed({ Tabs.open(this, n) }, 500) }
        i.getStringExtra("boot")?.let { k -> ui.postDelayed({ car.auto = true; car.before = k; car.dev.edit().remove("carBoot").apply(); boot(true) }, 2000) }
    }

    override fun onResume() { super.onResume(); front = true; showTime(); update.back(); update.tick(); weather.tick() }
    override fun onPause() { front = false; super.onPause() }
    override fun onDestroy() { box?.dismiss(); update.close(); work.shutdown(); ui.removeCallbacksAndMessages(null); unregisterReceiver(time); unregisterReceiver(packages); super.onDestroy() }
    override fun onConfigurationChanged(c: Configuration) { super.onConfigurationChanged(c); build() }
    @Deprecated("Deprecated in Java") override fun onBackPressed() {} // to jest ekran główny

    /** Ustawienia z poprzedniego, osobnego Launchera do samochodu: raz, przy pierwszym uruchomieniu. */
    private fun moved() {
        if (car.dev.getBoolean("moved", false) || !Device.oldCar(this)) return
        val old = runCatching { contentResolver.call(Uri.parse("content://${Device.OLD_CAR}.ustawienia"), "wszystko", null, null) }.getOrNull() ?: return // stara wersja jeszcze tego nie umie
        car.dev.edit().putBoolean("moved", true).putBoolean("guessed", true).apply()
        val e = car.sp.edit()
        for (k in old.keySet()) @Suppress("DEPRECATION") when (val v = old.get(k)) { is Boolean -> e.putBoolean(k, v); is Int -> e.putInt(k, v); is String -> if (k == "lang") prefs.lang = v else e.putString(k, v) }
        e.commit(); Log.i("CarLauncher", "ustawienia przeniesione: ${old.size()}")
        box = Win(this).setMessage(R.string.car_old).setNegativeButton(R.string.later, null).setPositiveButton(R.string.uninstall) { _, _ -> go { @Suppress("DEPRECATION") startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${Device.OLD_CAR}"))) } }
            .setOnDismissListener { box = null; if (old.containsKey("lang")) restart() else build() }.show()
    }

    override fun calm() = front && box == null && !starting

    /** Miara zależna od ekranu: radia mają bardzo różne rozdzielczości i gęstości, a przyciski mają być zawsze duże. */
    private fun u(n: Int): Int { val m = resources.displayMetrics; return (n * minOf(m.heightPixels / 480f, m.widthPixels / 1000f)).toInt() }
    private fun text(s: CharSequence, size: Int, color: Int = Color.WHITE, lines: Int = 1) = TextView(this).apply {
        text = s; setTextColor(color); setTextSize(TypedValue.COMPLEX_UNIT_PX, u(size).toFloat()); maxLines = lines; ellipsize = TextUtils.TruncateAt.END; includeFontPadding = false
    }
    private fun plate(color: Int, r: Int) = RippleDrawable(ColorStateList.valueOf(0x55FFFFFF), GradientDrawable().apply { setColor(color); cornerRadius = u(r).toFloat(); setStroke(maxOf(1, u(1)), 0x26FFFFFF) }, null)
    private fun plateColor(a: Int) = Look.alpha(Look.mix(Look.tile, Color.WHITE, .10f), a)
    private fun box(w: Int, h: Int, weight: Float = 0f, end: Int = 0, top: Int = 0) = LinearLayout.LayoutParams(w, h, weight).apply { marginEnd = u(end); topMargin = u(top) }

    private fun load() {
        if (work.isShutdown) return
        work.execute {
            @Suppress("DEPRECATION")
            val l = packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0).filter { it.activityInfo.packageName != packageName }
                .map { Prog("${it.activityInfo.packageName}/${it.activityInfo.name}", it.loadLabel(packageManager).toString(), it.loadIcon(packageManager)) }
                .sortedWith(compareBy({ Known.rank(it.pkg) }, { it.label.lowercase() }))
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                apps = l; byKey.clear(); l.forEach { byKey[it.key] = it }
                if (!car.seeded && l.isNotEmpty()) car.sets = Known.starter(l.asReversed().associate { it.pkg to it.key })
                if (car.before == null && !car.dev.getBoolean("guessed", false)) { car.dev.edit().putBoolean("guessed", true).apply(); car.before = l.firstOrNull { it.pkg.startsWith("pl.neptis.yanosik") }?.key }
                Tabs.forget(); Tabs.seed(this, l.map { it.key }); build(); boot()
            }
        }
    }

    // ---------- ekran ----------

    private fun build() {
        root.removeAllViews(); root.requestApplyInsets()
        val side = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        clock = text("", 78).apply { typeface = android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL) }
        date = text("", 20, 0xFFD5DEE8.toInt(), 2)
        side.addView(clock); side.addView(date, box(MATCH_PARENT, WRAP_CONTENT, top = 6))
        sky = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        side.addView(sky, box(MATCH_PARENT, WRAP_CONTENT, top = 12))
        side.addView(View(this), box(1, 0, 1f))
        val last = car.last?.takeIf { it.left in byKey && it.right in byKey }
        if (last != null) side.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL; background = plate(Look.accent, 18); setPadding(u(18), 0, u(14), 0)
            addView(text(getString(R.string.c_resume), 24, Look.onAccent).apply { typeface = android.graphics.Typeface.DEFAULT_BOLD })
            addView(text(name(last), 16, Look.onAccent, 1), box(MATCH_PARENT, WRAP_CONTENT, top = 4))
            setOnClickListener { open(last) }
        }, box(MATCH_PARENT, u(92)))
        side.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER; background = plate(plateColor(0x90), 18)
            addView(ImageView(this@CarActivity).apply { setImageResource(R.drawable.i_gear); imageTintList = ColorStateList.valueOf(Color.WHITE) }, box(u(26), u(26), end = 10))
            addView(text(getString(R.string.c_settings), 19))
            setOnClickListener { settings() }
        }, box(MATCH_PARENT, u(60), top = 12))
        if (Tabs.on(this)) root.addView(Tabs.bar(this, true, pick = { Tabs.tap(this, it) }, hold = { Tabs.edit(this, it) { build() } }, add = { Tabs.add(this, apps.map { it.key to it.label }) { build() } }), box(WRAP_CONTENT, MATCH_PARENT, end = 16))
        root.addView(side, box(u(250), MATCH_PARENT, end = 22))

        val main = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        if (car.maps && apps.any { it.pkg == Known.MAPS }) main.addView(mapsRow(), box(MATCH_PARENT, u(54), end = 0).apply { bottomMargin = u(12) })
        main.addView(text(getString(R.string.c_two), 20, 0xFFD5DEE8.toInt()), box(WRAP_CONTENT, WRAP_CONTENT))
        main.addView(strip { row ->
            for (p in car.sets) { val a = byKey[p.left] ?: continue; val b = byKey[p.right] ?: continue; row.addView(pairTile(p, a, b), box(u(210), MATCH_PARENT, end = 14)) }
            row.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; background = plate(plateColor(0x66), 22)
                addView(text("+", 52).apply { gravity = Gravity.CENTER }); addView(text(getString(R.string.c_add), 17, 0xFFD5DEE8.toInt(), 2).apply { gravity = Gravity.CENTER })
                setOnClickListener { add() }
            }, box(u(140), MATCH_PARENT))
        }, box(MATCH_PARENT, 0, 1.12f, top = 10))
        main.addView(text(getString(R.string.c_one), 20, 0xFFD5DEE8.toInt()), box(WRAP_CONTENT, WRAP_CONTENT, top = 14))
        main.addView(strip { row -> for (a in apps) row.addView(appTile(a), box(u(118), MATCH_PARENT, end = 8)) }, box(MATCH_PARENT, 0, 0.8f, top = 10))
        root.addView(main, box(0, MATCH_PARENT, 1f))
        showTime(); showSky()
    }

    /** Wyszukiwanie w Mapach Google: wpisane, powiedziane albo jednym dotknięciem. */
    private fun mapsRow() = LinearLayout(this).apply {
        fun chip(icon: Int, label: String?, color: Int, f: () -> Unit) = LinearLayout(context).apply {
            gravity = Gravity.CENTER; background = plate(color, 27); setPadding(u(16), 0, u(16), 0)
            if (icon != 0) addView(ImageView(context).apply { setImageResource(icon); imageTintList = ColorStateList.valueOf(Color.WHITE) }, box(u(24), u(24), end = if (label == null) 0 else 10))
            if (label != null) addView(text(label, 17))
            setOnClickListener { f() }
        }
        addView(chip(R.drawable.i_search, getString(R.string.c_search), plateColor(0xB3)) { input(getString(R.string.c_search), "", false) { find(it) } }.apply { gravity = Gravity.CENTER_VERTICAL }, box(u(270), MATCH_PARENT, end = 8))
        addView(chip(R.drawable.i_mic, null, plateColor(0xB3)) { voice() }.apply { contentDescription = getString(R.string.c_speak) }, box(u(58), MATCH_PARENT, end = 8))
        addView(strip { row ->
            row.addView(chip(R.drawable.i_home, getString(R.string.c_home_place), plateColor(0xB3)) { car.home?.let(::drive) ?: homeAddress() }.apply { setOnLongClickListener { homeAddress(); true } }, box(WRAP_CONTENT, MATCH_PARENT, end = 8))
            for (s in listOf(R.string.c_fuel, R.string.c_parking, R.string.c_food, R.string.c_hotels, R.string.c_atm, R.string.c_pharmacy, R.string.c_shops)) { val n = getString(s); row.addView(chip(0, n, plateColor(0x80)) { find(n) }, box(WRAP_CONTENT, MATCH_PARENT, end = 8)) }
        }, box(0, MATCH_PARENT, 1f))
    }
    private fun maps(u: String) = go { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u)).setPackage(Known.MAPS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    private fun find(q: String) = maps("geo:0,0?q=" + Uri.encode(q))
    private fun drive(q: String) = maps("google.navigation:q=" + Uri.encode(q))
    private fun homeAddress() = input(getString(R.string.c_home_ask), car.home.orEmpty(), true) { car.home = it.ifEmpty { null }; if (it.isNotEmpty()) say(getString(R.string.c_home_saved)) }
    private fun voice() {
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, resources.configuration.locales[0].toLanguageTag()).putExtra(RecognizerIntent.EXTRA_PROMPT, getString(R.string.c_search))
        @Suppress("DEPRECATION") runCatching { startActivityForResult(i, 7) }.onFailure { say(getString(R.string.c_no_voice)) }
    }
    @Deprecated("Deprecated in Java")
    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(code, result, data)
        if (code == 7 && result == RESULT_OK) data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.takeIf { it.isNotBlank() }?.let(::find)
    }

    /** Pogoda pod zegarem: teraz i trzy następne dni. Zanim użytkownik wybierze miejsce, jest tu tylko przycisk. */
    private fun showSky() {
        sky.removeAllViews(); sky.setOnClickListener(null); sky.isClickable = false
        val w = car.weather; if (w == "off") return
        fun icon(r: Int) = ImageView(this).apply { setImageResource(r) }
        val f = weather.now
        if (w == null) sky.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER; background = plate(plateColor(0x90), 18); addView(icon(R.drawable.w_part), box(u(28), u(28), end = 10)); addView(text(getString(R.string.c_weather), 18))
            setOnClickListener { weatherMenu() }
        }, box(MATCH_PARENT, u(52)))
        if (f == null) return
        sky.setOnClickListener { weatherMenu() }
        sky.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(icon(Sky.icon(f.code)), box(u(46), u(46), end = 10)); addView(text(Sky.degrees(f.temp, weather.fahrenheit), 38), box(WRAP_CONTENT, WRAP_CONTENT, end = 12))
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL; addView(text(getString(Sky.text(f.code)), 15, Color.WHITE, 2))
                w!!.split(';').getOrNull(2)?.let { addView(text(it, 14, 0xFFB9C6D3.toInt())) }
            }, box(0, WRAP_CONTENT, 1f))
        })
        val l = resources.configuration.locales[0]; val day = java.text.SimpleDateFormat("EEE", l)
        sky.addView(LinearLayout(this).apply {
            for (d in f.days.drop(1)) addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                addView(text(day.format(Date(d.at)), 13, 0xFFB9C6D3.toInt()), box(WRAP_CONTENT, WRAP_CONTENT)); addView(icon(Sky.icon(d.code)), box(u(26), u(26), top = 3))
                addView(text("${Sky.degrees(d.high, weather.fahrenheit)} / ${Sky.degrees(d.low, weather.fahrenheit)}", 14), box(WRAP_CONTENT, WRAP_CONTENT, top = 3))
            }, box(0, WRAP_CONTENT, 1f))
        }, box(MATCH_PARENT, WRAP_CONTENT, top = 8))
    }

    private fun weatherMenu() = ask(getString(R.string.c_weather), listOf(R.string.c_weather_here, R.string.c_city, R.string.c_weather_off).map(::getString)) { i ->
        when (i) {
            0 -> if (weather.allowed()) setWeather("here") else requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), 8)
            1 -> input(getString(R.string.c_city), "", false) { city(it) }
            else -> setWeather("off")
        }
    }
    private fun setWeather(w: String) { car.weather = w; weather.changed() }
    override fun onRequestPermissionsResult(code: Int, names: Array<String>, r: IntArray) { super.onRequestPermissionsResult(code, names, r); if (code == 8 && r.firstOrNull() == PackageManager.PERMISSION_GRANTED) setWeather("here") }
    private fun city(name: String) {
        val l = resources.configuration.locales[0].language
        if (!work.isShutdown) work.execute {
            val p = Weather.find(l, name)
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                if (p.isNullOrEmpty()) say(getString(R.string.c_city_none))
                else ask(getString(R.string.c_city), p.map { if (it.about.isEmpty()) it.name else "${it.name} · ${it.about}" }) { i -> setWeather(String.format(Locale.ROOT, "%.2f;%.2f;%s", p[i].lat, p[i].lon, p[i].name.replace(';', ' '))) }
            }
        }
    }

    private fun strip(fill: (LinearLayout) -> Unit) = HorizontalScrollView(this).apply {
        isHorizontalScrollBarEnabled = false; isFillViewport = true
        addView(LinearLayout(this@CarActivity).also(fill), FrameLayout.LayoutParams(WRAP_CONTENT, MATCH_PARENT))
    }

    private fun pairTile(p: Pair2, a: Prog, b: Prog) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; background = plate(plateColor(0xB3), 22); setPadding(u(10), u(8), u(10), u(8))
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER
            addView(ImageView(context).apply { setImageDrawable(a.icon.constantState?.newDrawable(resources) ?: a.icon) }, box(u(76), u(76), end = 10))
            addView(View(context).apply { setBackgroundColor(0x66FFFFFF) }, box(maxOf(1, u(2)), u(64), end = 10))
            addView(ImageView(context).apply { setImageDrawable(b.icon.constantState?.newDrawable(resources) ?: b.icon) }, box(u(76), u(76)))
        })
        addView(text(name(p), 18, Color.WHITE, 2).apply { gravity = Gravity.CENTER }, box(MATCH_PARENT, WRAP_CONTENT, top = 10))
        contentDescription = name(p)
        setOnClickListener { open(p) }
        setOnLongClickListener { edit(p); true }
    }

    private fun appTile(a: Prog) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; background = plate(plateColor(0x80), 18); setPadding(u(6), u(6), u(6), u(6))
        addView(ImageView(context).apply { setImageDrawable(a.icon) }, box(u(66), u(66)))
        addView(text(short(a.label), 15, Color.WHITE, 2).apply { gravity = Gravity.CENTER }, box(MATCH_PARENT, WRAP_CONTENT, top = 6))
        contentDescription = a.label
        setOnClickListener { go { startActivity(Split.app(a.key).apply { removeFlags(Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT) }) } }
    }

    private fun short(s: String) = s.removeSuffix(" by Paker")
    private fun name(p: Pair2) = "${short(byKey[p.left]?.label ?: "?")} + ${short(byKey[p.right]?.label ?: "?")}"

    private fun showTime() {
        val now = Date(); val l = resources.configuration.locales[0]
        clock.text = java.text.SimpleDateFormat(if (DateFormat.is24HourFormat(this)) "HH:mm" else "h:mm", l).format(now)
        date.text = java.text.SimpleDateFormat(DateFormat.getBestDateTimePattern(l, "EEEEdMMMM"), l).format(now)
    }

    // ---------- otwieranie ----------

    private fun go(f: () -> Unit) { runCatching(f).onFailure { Log.w("CarLauncher", "start: $it"); say(getString(R.string.c_fail)) } }
    private fun open(p: Pair2, way: Int = car.way) {
        if (!Split.works) say(getString(R.string.c_old))
        car.last = p
        go { Split.open(applicationContext.takeIf { !front } ?: this, p, way) }
        ui.postDelayed({ if (!isDestroyed) build() }, 1500) // przycisk „Wznów” z nowym zestawem
    }

    /** Raz po każdym uruchomieniu urządzenia: najpierw aplikacja w tle, potem ostatni zestaw. */
    private fun boot(force: Boolean = false) {
        val n = Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT, 0)
        if (car.dev.getInt("carBoot", -1) == n) return
        car.dev.edit().putInt("carBoot", n).apply()
        val p = car.last ?: car.sets.firstOrNull() ?: return
        if (!car.auto || !force && SystemClock.elapsedRealtime() > 300_000 || p.left !in byKey || p.right !in byKey) return
        starting = true
        box = Win(this).setTitle(R.string.c_soon).setMessage(name(p)).setNegativeButton(android.R.string.cancel, null).setOnDismissListener { box = null; starting = false; ui.removeCallbacks(run) }.show()
        run = Runnable {
            box?.setOnDismissListener(null); box?.dismiss(); box = null; starting = false
            val first = car.before?.takeIf { Settings.canDrawOverlays(this) && it in byKey && it != p.left && it != p.right }
            if (first == null) open(p) else { go { startActivity(Split.app(first)) }; ui.postDelayed({ open(p) }, 6000) }
        }
        ui.postDelayed(run, 4000)
    }
    private var run = Runnable {}

    // ---------- okna ----------

    private fun say(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
    private fun ask(title: String, items: List<String>, pick: (Int) -> Unit) {
        box?.dismiss()
        box = Win(this).setTitle(title).setItems(items.toTypedArray()) { _, i -> box = null; pick(i) }.setNegativeButton(android.R.string.cancel, null).setOnDismissListener { if (it === box) box = null }.show()
    }
    private fun input(title: String, old: String, empty: Boolean, done: (String) -> Unit) {
        box?.dismiss()
        val e = EditText(this).apply { setText(old); setSelection(old.length); inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS; imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI }
        val f = { val s = e.text.toString().trim(); box?.dismiss(); if (s.isNotEmpty() || empty) done(s) }
        e.setOnEditorActionListener { _, _, _ -> f(); true }
        box = Win(this).setTitle(title).setView(FrameLayout(this).apply { setPadding(u(20), u(6), u(20), 0); addView(e) }).setPositiveButton(android.R.string.ok) { _, _ -> f() }
            .setNegativeButton(android.R.string.cancel, null).setOnDismissListener { if (it === box) box = null }.create()
        box!!.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE); box!!.show(); e.requestFocus()
    }
    private fun add() = ask(getString(R.string.c_pick_left), apps.map { it.label }) { l ->
        val rest = apps.filter { it.key != apps[l].key }; val left = apps[l].key
        ask(getString(R.string.c_pick_right), rest.map { it.label }) { r -> car.sets = car.sets + Pair2(left, rest[r].key); build() }
    }
    private fun edit(p: Pair2) = ask(name(p), listOf(R.string.c_first, R.string.c_swap, R.string.c_remove).map(::getString)) { i ->
        val l = car.sets
        car.sets = when (i) { 0 -> listOf(p) + (l - p); 1 -> l.map { if (it == p) p.swap() else it }; else -> l - p }
        build()
    }

    private fun settings() {
        val on = getString(R.string.c_on); val off = getString(R.string.c_off)
        val l = ArrayList<Pair<String, () -> Unit>>()
        l += getString(R.string.c_guard, if (car.guard) on else off) to { car.guard = !car.guard; build(); settings() }
        l += "${getString(R.string.tabs)}: ${if (Tabs.on(this)) on else off}" to { Tabs.turn(this, !Tabs.on(this)); build(); settings() }
        if (Tabs.on(this)) l += "${getString(R.string.t_over)}: ${if (Tabs.allowed(this)) on else off}" to { Tabs.permit(this) }
        l += getString(R.string.c_auto, if (car.auto) on else off) to { car.auto = !car.auto; if (car.auto && car.before != null && !Settings.canDrawOverlays(this)) overlay() else settings() }
        l += getString(R.string.c_before, car.before?.let { byKey[it]?.label } ?: off) to { ask(getString(R.string.c_before, ""), listOf(off) + apps.map { it.label }) { i -> car.before = if (i == 0) null else apps[i - 1].key; if (car.auto && i > 0 && !Settings.canDrawOverlays(this)) overlay() else settings() } }
        l += getString(R.string.c_way, car.way) to { car.way = car.way % 3 + 1; settings() }
        l += getString(R.string.c_weather) to { weatherMenu() }
        l += getString(R.string.c_maps_row, if (car.maps) on else off) to { car.maps = !car.maps; build(); settings() }
        l += getString(R.string.c_home_ask) to { homeAddress() }
        l += getString(R.string.c_home) to { if (!askHome(6)) say(getString(R.string.c_fail)) }
        l += getString(R.string.c_system) to { go { startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
        l += lookRows()
        val walls4 = listOf(0 to R.string.wall_photos, 1 to R.string.wall_drawn, 4 to R.string.wall_theme)
        l += "${getString(R.string.wallpaper)}: ${getString((walls4.firstOrNull { it.first == prefs.wall } ?: walls4[2]).second)}" to { ask(getString(R.string.wallpaper), walls4.map { getString(it.second) }) { i -> prefs.wall = walls4[i].first; walls.changed() } }
        l += getString(R.string.c_language) to { language() }
        l += getString(R.string.c_up_check) to { update.check(true) }
        l += getString(R.string.c_feedback) to { go { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://pakersoft.com/feedback/index.html#app=launcher&version=${BuildConfig.VERSION_NAME}&platform=android&lang=${if (resources.configuration.locales[0].language == "pl") "pl" else "en"}"))) } }
        ask("${getString(R.string.app_name)} ${BuildConfig.VERSION_NAME}", l.map { it.first }) { l[it].second() }
    }

    private fun overlay() {
        box?.dismiss()
        box = Win(this).setMessage(R.string.c_overlay).setNegativeButton(android.R.string.cancel, null).setPositiveButton(android.R.string.ok) { _, _ ->
            go { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }.setOnDismissListener { if (it === box) box = null }.show()
    }

    private fun language() {
        val k = "en pl de fr es it pt nl cs sk uk ru tr zh".split(' ')
        ask(getString(R.string.c_language), listOf(getString(R.string.c_language_system)) + k.map { c -> Locale(c).let { it.getDisplayLanguage(it).replaceFirstChar(Char::uppercase) } }) { i -> prefs.lang = if (i == 0) null else k[i - 1]; restart() }
    }
}
