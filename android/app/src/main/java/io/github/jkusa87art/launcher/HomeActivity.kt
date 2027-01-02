package io.github.jkusa87art.launcher

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.media.tv.TvInputManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.format.DateFormat
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import io.github.jkusa87art.launcher.tabs.Tabs
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/** Ekran główny na telewizor. Na telefonie i w samochodzie [Factory] otwiera zamiast niego inny ekran. */
class HomeActivity : Base() {
    lateinit var walls: Wallpapers
    lateinit var weather: Weather
    private lateinit var hello: LinearLayout
    private lateinit var skies: List<TextView>
    private var greeting = false
    private var slept = 0L
    private var woke = 0L
    private lateinit var rows: Rows
    private lateinit var list: LinearLayout
    private lateinit var clock: TextView
    private lateinit var date: TextView
    private lateinit var net: TextView
    private val ui = Handler(Looper.getMainLooper())
    private val work = Executors.newSingleThreadExecutor()
    private val d by lazy { resources.displayMetrics.density }
    private val strips = ArrayList<Pair<Row, LinearLayout>>()
    private val last = HashMap<Row, String>()
    private var focusKey: String? = null
    private var focusRow = Row.WATCH
    var apps: Map<Row, List<Item>> = emptyMap(); private set
    private var turn = 0
    private lateinit var top: View
    /** zakładki po lewej: pilotem w lewo z pierwszego kafelka */
    private lateinit var side: FrameLayout
    private lateinit var wall: WallView
    private var auto = false // czeka na uruchomienie po włączeniu telewizora
    private var tries = 0
    private var idle = false
    private var swallow = false
    private val rest = Runnable { rest(true) }
    private val bye = Runnable { bye() }
    /** Telewizor zwykle tylko usypia, więc wybudzenie po co najmniej pół minuty też jest włączeniem. */
    private val screen = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val now = SystemClock.elapsedRealtime()
            if (i.action == Intent.ACTION_SCREEN_OFF) { slept = now; return }
            if (slept > 0 && now - slept > SLEEP) woke = now
            slept = 0
            if (hasWindowFocus()) wake()
        }
    }

    private val time = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = showTime() }
    private val packages = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { ui.removeCallbacks(again); ui.postDelayed(again, 600) } }
    private val again = Runnable { reload() }
    private val tv = object : TvInputManager.TvInputCallback() {
        override fun onInputStateChanged(id: String, state: Int) = later()
        override fun onInputAdded(id: String) = later()
        override fun onInputRemoved(id: String) = later()
        private fun later() { ui.removeCallbacks(again); ui.postDelayed(again, 600) }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        prefs = Prefs(this); Look.load(prefs, true)
        if (!Device.all && !Device.isTv(this) && !prefs.dev.getBoolean("tv", false)) return phone()
        val root = FrameLayout(this).apply { clipChildren = false }
        val wall = WallView(this)
        root.addView(wall, MATCH_PARENT, MATCH_PARENT)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; clipChildren = false; clipToPadding = false }
        rows = Rows(this).apply { setPadding(0, px(96), 0, px(40)); addView(list, MATCH_PARENT, WRAP_CONTENT) }
        root.addView(rows, MATCH_PARENT, MATCH_PARENT)
        side = FrameLayout(this).apply { clipChildren = false }; root.addView(side, FrameLayout.LayoutParams(px(92), MATCH_PARENT).apply { setMargins(px(24), px(54), 0, px(20)) })
        // górna belka przewija się razem z rzędami, więc nic na siebie nie nachodzi
        clock = text(34f, Color.WHITE); date = text(14f, 0xFFDCE4F0.toInt()); net = text(13f, ORANGE)
        val sky = text(14f, Color.WHITE); val sky2 = text(20f, Color.WHITE); skies = listOf(sky, sky2)
        net.setPadding(0, 0, px(10), 0)
        val day = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; addView(net); addView(date) } // jeden wiersz, żeby zostało miejsce na pogodę
        val right = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.END; addView(clock, WRAP_CONTENT, WRAP_CONTENT); addView(day, WRAP_CONTENT, WRAP_CONTENT); addView(sky, WRAP_CONTENT, WRAP_CONTENT) }
        val credit = text(10f, 0xB3FFFFFF.toInt()).apply { maxLines = 1; gravity = Gravity.START }
        top = FrameLayout(this).apply {
            addView(credit, FrameLayout.LayoutParams(px(420), WRAP_CONTENT, Gravity.START or Gravity.TOP))
            addView(right, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.END or Gravity.TOP))
        }
        root.addView(top, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { setMargins(px(48), px(24), px(48), 0) })
        rows.viewTreeObserver.addOnScrollChangedListener {
            if (!idle && !greeting) place()
            if (prefs.frost) for ((_, s) in strips) for (k in 0 until s.childCount) (s.getChildAt(k) as Tile).moved()
        }
        hello = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; alpha = 0f; visibility = View.GONE; setBackgroundColor(0x66060C18)
            addView(text(44f, Color.WHITE).apply { gravity = Gravity.CENTER; typeface = android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL) })
            addView(text(18f, 0xFFDCE4F0.toInt()).apply { gravity = Gravity.CENTER; setPadding(0, px(6), 0, px(14)) }); addView(sky2, WRAP_CONTENT, WRAP_CONTENT)
        }
        root.addView(hello, MATCH_PARENT, MATCH_PARENT)
        this.wall = wall; wall.frame = ::glass
        setContentView(root)
        walls = Wallpapers(this, prefs, wall) { credit.text = it }
        val f = IntentFilter().apply { addAction(Intent.ACTION_PACKAGE_ADDED); addAction(Intent.ACTION_PACKAGE_REMOVED); addAction(Intent.ACTION_PACKAGE_CHANGED); addDataScheme("package") }
        registerReceiver(packages, f)
        runCatching { (getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager)?.registerCallback(tv, ui) }
        update = Update(this)
        registerReceiver(screen, IntentFilter().apply { addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON) })
        weather = Weather(this, prefs) { t, icon -> for (v in skies) sky(v, t, icon) }
        ready = true
        val boot = justBooted() // zawsze zapisujemy ten start, żeby nie zadziałał drugi raz
        auto = prefs.auto != null && b == null && (boot || intent.getBooleanExtra(WOKE, false))
        if (b == null && (boot || BuildConfig.DEBUG && intent.getBooleanExtra("hello", false))) greet()
        reload()
        intent.takeIf { it.action == IMPORT }?.data?.let { load(it) }
    }

    private fun sky(v: TextView, t: String, icon: Int) {
        v.visibility = if (t.isEmpty()) View.GONE else View.VISIBLE
        v.text = t; val s = (v.textSize * 1.35f).toInt()
        v.setCompoundDrawablesRelative(if (icon == 0) null else getDrawable(icon)?.apply { setBounds(0, 0, s, s) }, null, null, null)
        v.compoundDrawablePadding = px(6); v.gravity = Gravity.CENTER_VERTICAL or Gravity.END
    }

    /** Ekran bywa gotowy, zanim system powie o wybudzeniu, dlatego sprawdzamy obie kolejności. */
    private fun wake() {
        val now = SystemClock.elapsedRealtime()
        if (slept > 0 && now - slept > SLEEP && (getSystemService(Context.POWER_SERVICE) as android.os.PowerManager).isInteractive) { slept = 0; woke = now }
        if (woke > 0 && now - woke < 15_000) greet()
    }

    /** Powitanie na tle tapety, potem płynnie pojawiają się kafelki. Dowolny przycisk skraca. Nie ma go, gdy zaraz ma się uruchomić wybrana aplikacja. */
    private fun greet() {
        woke = 0
        if (!prefs.hello || !prefs.asked && !isHome(this) || prefs.auto != null || greeting) return
        if (idle) rest(false)
        greeting = true; android.util.Log.i("Launcher", "powitanie")
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        (hello.getChildAt(0) as TextView).setText(if (hour in 5..11) R.string.hello_morning else if (hour in 12..17) R.string.hello_day else R.string.hello_evening)
        (hello.getChildAt(1) as TextView).text = today()
        rows.animate().cancel(); rows.alpha = 0f; top.alpha = 0f; side.animate().cancel(); side.alpha = 0f
        hello.visibility = View.VISIBLE; hello.animate().alpha(1f).setDuration(500).start()
        ui.removeCallbacks(bye); ui.postDelayed(bye, 4_000)
    }
    private fun bye() {
        if (!greeting) return
        greeting = false; ui.removeCallbacks(bye)
        hello.animate().alpha(0f).setDuration(450).withEndAction { if (!greeting) hello.visibility = View.GONE }.start()
        rows.animate().alpha(1f).setDuration(450).start(); side.animate().alpha(1f).setDuration(450).start(); place()
    }
    private fun today(): String {
        val l = Locale.getDefault(); val now = Date()
        return "${DateFormat.getTimeFormat(this).format(now)}  ·  ${SimpleDateFormat(DateFormat.getBestDateTimePattern(l, "EEEEdMMMM"), l).format(now)}"
    }

    private var ready = false
    private fun place() { top.translationX = 0f; top.translationY = -rows.scrollY.toFloat(); top.alpha = (1 - rows.scrollY / (60 * d)).coerceIn(0f, 1f) }

    /** Pierwsze uruchomienie po starcie telewizora (raz na każdy start). */
    private fun justBooted(): Boolean {
        val n = if (Build.VERSION.SDK_INT >= 24) Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT, 0).toLong() else (System.currentTimeMillis() - SystemClock.elapsedRealtime()) / 60_000
        if (prefs.dev.getLong("boot", -1) == n) return false
        prefs.dev.edit().putLong("boot", n).remove(Update.AT).remove(Update.TRIED).apply() // po włączeniu telewizora od razu szukamy nowej wersji
        return SystemClock.elapsedRealtime() < 300_000
    }

    /** Aplikacja albo wejście wybrane przez użytkownika. Aplikacji dajemy do 10 s na połączenie z siecią; dowolny przycisk przerywa. */
    private val runAuto = object : Runnable {
        override fun run() {
            if (!auto) return
            val item = apps.values.flatten().firstOrNull { it.key == prefs.auto } ?: return
            if (item.pkg != null && !online() && tries++ < 10) { ui.postDelayed(this, 1000); return }
            auto = false; tap(item)
        }
    }

    fun tap(i: Item) { if (i.locked) Pin.guard(this) { i.open() } else i.open() }

    /** Telefon albo tablet z Androidem 8 lub starszym: mówimy wprost, że tu nie zadziała, i przestajemy zgłaszać się jako ekran główny. */
    private fun phone() {
        val home = ComponentName(this, "io.github.jkusa87art.launcher.Home")
        packageManager.setComponentEnabledSetting(home, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        fun button(t: Int, f: () -> Unit) = android.widget.Button(this).apply { setText(t); isAllCaps = false; setOnClickListener { f() } }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(px(28), px(28), px(28), px(28)); setBackgroundColor(0xFF0E1626.toInt())
            addView(android.widget.ImageView(context).apply { setImageResource(R.drawable.ic_launcher) }, px(120), px(120))
            addView(TextView(context).apply { setText(R.string.app_name); textSize = 22f; setTextColor(Color.WHITE); gravity = Gravity.CENTER })
            addView(TextView(context).apply { setText(R.string.phone_text); textSize = 16f; setTextColor(0xFFDCE4F0.toInt()); gravity = Gravity.CENTER; setPadding(0, px(14), 0, px(20)) })
            addView(button(R.string.uninstall) { @Suppress("DEPRECATION") launch(Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName"))) })
            addView(button(R.string.phone_tv) {
                prefs.dev.edit().putBoolean("tv", true).apply()
                packageManager.setComponentEnabledSetting(home, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP); recreate()
            })
        }
        setContentView(box)
    }

    override fun onResume() { super.onResume(); seen = SystemClock.elapsedRealtime(); if (ready) awake() }
    override fun onWindowFocusChanged(on: Boolean) { super.onWindowFocusChanged(on); if (on && ready) wake(); if (on && ready) ui.postDelayed({ if (hasWindowFocus()) update.back() }, 500) }
    override fun calm() = hasWindowFocus() && !idle && !greeting && !auto && !asking && question?.isShowing != true
    private var asking = false // zaraz pojawi się pytanie o przycisk Home
    private var question: android.app.Dialog? = null
    /** Nowa przezroczystość ramek bez przeładowania listy. */
    fun glass() { Tile.glass = prefs.glass; for ((_, s) in strips) for (k in 0 until s.childCount) s.getChildAt(k).invalidate() }
    override fun onPause() { ui.removeCallbacks(rest); super.onPause() }
    fun awake() {
        if (idle) rest(false)
        ui.removeCallbacks(rest)
        val ms = if (BuildConfig.DEBUG && intent.getBooleanExtra("idle", false)) 4000L else prefs.idle * 60_000L
        if (ms > 0) ui.postDelayed(rest, ms)
    }

    /** Bezczynność: zostaje tapeta i zegar, który co minutę zmienia miejsce, żeby obraz nie wypalał się na ekranie. */
    private fun rest(on: Boolean) {
        if (on && !hasWindowFocus()) { ui.postDelayed(rest, 60_000); return }
        idle = on
        rows.animate().alpha(if (on) 0f else 1f).setDuration(if (on) 900 else 150).start()
        side.animate().alpha(if (on) 0f else 1f).setDuration(if (on) 900 else 150).start()
        if (on) drift() else place()
    }
    private fun drift() {
        top.alpha = 1f
        top.translationY = (Math.random() * (rows.height - top.height - 60 * d)).toFloat().coerceAtLeast(0f)
        top.translationX = -(Math.random() * rows.width * .5).toFloat()
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (!ready) return super.dispatchKeyEvent(e)
        if (e.action == KeyEvent.ACTION_DOWN) {
            auto = false
            if (greeting) { swallow = true; bye(); awake(); return true }
            if (idle) { swallow = true; awake(); return true } // pierwszy przycisk tylko pokazuje kafelki
            awake()
        }
        if (swallow) { if (e.action == KeyEvent.ACTION_UP) swallow = false; return true }
        return super.dispatchKeyEvent(e)
    }
    override fun dispatchTouchEvent(e: MotionEvent): Boolean { if (ready) { auto = false; awake() }; return super.dispatchTouchEvent(e) }

    private fun load(u: Uri) = Pin.guard(this) { Backup.ask(this, prefs, u) { restart() } }

    fun ask(permission: String, code: Int) = requestPermissions(arrayOf(permission), code)
    override fun onRequestPermissionsResult(code: Int, names: Array<out String>, r: IntArray) {
        if (r.firstOrNull() != PackageManager.PERMISSION_GRANTED) { Toast.makeText(this, R.string.cannot_open, Toast.LENGTH_LONG).show(); return }
        if (code == 21) Dialogs.ownPhotos(this) else if (code == 22) Dialogs.watchNext(this)
    }

    fun px(v: Int) = (v * d).toInt()
    private fun text(size: Float, col: Int) = TextView(this).apply { setTextColor(col); textSize = size; setShadowLayer(6f, 0f, 1f, 0xCC000000.toInt()); gravity = Gravity.END }

    @Deprecated("Deprecated in Java") override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        if (code == 1 && !isHome(this)) Dialogs.homeButton(this, true) // telewizor nie pozwolił: proponujemy drugi sposób
        val u = data?.data ?: return
        if (code == Backup.SAVE) Backup.write(this, prefs, u) else if (code == Backup.LOAD) Backup.ask(this, prefs, u) { restart() }
    }

    override fun onStart() {
        super.onStart()
        if (!ready) return
        HomeKey.visiting = false
        registerReceiver(time, IntentFilter().apply { addAction(Intent.ACTION_TIME_TICK); addAction(Intent.ACTION_TIME_CHANGED); addAction(Intent.ACTION_TIMEZONE_CHANGED) })
        showTime(); walls.start()
        wake()
        if (!prefs.asked && !isHome(this) && !HomeKey.enabled(this)) { prefs.asked = true; asking = true; ui.postDelayed({ asking = false; if (!isFinishing) question = Dialogs.homeButton(this) }, 900) }
    }

    override fun onStop() { if (ready) { unregisterReceiver(time); walls.stop(); bye() }; super.onStop() }
    override fun onTrimMemory(level: Int) { super.onTrimMemory(level); if (ready && level >= TRIM_MEMORY_UI_HIDDEN) walls.drop() }
    override fun onDestroy() {
        if (ready) { unregisterReceiver(packages); unregisterReceiver(screen); update.close() }
        ui.removeCallbacksAndMessages(null)
        runCatching { (getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager)?.unregisterCallback(tv) }
        work.shutdown(); super.onDestroy()
    }

    /** Home naciśnięty na ekranie głównym: powrót na początek. */
    override fun onNewIntent(i: Intent) {
        super.onNewIntent(i)
        if (!ready) return
        if (i.action == IMPORT) i.data?.let { load(it) }
        if (i.getBooleanExtra(WOKE, false)) { auto = prefs.auto != null; tries = 0; ui.removeCallbacks(runAuto); ui.postDelayed(runAuto, 800) }
        seen = SystemClock.elapsedRealtime()
        if (hasWindowFocus()) { awake(); last.clear(); focusStart() }
    }
    @Deprecated("Deprecated in Java") override fun onBackPressed() { if (ready) focusStart() else super.onBackPressed() } // z ekranu głównego nie ma dokąd wracać

    @Suppress("DEPRECATION")
    private fun showTime() {
        val now = Date()
        clock.text = DateFormat.getTimeFormat(this).format(now)
        date.text = SimpleDateFormat(DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEdMMMM"), Locale.getDefault()).format(now)
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val vpn = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        net.text = if (!online()) getString(R.string.offline) else if (vpn) "VPN" else ""
        if (idle) drift()
        weather.tick()
        update.tick()
    }

    /** Lista aplikacji powstaje w tle, ekran od razu reaguje na pilota. */
    fun reload() {
        val n = ++turn
        if (work.isShutdown) return
        work.execute {
            val all = HashMap(Items.apps(this, prefs, ::launch))
            all[Row.INPUTS] = if (BuildConfig.DEBUG && intent.getBooleanExtra("demo", false)) Items.own(prefs, (1..4).map { Item("HDMI$it", prefs.name("HDMI$it") ?: "HDMI $it", if (it == 2) "PlayStation 5" else "", R.drawable.i_hdmi, dim = it > 2) } +
                Item("inputs", getString(R.string.all_inputs), icon = R.drawable.i_input)) else Items.inputs(this, prefs, ::launch)
            all[Row.NEXT] = WatchNext.items(this, prefs, ::launch).also { l -> val locked = prefs.locked.map { it.substringBefore('/') }; for (i in l) i.locked = i.owner in locked }
            all[Row.SETTINGS] = settings()
            ui.post { if (n == turn && !isDestroyed) { build(all); if (auto) { ui.removeCallbacks(runAuto); ui.postDelayed(runAuto, 1200) } } }
            for (r in Row.entries) for (i in all[r].orEmpty()) { // obrazki dochodzą po kolei, od góry
                if (n != turn) return@execute
                i.load?.let { runCatching(it) }
            }
            ui.post { if (n == turn) for ((_, s) in strips) for (k in 0 until s.childCount) s.getChildAt(k).invalidate() }
        }
    }

    private fun build(all: Map<Row, List<Item>>) {
        apps = all; Tile.glass = prefs.glass
        list.removeAllViews(); strips.clear(); Tabs.forget(); Tabs.seedTv(this, all[Row.WATCH].orEmpty().filter { it.pkg != null }.map { it.key }); showTabs()
        val w = px(prefs.tile)
        for (r in Row.entries) {
            val items = all[r].orEmpty()
            if (items.isEmpty()) continue
            val small = r == Row.INPUTS || r == Row.SETTINGS
            val name = getString(TITLES.getValue(r))
            val head = TextView(this).apply { text = name; textSize = 14f; setTextColor(0xFFE8EDF6.toInt()); setShadowLayer(5f, 0f, 1f, 0xCC000000.toInt()); maxLines = 1 }
            val line = LinearLayout(this).apply { clipChildren = false; clipToPadding = false }
            for (i in items) {
                val t = Tile(this, i, small, wall)
                t.setOnClickListener { tap(i) }
                t.setOnLongClickListener { if (menu(r, i)) { Pin.guard(this) { Dialogs.tile(this, r, i) }; true } else false }
                t.setOnKeyListener { _, code, e -> key(r, t, code, e) }
                t.setOnFocusChangeListener { _, on ->
                    if (on) { focusKey = i.key; focusRow = r; last[r] = i.key }
                    head.text = if (on && i.wide) "$name  ·  ${i.title}" else name // baner może nie mówić, co to za aplikacja
                }
                line.add(t, w, if (r == Row.SETTINGS) px(46) else if (small) px(54) else w * 9 / 16) { rightMargin = px(12) }
            }
            val s = Strip(this).apply { setPadding(px(48), px(8), px(36), px(10)); addView(line) }
            list.add(head, MATCH_PARENT, WRAP_CONTENT) { leftMargin = px(50); topMargin = px(6) }
            list.add(s, MATCH_PARENT, WRAP_CONTENT)
            strips += r to line
        }
        val key = focusKey
        val same = strips.firstOrNull { it.first == focusRow }?.second?.let { find(it, key) } ?: strips.firstNotNullOfOrNull { find(it.second, key) }
        if (same != null) same.requestFocus() else focusStart()
    }

    fun showTabs() {
        val on = Tabs.on(this); side.removeAllViews(); side.visibility = if (on) View.VISIBLE else View.GONE
        (rows.layoutParams as FrameLayout.LayoutParams).leftMargin = if (on) px(78) else 0; rows.requestLayout()
        if (!on) return
        Tabs.now = 0
        val all = apps.values.flatten().filter { it.pkg != null }.distinctBy { it.key }
        fun edit(n: Int) = Pin.guard(this) { Tabs.edit(this, n) { showTabs(); cell(0) } }
        val bar = Tabs.bar(this, true, d, pick = { n -> if (n == 0) focusTile() else Tabs.list(this).getOrNull(n - 1)?.apps?.firstOrNull()?.let { k -> all.firstOrNull { it.key == k }?.let(::tap) ?: Toast.makeText(this, R.string.cannot_open, Toast.LENGTH_LONG).show() } },
            hold = ::edit, add = { Pin.guard(this) { Tabs.add(this, all.sortedBy { it.title.lowercase() }.map { it.key to it.title }) { showTabs(); cell(0) } } }) as android.view.ViewGroup
        bar.clipChildren = false; side.addView(bar, MATCH_PARENT, WRAP_CONTENT)
        val box = bar.getChildAt(0) as LinearLayout; box.clipChildren = false; box.clipToPadding = false; box.setPadding(px(3), px(3), px(3), px(3)); bar.clipToPadding = false
        for (i in 0 until box.childCount) box.getChildAt(i).setOnKeyListener { _, code, e ->
            val down = e.action == KeyEvent.ACTION_DOWN
            when (code) {
                KeyEvent.KEYCODE_DPAD_UP -> { if (down) box.getChildAt(i - 1)?.requestFocus(); true }
                KeyEvent.KEYCODE_DPAD_DOWN -> { if (down) box.getChildAt(i + 1)?.requestFocus(); true }
                KeyEvent.KEYCODE_DPAD_RIGHT -> { if (down) focusTile(); true }
                KeyEvent.KEYCODE_DPAD_LEFT -> true
                KeyEvent.KEYCODE_MENU -> { if (!down && i in 1 until box.childCount && i <= Tabs.list(this).size) edit(i); true }
                else -> false
            }
        }
    }
    private fun cell(n: Int): Boolean = ((side.getChildAt(0) as? android.view.ViewGroup)?.getChildAt(0) as? LinearLayout)?.getChildAt(n)?.requestFocus() == true
    /** Z zakładek z powrotem na kafelek, z którego się przyszło. */
    private fun focusTile() { (strips.firstOrNull { it.first == focusRow }?.second?.let { find(it, focusKey) })?.requestFocus() ?: focusStart() }

    private fun menu(r: Row, i: Item) = i.pkg != null || r == Row.INPUTS

    private fun find(l: LinearLayout, key: String?): View? = (0 until l.childCount).map { l.getChildAt(it) as Tile }.firstOrNull { it.item.key == key }

    fun follow(key: String, r: Row) { focusKey = key; focusRow = r }

    private fun focusStart() {
        val s = strips.firstOrNull { it.first == Row.WATCH } ?: strips.firstOrNull { it.first == Row.TOOLS } ?: strips.firstOrNull() ?: return
        s.second.getChildAt(0)?.requestFocus()
    }

    /** Własne przechodzenie między rzędami: każdy rząd pamięta swój kafelek, a na końcu rzędu nic nie ucieka gdzie indziej. */
    private fun key(r: Row, t: Tile, code: Int, e: KeyEvent): Boolean {
        val i = strips.indexOfFirst { it.first == r }; if (i < 0) return false
        val line = strips[i].second; val at = line.indexOfChild(t)
        val rtl = line.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val to: View? = when (code) {
            KeyEvent.KEYCODE_DPAD_LEFT -> line.getChildAt(at + if (rtl) 1 else -1) ?: run { if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0 && Tabs.on(this)) cell(minOf(1, Tabs.list(this).size)); null }
            KeyEvent.KEYCODE_DPAD_RIGHT -> line.getChildAt(at + if (rtl) -1 else 1)
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> strips.getOrNull(i + if (code == KeyEvent.KEYCODE_DPAD_UP) -1 else 1)?.let { n -> find(n.second, last[n.first]) ?: n.second.getChildAt(0) }
            KeyEvent.KEYCODE_MENU -> { if (e.action == KeyEvent.ACTION_UP) Pin.guard(this) { if (menu(r, t.item)) Dialogs.tile(this, r, t.item) else Dialogs.settings(this) }; return true }
            else -> return false
        }
        if (e.action == KeyEvent.ACTION_DOWN) to?.requestFocus()
        return true
    }

    fun launch(i: Intent) {
        try { startActivity(i) } catch (e: Exception) { Toast.makeText(this, R.string.cannot_open, Toast.LENGTH_LONG).show() }
    }

    private fun settings(): List<Item> {
        val out = ArrayList<Item>()
        fun add(id: String, name: Int, icon: Int, f: () -> Unit) { out += Item(id, getString(name), icon = icon, open = f) }
        fun sys(id: String, name: Int, icon: Int, action: String) {
            val i = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (packageManager.resolveActivity(i, 0) != null) add(id, name, icon) { if (id == "s.wifi") launch(i) else Pin.guard(this) { launch(i) } }
        }
        sys("s.tv", R.string.tv_settings, R.drawable.i_gear, Settings.ACTION_SETTINGS)
        sys("s.wifi", R.string.network, R.drawable.i_wifi, Settings.ACTION_WIFI_SETTINGS)
        sys("s.apps", R.string.app_list, R.drawable.i_apps, Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS)
        add("s.me", R.string.launcher_settings, R.drawable.i_tune) { Pin.guard(this) { Dialogs.settings(this) } }
        HomeKey.stockHomes(this).firstOrNull()?.let { h -> add("s.old", R.string.stock_home, R.drawable.i_back) { Pin.guard(this) {
            HomeKey.visiting = true
            launch(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setComponent(h).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } } }
        add("s.more", R.string.more_paker, R.drawable.i_more) {
            val m = "io.github.jkusa87art.pakermenedzer"
            val i = packageManager.getLeanbackLaunchIntentForPackage(m) ?: packageManager.getLaunchIntentForPackage(m) ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://pakersoft.com/"))
            try { startActivity(i) } catch (e: Exception) { Toast.makeText(this, "pakersoft.com", Toast.LENGTH_LONG).show() } // telewizor bez przeglądarki
        }
        return out
    }

    companion object {
        const val WOKE = "woke"
        private const val SLEEP = 30_000L
        /** kiedy ekran główny ostatnio się pokazał */
        @Volatile var seen = 0L
        const val IMPORT = "io.github.jkusa87art.launcher.IMPORT"
        val TITLES = mapOf(Row.INPUTS to R.string.row_inputs, Row.NEXT to R.string.row_continue, Row.WATCH to R.string.row_watch, Row.TOOLS to R.string.row_tools, Row.GAMES to R.string.row_games, Row.SETTINGS to R.string.row_settings)

        @Suppress("DEPRECATION")
        fun isHome(c: Context): Boolean = c.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName == c.packageName
    }
}
