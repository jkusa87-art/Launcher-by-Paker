package io.github.jkusa87art.launcher

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.media.tv.TvInputManager
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.format.DateFormat
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class HomeActivity : Activity() {
    lateinit var prefs: Prefs
    lateinit var walls: Wallpapers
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
        prefs = Prefs(this)
        val root = FrameLayout(this).apply { clipChildren = false }
        val wall = WallView(this)
        root.addView(wall, MATCH_PARENT, MATCH_PARENT)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; clipChildren = false; clipToPadding = false }
        rows = Rows(this).apply { setPadding(0, px(96), 0, px(40)); addView(list, MATCH_PARENT, WRAP_CONTENT) }
        root.addView(rows, MATCH_PARENT, MATCH_PARENT)
        // górna belka przewija się razem z rzędami, więc nic na siebie nie nachodzi
        clock = text(34f, Color.WHITE); date = text(14f, 0xFFDCE4F0.toInt()); net = text(13f, ORANGE)
        val right = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.END; addView(clock); addView(date); addView(net) }
        val credit = text(10f, 0xB3FFFFFF.toInt()).apply { maxLines = 1; gravity = Gravity.START }
        val top = FrameLayout(this).apply {
            addView(credit, FrameLayout.LayoutParams(px(420), WRAP_CONTENT, Gravity.START or Gravity.TOP))
            addView(right, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.END or Gravity.TOP))
        }
        root.addView(top, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { setMargins(px(48), px(24), px(48), 0) })
        rows.viewTreeObserver.addOnScrollChangedListener { top.translationY = -rows.scrollY.toFloat(); top.alpha = (1 - rows.scrollY / (60 * d)).coerceIn(0f, 1f) }
        setContentView(root)
        walls = Wallpapers(this, prefs, wall) { credit.text = it }
        val f = IntentFilter().apply { addAction(Intent.ACTION_PACKAGE_ADDED); addAction(Intent.ACTION_PACKAGE_REMOVED); addAction(Intent.ACTION_PACKAGE_CHANGED); addDataScheme("package") }
        registerReceiver(packages, f)
        runCatching { (getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager)?.registerCallback(tv, ui) }
        reload()
    }

    fun px(v: Int) = (v * d).toInt()
    private fun text(size: Float, col: Int) = TextView(this).apply { setTextColor(col); textSize = size; setShadowLayer(6f, 0f, 1f, 0xCC000000.toInt()); gravity = Gravity.END }

    @Deprecated("Deprecated in Java") override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        if (code == 1 && !isHome(this)) Dialogs.homeButton(this, true) // telewizor nie pozwolił: proponujemy drugi sposób
    }

    /** Tylko do zrzutów ekranu w wersji debug. */
    override fun attachBaseContext(c: Context) {
        val l = if (BuildConfig.DEBUG) Prefs(c).sp.getString("lang", null) else null
        super.attachBaseContext(if (l == null) c else { Locale.setDefault(Locale(l)); c.createConfigurationContext(android.content.res.Configuration(c.resources.configuration).apply { setLocale(Locale(l)) }) })
    }

    override fun onStart() {
        super.onStart()
        HomeKey.visiting = false
        registerReceiver(time, IntentFilter().apply { addAction(Intent.ACTION_TIME_TICK); addAction(Intent.ACTION_TIME_CHANGED); addAction(Intent.ACTION_TIMEZONE_CHANGED) })
        showTime(); walls.start()
        if (!prefs.asked && !isHome(this) && !HomeKey.enabled(this)) { prefs.asked = true; ui.postDelayed({ if (!isFinishing) Dialogs.homeButton(this) }, 900) }
    }

    override fun onStop() { unregisterReceiver(time); walls.stop(); super.onStop() }
    override fun onTrimMemory(level: Int) { super.onTrimMemory(level); if (level >= TRIM_MEMORY_UI_HIDDEN) walls.drop() }
    override fun onDestroy() {
        unregisterReceiver(packages); ui.removeCallbacksAndMessages(null)
        runCatching { (getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager)?.unregisterCallback(tv) }
        work.shutdown(); super.onDestroy()
    }

    /** Home naciśnięty na ekranie głównym: powrót na początek. */
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); if (hasWindowFocus()) { last.clear(); focusStart() } }
    @Deprecated("Deprecated in Java") override fun onBackPressed() { focusStart() } // z ekranu głównego nie ma dokąd wracać

    @Suppress("DEPRECATION")
    private fun showTime() {
        val now = Date()
        clock.text = DateFormat.getTimeFormat(this).format(now)
        date.text = SimpleDateFormat(DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEdMMMM"), Locale.getDefault()).format(now)
        val on = (getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).activeNetworkInfo?.isConnected == true
        net.text = if (on) "" else getString(R.string.offline)
    }

    /** Lista aplikacji powstaje w tle, ekran od razu reaguje na pilota. */
    fun reload() {
        val n = ++turn
        if (work.isShutdown) return
        work.execute {
            val all = HashMap(Items.apps(this, prefs, ::launch))
            all[Row.INPUTS] = if (BuildConfig.DEBUG && intent.getBooleanExtra("demo", false)) (1..4).map { Item("HDMI$it", "HDMI $it", if (it == 2) "PlayStation 5" else "", R.drawable.i_hdmi, dim = it > 2) } +
                Item("inputs", getString(R.string.all_inputs), icon = R.drawable.i_input) else Items.inputs(this, ::launch)
            all[Row.SETTINGS] = settings()
            ui.post { if (n == turn && !isDestroyed) build(all) }
            for (r in Row.entries) for (i in all[r].orEmpty()) { // obrazki dochodzą po kolei, od góry
                if (n != turn) return@execute
                i.load?.let { runCatching(it) }
            }
            ui.post { if (n == turn) for ((_, s) in strips) for (k in 0 until s.childCount) s.getChildAt(k).invalidate() }
        }
    }

    private fun build(all: Map<Row, List<Item>>) {
        apps = all
        list.removeAllViews(); strips.clear()
        val w = px(prefs.tile)
        for (r in Row.entries) {
            val items = all[r].orEmpty()
            if (items.isEmpty()) continue
            val small = r == Row.INPUTS || r == Row.SETTINGS
            val name = getString(TITLES.getValue(r))
            val head = TextView(this).apply { text = name; textSize = 14f; setTextColor(0xFFE8EDF6.toInt()); setShadowLayer(5f, 0f, 1f, 0xCC000000.toInt()); maxLines = 1 }
            val line = LinearLayout(this).apply { clipChildren = false; clipToPadding = false }
            for (i in items) {
                val t = Tile(this, i, small)
                t.setOnClickListener { i.open() }
                t.setOnLongClickListener { if (i.pkg != null) { Dialogs.tile(this, r, i); true } else false }
                t.setOnKeyListener { _, code, e -> key(r, t, code, e) }
                t.setOnFocusChangeListener { _, on ->
                    if (on) { focusKey = i.key; focusRow = r; last[r] = i.key }
                    head.text = if (on && i.wide) "$name  ·  ${i.title}" else name // baner może nie mówić, co to za aplikacja
                }
                line.add(t, w, if (small) px(54) else w * 9 / 16) { rightMargin = px(12) }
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
            KeyEvent.KEYCODE_DPAD_LEFT -> line.getChildAt(at + if (rtl) 1 else -1)
            KeyEvent.KEYCODE_DPAD_RIGHT -> line.getChildAt(at + if (rtl) -1 else 1)
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> strips.getOrNull(i + if (code == KeyEvent.KEYCODE_DPAD_UP) -1 else 1)?.let { n -> find(n.second, last[n.first]) ?: n.second.getChildAt(0) }
            KeyEvent.KEYCODE_MENU -> { if (e.action == KeyEvent.ACTION_UP) { if (t.item.pkg != null) Dialogs.tile(this, r, t.item) else Dialogs.settings(this) }; return true }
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
            if (packageManager.resolveActivity(i, 0) != null) add(id, name, icon) { launch(i) }
        }
        sys("s.tv", R.string.tv_settings, R.drawable.i_gear, Settings.ACTION_SETTINGS)
        sys("s.wifi", R.string.network, R.drawable.i_wifi, Settings.ACTION_WIFI_SETTINGS)
        sys("s.apps", R.string.app_list, R.drawable.i_apps, Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS)
        add("s.me", R.string.launcher_settings, R.drawable.i_tune) { Dialogs.settings(this) }
        HomeKey.stockHomes(this).firstOrNull()?.let { h -> add("s.old", R.string.stock_home, R.drawable.i_back) {
            HomeKey.visiting = true
            launch(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setComponent(h).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } }
        add("s.more", R.string.more_paker, R.drawable.i_more) {
            val m = "io.github.jkusa87art.pakermenedzer"
            val i = packageManager.getLeanbackLaunchIntentForPackage(m) ?: packageManager.getLaunchIntentForPackage(m) ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://pakersoft.com/"))
            try { startActivity(i) } catch (e: Exception) { Toast.makeText(this, "pakersoft.com", Toast.LENGTH_LONG).show() } // telewizor bez przeglądarki
        }
        return out
    }

    companion object {
        val TITLES = mapOf(Row.INPUTS to R.string.row_inputs, Row.WATCH to R.string.row_watch, Row.TOOLS to R.string.row_tools, Row.GAMES to R.string.row_games, Row.SETTINGS to R.string.row_settings)

        @Suppress("DEPRECATION")
        fun isHome(c: Context): Boolean = c.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName == c.packageName
    }
}
