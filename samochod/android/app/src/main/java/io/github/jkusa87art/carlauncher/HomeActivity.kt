package io.github.jkusa87art.carlauncher

import android.app.Activity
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
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.TextUtils
import android.text.format.DateFormat
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/** Aplikacja z menu: „pakiet/aktywność”, nazwa i ikona. */
class App(val key: String, val label: String, val icon: Drawable) { val pkg get() = key.substringBefore('/') }

class HomeActivity : Activity() {
    lateinit var prefs: Prefs
    private lateinit var update: Update
    private lateinit var root: LinearLayout
    private lateinit var clock: TextView
    private lateinit var date: TextView
    private var apps: List<App> = emptyList()
    private val byKey = HashMap<String, App>()
    private val ui = Handler(Looper.getMainLooper())
    private val work = Executors.newSingleThreadExecutor()
    private var front = false
    private var box: AlertDialog? = null
    private var starting = false

    private val time = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { showTime(); if (front) update.tick() } }
    private val packages = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { ui.removeCallbacks(again); ui.postDelayed(again, 700) } }
    private val again = Runnable { load() }

    override fun attachBaseContext(c: Context) {
        val l = Prefs(c).lang ?: return super.attachBaseContext(c)
        super.attachBaseContext(c.createConfigurationContext(Configuration(c.resources.configuration).apply { setLocale(Locale(l)) }))
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        prefs = Prefs(this); update = Update(this)
        root = LinearLayout(this)
        root.setBackgroundColor(0x99060C14.toInt()) // przyciemnienie tapety, żeby napisy były czytelne w słońcu
        root.setOnApplyWindowInsetsListener { v, i ->
            @Suppress("DEPRECATION") v.setPadding(i.systemWindowInsetLeft + u(if (prefs.guard) 92 else 20), i.systemWindowInsetTop + u(10), i.systemWindowInsetRight + u(16), i.systemWindowInsetBottom + u(10)); i
        }
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        setContentView(root)
        build()
        registerReceiver(time, IntentFilter().apply { addAction(Intent.ACTION_TIME_TICK); addAction(Intent.ACTION_TIME_CHANGED); addAction(Intent.ACTION_TIMEZONE_CHANGED) })
        registerReceiver(packages, IntentFilter().apply { addAction(Intent.ACTION_PACKAGE_ADDED); addAction(Intent.ACTION_PACKAGE_REMOVED); addAction(Intent.ACTION_PACKAGE_CHANGED); addDataScheme("package") })
        load()
        if (BuildConfig.DEBUG) test(intent)
    }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); if (BuildConfig.DEBUG) test(i) }
    /** Tylko wersja debug, do prób na emulatorze. */
    private fun test(i: Intent) { Pair2.of(i.getStringExtra("set"))?.let { p -> ui.postDelayed({ open(p, i.getIntExtra("way", 1)) }, 500) }
        i.getStringExtra("boot")?.let { k -> ui.postDelayed({ prefs.auto = true; prefs.before = k; prefs.dev.edit().remove("boot").apply(); boot(true) }, 2000) }
    }

    override fun onResume() { super.onResume(); front = true; showTime(); update.back(); update.tick() }
    override fun onPause() { front = false; super.onPause() }
    override fun onDestroy() { box?.dismiss(); update.close(); work.shutdown(); ui.removeCallbacksAndMessages(null); unregisterReceiver(time); unregisterReceiver(packages); super.onDestroy() }
    override fun onConfigurationChanged(c: Configuration) { super.onConfigurationChanged(c); build() }
    @Deprecated("Deprecated in Java") override fun onBackPressed() {} // to jest ekran główny

    // używane przez Update
    fun calm() = front && box == null && !starting
    fun online(): Boolean = (getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager).run { getNetworkCapabilities(activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true }

    /** Miara zależna od ekranu: radia mają bardzo różne rozdzielczości i gęstości, a przyciski mają być zawsze duże. */
    private fun u(n: Int): Int { val m = resources.displayMetrics; return (n * minOf(m.heightPixels / 480f, m.widthPixels / 1000f)).toInt() }
    private fun text(s: CharSequence, size: Int, color: Int = Color.WHITE, lines: Int = 1) = TextView(this).apply {
        text = s; setTextColor(color); setTextSize(TypedValue.COMPLEX_UNIT_PX, u(size).toFloat()); maxLines = lines; ellipsize = TextUtils.TruncateAt.END; includeFontPadding = false
    }
    private fun plate(color: Int, r: Int) = RippleDrawable(ColorStateList.valueOf(0x55FFFFFF), GradientDrawable().apply { setColor(color); cornerRadius = u(r).toFloat(); setStroke(maxOf(1, u(1)), 0x26FFFFFF) }, null)
    private fun box(w: Int, h: Int, weight: Float = 0f, end: Int = 0, top: Int = 0) = LinearLayout.LayoutParams(w, h, weight).apply { marginEnd = u(end); topMargin = u(top) }

    private fun load() {
        if (work.isShutdown) return
        work.execute {
            @Suppress("DEPRECATION")
            val l = packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0).filter { it.activityInfo.packageName != packageName }
                .map { App("${it.activityInfo.packageName}/${it.activityInfo.name}", it.loadLabel(packageManager).toString(), it.loadIcon(packageManager)) }
                .sortedWith(compareBy({ Known.rank(it.pkg) }, { it.label.lowercase() }))
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                apps = l; byKey.clear(); l.forEach { byKey[it.key] = it }
                if (!prefs.seeded && l.isNotEmpty()) prefs.sets = Known.starter(l.asReversed().associate { it.pkg to it.key })
                if (prefs.before == null && !prefs.dev.getBoolean("guessed", false)) { prefs.dev.edit().putBoolean("guessed", true).apply(); prefs.before = l.firstOrNull { it.pkg.startsWith("pl.neptis.yanosik") }?.key }
                build(); boot()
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
        side.addView(View(this), box(1, 0, 1f))
        val last = prefs.last?.takeIf { it.left in byKey && it.right in byKey }
        if (last != null) side.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL; background = plate(0xFFE8730C.toInt(), 18); setPadding(u(18), 0, u(14), 0)
            addView(text(getString(R.string.resume), 24).apply { typeface = android.graphics.Typeface.DEFAULT_BOLD })
            addView(text(name(last), 16, Color.WHITE, 1), box(MATCH_PARENT, WRAP_CONTENT, top = 4))
            setOnClickListener { open(last) }
        }, box(MATCH_PARENT, u(92)))
        side.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER; background = plate(0x66223344, 18)
            addView(ImageView(this@HomeActivity).apply { setImageResource(R.drawable.i_gear); imageTintList = ColorStateList.valueOf(Color.WHITE) }, box(u(26), u(26), end = 10))
            addView(text(getString(R.string.settings), 19))
            setOnClickListener { settings() }
        }, box(MATCH_PARENT, u(60), top = 12))
        root.addView(side, box(u(250), MATCH_PARENT, end = 22))

        val main = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        main.addView(text(getString(R.string.two), 20, 0xFFD5DEE8.toInt()), box(WRAP_CONTENT, WRAP_CONTENT))
        main.addView(strip { row ->
            for (p in prefs.sets) { val a = byKey[p.left] ?: continue; val b = byKey[p.right] ?: continue; row.addView(pairTile(p, a, b), box(u(210), MATCH_PARENT, end = 14)) }
            row.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; background = plate(0x55223344, 22)
                addView(text("+", 52).apply { gravity = Gravity.CENTER }); addView(text(getString(R.string.add), 17, 0xFFD5DEE8.toInt(), 2).apply { gravity = Gravity.CENTER })
                setOnClickListener { add() }
            }, box(u(140), MATCH_PARENT))
        }, box(MATCH_PARENT, 0, 1.12f, top = 10))
        main.addView(text(getString(R.string.one), 20, 0xFFD5DEE8.toInt()), box(WRAP_CONTENT, WRAP_CONTENT, top = 14))
        main.addView(strip { row -> for (a in apps) row.addView(appTile(a), box(u(118), MATCH_PARENT, end = 8)) }, box(MATCH_PARENT, 0, 0.8f, top = 10))
        root.addView(main, box(0, MATCH_PARENT, 1f))
        showTime()
    }

    private fun strip(fill: (LinearLayout) -> Unit) = HorizontalScrollView(this).apply {
        isHorizontalScrollBarEnabled = false; isFillViewport = true
        addView(LinearLayout(this@HomeActivity).also(fill), FrameLayout.LayoutParams(WRAP_CONTENT, MATCH_PARENT))
    }

    private fun pairTile(p: Pair2, a: App, b: App) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; background = plate(0xB3182A3C.toInt(), 22); setPadding(u(10), u(8), u(10), u(8))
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

    private fun appTile(a: App) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; background = plate(0x40182A3C, 18); setPadding(u(6), u(6), u(6), u(6))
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

    private fun go(f: () -> Unit) { runCatching(f).onFailure { Log.w("CarLauncher", "start: $it"); say(getString(R.string.fail)) } }
    private fun open(p: Pair2, way: Int = prefs.way) {
        if (!Split.works) say(getString(R.string.old))
        prefs.last = p
        go { Split.open(applicationContext.takeIf { !front } ?: this, p, way) }
        ui.postDelayed({ if (!isDestroyed) build() }, 1500) // przycisk „Wznów” z nowym zestawem
    }

    /** Raz po każdym uruchomieniu urządzenia: najpierw aplikacja w tle, potem ostatni zestaw. */
    private fun boot(force: Boolean = false) {
        val n = Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT, 0)
        if (prefs.dev.getInt("boot", -1) == n) return
        prefs.dev.edit().putInt("boot", n).apply()
        val p = prefs.last ?: prefs.sets.firstOrNull() ?: return
        if (!prefs.auto || !force && SystemClock.elapsedRealtime() > 300_000 || p.left !in byKey || p.right !in byKey) return
        starting = true
        box = AlertDialog.Builder(this).setTitle(R.string.soon).setMessage(name(p)).setNegativeButton(android.R.string.cancel, null).setOnDismissListener { box = null; starting = false; ui.removeCallbacks(run) }.show()
        run = Runnable {
            box?.setOnDismissListener(null); box?.dismiss(); box = null; starting = false
            val first = prefs.before?.takeIf { Settings.canDrawOverlays(this) && it in byKey && it != p.left && it != p.right }
            if (first == null) open(p) else { go { startActivity(Split.app(first)) }; ui.postDelayed({ open(p) }, 6000) }
        }
        ui.postDelayed(run, 4000)
    }
    private var run = Runnable {}

    // ---------- okna ----------

    private fun say(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
    private fun ask(title: String, items: List<String>, pick: (Int) -> Unit) {
        box?.dismiss()
        box = AlertDialog.Builder(this).setTitle(title).setItems(items.toTypedArray()) { _, i -> box = null; pick(i) }.setNegativeButton(android.R.string.cancel, null).setOnDismissListener { if (it === box) box = null }.show()
    }
    private fun add() = ask(getString(R.string.pick_left), apps.map { it.label }) { l ->
        val rest = apps.filter { it.key != apps[l].key }; val left = apps[l].key
        ask(getString(R.string.pick_right), rest.map { it.label }) { r -> prefs.sets = prefs.sets + Pair2(left, rest[r].key); build() }
    }
    private fun edit(p: Pair2) = ask(name(p), listOf(R.string.first, R.string.swap, R.string.remove).map(::getString)) { i ->
        val l = prefs.sets
        prefs.sets = when (i) { 0 -> listOf(p) + (l - p); 1 -> l.map { if (it == p) p.swap() else it }; else -> l - p }
        build()
    }

    private fun settings() {
        val on = getString(R.string.on); val off = getString(R.string.off)
        val l = ArrayList<Pair<String, () -> Unit>>()
        l += getString(R.string.guard, if (prefs.guard) on else off) to { prefs.guard = !prefs.guard; build(); settings() }
        l += getString(R.string.auto, if (prefs.auto) on else off) to { prefs.auto = !prefs.auto; if (prefs.auto && prefs.before != null && !Settings.canDrawOverlays(this)) overlay() else settings() }
        l += getString(R.string.before, prefs.before?.let { byKey[it]?.label } ?: off) to { ask(getString(R.string.before, ""), listOf(off) + apps.map { it.label }) { i -> prefs.before = if (i == 0) null else apps[i - 1].key; if (prefs.auto && i > 0 && !Settings.canDrawOverlays(this)) overlay() else settings() } }
        l += getString(R.string.way, prefs.way) to { prefs.way = prefs.way % 3 + 1; settings() }
        l += getString(R.string.home) to { go { startActivity(Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
        l += getString(R.string.system) to { go { startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
        l += getString(R.string.language) to { language() }
        l += getString(R.string.up_check) to { update.check(true) }
        l += getString(R.string.feedback) to { go { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://pakersoft.com/feedback/index.html#app=car-launcher&version=${BuildConfig.VERSION_NAME}&platform=android&lang=${if (resources.configuration.locales[0].language == "pl") "pl" else "en"}"))) } }
        ask("${getString(R.string.app_name)} ${BuildConfig.VERSION_NAME}", l.map { it.first }) { l[it].second() }
    }

    private fun overlay() {
        box?.dismiss()
        box = AlertDialog.Builder(this).setMessage(R.string.overlay).setNegativeButton(android.R.string.cancel, null).setPositiveButton(android.R.string.ok) { _, _ ->
            go { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }.setOnDismissListener { if (it === box) box = null }.show()
    }

    private fun language() {
        val k = "en pl de fr es it pt nl cs sk uk ru tr zh".split(' ')
        ask(getString(R.string.language), listOf(getString(R.string.language_system)) + k.map { c -> Locale(c).let { it.getDisplayLanguage(it).replaceFirstChar(Char::uppercase) } }) { i -> prefs.lang = if (i == 0) null else k[i - 1]; recreate() }
    }
}
