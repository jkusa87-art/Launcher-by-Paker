package io.github.jkusa87art.launcher.tabs

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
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
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.jkusa87art.launcher.Device
import io.github.jkusa87art.launcher.HomeActivity
import io.github.jkusa87art.launcher.Kind
import io.github.jkusa87art.launcher.Look
import io.github.jkusa87art.launcher.R
import io.github.jkusa87art.launcher.Win
import io.github.jkusa87art.launcher.car.Known
import io.github.jkusa87art.launcher.car.Pair2
import io.github.jkusa87art.launcher.car.Prefs
import io.github.jkusa87art.launcher.car.Split

/** Zakładki jak w przeglądarce: pulpit, aplikacja albo dwie aplikacje obok siebie. Wspólne dla telefonu, samochodu i telewizora (tam po jednej aplikacji). */
@android.annotation.TargetApi(28)
object Tabs {
    private val ui = Handler(Looper.getMainLooper())
    private val seen = HashMap<String, Pair<String, Drawable>?>()
    /** otwarta zakładka: 0 to pulpit, -1 to aplikacja spoza zakładek */
    var now = 0
    private var two = false
    /** co widać poza zakładkami: aplikacja otwarta z pulpitu, zestaw albo para z aplikacją z paska */
    private var loose = emptyList<String>()

    /** Aplikacje, które są teraz na ekranie. */
    private fun shown(c: Context) = if (now > 0) list(c).getOrNull(now - 1)?.apps.orEmpty() else if (now < 0) loose else emptyList()
    private fun recent(c: Context) = sp(c).getString("used", null).orEmpty().lines().filter { it.isNotEmpty() }
    private fun use(c: Context, keys: List<String>) { sp(c).edit().putString("used", keys.asReversed().fold(recent(c)) { l, k -> Tab.used(l, k) }.joinToString("\n")).apply() }
    /** Ikony pod zakładkami w pasku: Yanosik, Radio i ostatnio używane, których nie ma na ekranie. */
    private fun more(c: Context): List<String> {
        val all = runCatching { c.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0).map { it.activityInfo.packageName + "/" + it.activityInfo.name } }.getOrDefault(emptyList())
        return Tab.more(Known.SIDE.mapNotNull { p -> all.firstOrNull { it.startsWith(p) } }, recent(c).filter { it in all }, shown(c))
    }
    /** Launcher otworzył coś poza zakładkami. */
    fun opened(c: Context, keys: List<String>) { use(c, keys); loose = keys; two = false; if (keys.size == 2) mark(c, Pair2(keys[0], keys[1])) }
    /** Launcher znów jest na ekranie. */
    fun desk() { now = 0; loose = emptyList() }

    /** Aplikacja z paska: w podziale zastępuje prawą połowę, a lewa (mapa) zostaje na miejscu; bez podziału otwiera się na całym ekranie. */
    fun beside(c: Context, key: String) {
        if (app(c, key) == null) return fail(c)
        Log.i("CarLauncher", "z paska: $key")
        ui.removeCallbacksAndMessages(null); after = null
        val cur = shown(c); val pair = two && cur.size == 2 && Split.works; val p = if (pair) Pair2(cur[0], key) else null
        val next = if (p != null) listOf(p.left, p.right) else listOf(key)
        fun mark() { now = -1; loose = next; two = p != null }
        fun go(f: () -> Unit) { runCatching(f).onFailure { Log.w("CarLauncher", "z paska: $it"); fail(c) } }
        use(c, listOf(key)); mark()
        if (p == null) { val split = Split.kept; Split.cancel(); if (split) viaDesk(c) { mark(); go { c.startActivity(Split.app(key)) } } else go { c.startActivity(Split.app(key)) }; return }
        val way = Prefs(c).way
        fun whole() { Split.cancel(); viaDesk(c) { mark(); go { Split.open(c, p, way) } } }
        if (!Split.swap(c, p, way, ::whole)) whole()
    }

    /** Zestaw otwarty z kafelka albo po uruchomieniu auta: pasek ma wiedzieć, że ekran jest podzielony i która to zakładka. */
    fun mark(c: Context, p: Pair2) { now = list(c).indexOfFirst { it.apps == listOf(p.left, p.right) }.let { if (it < 0) -1 else it + 1 }; two = true }

    private var after: (() -> Unit)? = null
    /** Tylko próby: udaje radio, które wolno wraca na pulpit. */
    var slow = 0L
    /** Najpierw pulpit, a [next] dopiero, gdy naprawdę się pokaże. */
    private fun viaDesk(c: Context, next: () -> Unit) {
        runCatching { c.startActivity(Intent(c, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)) }.onFailure { Log.w("CarLauncher", "pulpit: $it"); fail(c) }
        after = next
        // stałe opóźnienie nie wystarczało na wolniejszych radiach: okna układały się na starym podziale i jedna połowa zostawała czarna
        ui.postDelayed({ if (after === next) { Log.i("CarLauncher", "pulpit nie przyszedł"); after = null; next() } }, 5000)
    }
    /** Pulpit jest już na ekranie. Dopiero teraz wolno układać okna. */
    fun arrived() { val f = after ?: return; after = null; ui.removeCallbacksAndMessages(null); ui.postDelayed({ f() }, 350) }

    private fun sp(c: Context) = Prefs(c).sp
    fun on(c: Context) = sp(c).getBoolean("tabsOn", true)
    fun turn(c: Context, v: Boolean) = sp(c).edit().putBoolean("tabsOn", v).apply()
    fun list(c: Context): List<Tab> = Tab.read(sp(c).getString("tabs", null))
    fun save(c: Context, l: List<Tab>) = sp(c).edit().putString("tabs", Tab.text(l)).apply()
    fun allowed(c: Context) = Settings.canDrawOverlays(c)

    /** Pierwsze zakładki z tego, co jest zainstalowane; apps: aplikacje w kolejności z menu. */
    fun seed(c: Context, apps: List<String>) {
        if (sp(c).contains("tabs") || apps.isEmpty()) return
        val sets = Prefs(c).sets.ifEmpty { Known.starter(apps.asReversed().associateBy { it.substringBefore('/') }) }
        save(c, sets.take(2).fold(emptyList()) { l, p -> Tab.add(l, listOf(p.left, p.right)) })
    }

    /** Telewizor: kilka pierwszych aplikacji do oglądania. */
    fun seedTv(c: Context, apps: List<String>) { if (!sp(c).contains("tabs") && apps.isNotEmpty()) save(c, apps.take(3).fold(emptyList()) { l, a -> Tab.add(l, listOf(a)) }) }

    /** Nazwa i ikona aplikacji; null, gdy jest odinstalowana. */
    fun app(c: Context, key: String): Pair<String, Drawable>? = seen.getOrPut(key) {
        runCatching { val p = c.packageManager; val i = p.getActivityInfo(ComponentName.unflattenFromString(key)!!, 0); i.loadLabel(p).toString().trim().removeSuffix(" by Paker") to i.loadIcon(p) }.getOrNull()
    }
    fun forget() = seen.clear()

    fun name(c: Context, t: Tab) = t.apps.joinToString(" + ") { app(c, it)?.first ?: "?" }

    // ---------- otwieranie ----------

    fun home(c: Context) {
        desk(); two = false; after = null; ui.removeCallbacksAndMessages(null); Split.cancel()
        c.startActivity(Intent(c, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP))
    }

    fun open(c: Context, n: Int) {
        if (n == 0) return home(c)
        val t = list(c).getOrNull(n - 1) ?: return
        val apps = t.apps.filter { app(c, it) != null }
        if (apps.isEmpty()) return fail(c)
        Log.i("CarLauncher", "zakładka $n: $t")
        ui.removeCallbacksAndMessages(null); after = null
        val pair = apps.size == 2 && Split.works; val split = two || Split.kept || now < 1
        now = n; two = pair; loose = emptyList(); use(c, apps)
        fun go(f: () -> Unit) { runCatching(f).onFailure { Log.w("CarLauncher", "zakładka: $it"); fail(c) } }
        // z pary na parę: wspólna aplikacja zostaje na miejscu; ponowne dotknięcie tej samej zakładki układa ją od nowa
        fun desk(f: () -> Unit) = viaDesk(c) { now = n; two = pair; go(f) }
        if (pair) {
            val p = Pair2(apps[0], apps[1]); val way = Prefs(c).way
            // układanie od nowa zawsze przez pulpit: wprost z innego podziału jedna połowa potrafi zostać czarna
            fun whole() { Split.cancel(); if (c !is Activity) desk { Split.open(c, p, way) } else go { Split.open(c, p, way) } }
            if (c is Activity || !Split.swap(c, p, way, ::whole)) whole()
        }
        else {
            Split.cancel()
            if (apps.size == 2) Toast.makeText(c, R.string.c_old, Toast.LENGTH_LONG).show()
            // z podzielonego ekranu najpierw na pulpit, inaczej aplikacja zajęłaby tylko jedną połowę
            if (split && c !is Activity) desk { c.startActivity(Split.app(apps[0])) }
            else go { c.startActivity(Split.app(apps[0])) }
        }
    }
    private fun fail(c: Context) = Toast.makeText(c, R.string.c_fail, Toast.LENGTH_LONG).show()

    /** Dotknięcie zakładki w launcherze. Za pierwszym razem pyta o zgodę na pasek nad aplikacjami. */
    fun tap(a: Activity, n: Int) {
        val dev = Prefs(a).dev
        if (n == 0) return
        if (allowed(a) || dev.getBoolean("tabsAsked", false)) return open(a, n)
        dev.edit().putBoolean("tabsAsked", true).apply()
        Win(a).setTitle(R.string.tabs).setMessage(R.string.t_ask).setNegativeButton(R.string.later) { _, _ -> open(a, n) }.setPositiveButton(android.R.string.ok) { _, _ -> permit(a) }.show()
    }
    private var asked = 0 // skąd wraca użytkownik: 1 ekran zgody, 2 informacje o aplikacji
    private fun system(a: Activity, screen: String, from: Int) { asked = from; runCatching { a.startActivity(Intent(screen, Uri.parse("package:${a.packageName}"))) }.onFailure { asked = 0; fail(a) } }
    fun permit(a: Activity) = system(a, Settings.ACTION_MANAGE_OVERLAY_PERMISSION, if (allowed(a)) 0 else 1)

    /** Powrót do launchera bez zgody: nowsze Androidy blokują ją aplikacjom spoza sklepu, więc pokaż, jak ją odblokować. */
    fun back(a: Activity) {
        val from = asked; asked = 0
        if (from == 0 || allowed(a) || Build.VERSION.SDK_INT < 33) return
        if (from == 2) return permit(a)
        Win(a).setTitle(R.string.t_over).setMessage(R.string.t_blocked).setNegativeButton(R.string.later, null).setPositiveButton(R.string.app_info) { _, _ -> system(a, Settings.ACTION_APPLICATION_DETAILS_SETTINGS, 2) }.show()
    }

    // ---------- układanie ----------

    /** apps: aplikacja i nazwa, w kolejności z menu */
    fun add(a: Activity, apps: List<Pair<String, String>>, done: () -> Unit) = pick(a, R.string.t_first, apps.map { it.second }) { i ->
        val one = apps[i].first
        if (Device.kind(a) == Kind.TV) { save(a, Tab.add(list(a), listOf(one))); done(); return@pick }
        val rest = apps.filter { it.first != one }
        pick(a, R.string.t_second, listOf(a.getString(R.string.t_one)) + rest.map { it.second }) { k -> save(a, Tab.add(list(a), if (k == 0) listOf(one) else listOf(one, rest[k - 1].first))); done() }
    }
    private fun pick(a: Activity, title: Int, l: List<String>, f: (Int) -> Unit) { Win(a).setTitle(title).setItems(l.toTypedArray()) { _, i -> f(i) }.setNegativeButton(android.R.string.cancel, null).show() }

    fun edit(a: Activity, n: Int, done: () -> Unit) {
        val l = list(a); val t = l.getOrNull(n - 1) ?: return
        val rows = ArrayList<Pair<Int, () -> List<Tab>>>()
        if (n > 1) rows += R.string.c_first to { listOf(t) + (l - t) }
        if (t.apps.size == 2) rows += R.string.c_swap to { l.map { if (it === t) Tab(t.tint, t.apps.reversed()) else it } }
        rows += R.string.t_color to { l.map { if (it === t) Tab((t.tint + 1).mod(Tab.TINTS.size), t.apps) else it } }
        rows += R.string.c_remove to { l.filter { it !== t } }
        Win(a).setTitle(name(a, t)).setItems(rows.map { a.getString(it.first) }.toTypedArray()) { _, i -> save(a, rows[i].second()); done() }.setNegativeButton(android.R.string.cancel, null).show()
    }

    // ---------- wygląd ----------

    /** Jednostka: w samochodzie zależna od ekranu, na telefonie zwykłe dp. */
    fun unit(c: Context): Float {
        val m = c.resources.displayMetrics
        return if (Device.kind(c) == Kind.CAR) minOf(minOf(m.heightPixels, m.widthPixels) / 480f, maxOf(m.heightPixels, m.widthPixels) / 1000f) else m.density
    }

    /** Pasek zakładek: w pionie ekranu rząd u góry, w poziomie kolumna po lewej. */
    fun bar(c: Context, upright: Boolean, k: Float = unit(c), pick: (Int) -> Unit, hold: ((Int) -> Unit)? = null, add: (() -> Unit)? = null): View {
        fun u(n: Int) = (n * k).toInt()
        val tabs = list(c)
        val box = LinearLayout(c).apply { orientation = if (upright) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL }
        fun cell(color: Int, ink: Int, label: String?, about: String, icons: List<Drawable>, here: Boolean) = LinearLayout(c).apply {
            orientation = if (upright) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            val r = u(14).toFloat(); val shape = GradientDrawable().apply { setColor(if (here) color else Look.alpha(color, 0xC0)); cornerRadius = r; setStroke(u(if (here) 3 else 1), if (here) Look.accent else 0x33808080) }
            background = RippleDrawable(ColorStateList.valueOf(0x55FFFFFF), shape, null)
            setPadding(u(if (upright) 4 else 10), u(4), u(if (upright) 4 else 10), u(4)); contentDescription = about; isFocusable = true
            setOnFocusChangeListener { _, f -> shape.setStroke(u(if (f || here) 3 else 1), if (f) Color.WHITE else if (here) Look.accent else 0x33808080); animate().scaleX(if (f) 1.06f else 1f).scaleY(if (f) 1.06f else 1f).setDuration(120).start() }
            val s = u(if (icons.size == 2 && upright) 32 else if (upright) 38 else 28)
            addView(LinearLayout(c).apply { gravity = Gravity.CENTER; for ((i, d) in icons.withIndex()) addView(ImageView(c).apply { setImageDrawable(d.constantState?.newDrawable(c.resources) ?: d) }, LinearLayout.LayoutParams(s, s).apply { if (i > 0) marginStart = u(4) }) })
            if (label != null) addView(TextView(c).apply {
                text = label; setTextColor(ink); setTextSize(TypedValue.COMPLEX_UNIT_PX, u(if (upright) 11 else 13).toFloat()); maxLines = 1; ellipsize = TextUtils.TruncateAt.END; includeFontPadding = false; gravity = Gravity.CENTER
                maxWidth = u(if (upright) 80 else 96); importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO // całość opisuje zakładka
                if (here) typeface = Typeface.DEFAULT_BOLD
            }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { if (upright) topMargin = u(3) else marginStart = u(7) })
        }
        fun put(v: View) = box.addView(v, if (upright) LinearLayout.LayoutParams(u(86), u(66)).apply { bottomMargin = u(7) } else LinearLayout.LayoutParams(WRAP_CONTENT, u(42)).apply { marginEnd = u(6) })
        val desk = c.getString(R.string.t_desk)
        put(cell(Look.tile, Look.ink, desk, desk, listOf(c.getDrawable(R.drawable.i_home)!!.mutate().apply { setTint(Look.accent) }), now == 0).apply { setOnClickListener { pick(0) } })
        for ((i, t) in tabs.withIndex()) {
            val l = t.apps.mapNotNull { app(c, it) }; if (l.isEmpty()) continue
            put(cell(Tab.TINTS[t.tint], Color.WHITE, l.joinToString(" + ") { it.first }, c.getString(R.string.tabs) + ": " + l.joinToString(" + ") { it.first }, l.map { it.second }, now == i + 1).apply {
                setOnClickListener { pick(i + 1) }; if (hold != null) setOnLongClickListener { hold(i + 1); true }
            })
        }
        if (add != null && tabs.size < Tab.MAX) put(LinearLayout(c).apply {
            gravity = Gravity.CENTER; isFocusable = true; contentDescription = c.getString(R.string.t_add); setPadding(u(14), 0, u(14), 0)
            val shape = GradientDrawable().apply { setColor(Look.alpha(Look.tile, 0x99)); cornerRadius = u(14).toFloat(); setStroke(u(1), 0x33808080) }
            background = RippleDrawable(ColorStateList.valueOf(0x55808080), shape, null); setOnFocusChangeListener { _, f -> shape.setStroke(u(if (f) 3 else 1), if (f) Color.WHITE else 0x33808080) }
            addView(TextView(c).apply { text = "+"; setTextColor(Look.ink); setTextSize(TypedValue.COMPLEX_UNIT_PX, u(26).toFloat()); includeFontPadding = false })
            setOnClickListener { add() }
        })
        return if (upright) ScrollView(c).apply { isVerticalScrollBarEnabled = false; addView(box, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT)) }
        else HorizontalScrollView(c).apply { isHorizontalScrollBarEnabled = false; addView(box, FrameLayout.LayoutParams(WRAP_CONTENT, MATCH_PARENT)) }
    }

    /** Mały pasek nad aplikacjami: pulpit, zakładki i na końcu strzałka, która go chowa. */
    fun mini(c: Context, upright: Boolean, k: Float, pick: (Int) -> Unit, side: (String) -> Unit, hide: () -> Unit): View {
        fun u(n: Int) = (n * k).toInt()
        val box = LinearLayout(c).apply { orientation = if (upright) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL }
        fun put(v: View, about: String, color: Int, here: Boolean, long: Int, f: () -> Unit) {
            v.contentDescription = about; v.setOnClickListener { f() }
            v.background = RippleDrawable(ColorStateList.valueOf(0x55FFFFFF), GradientDrawable().apply { setColor(color); cornerRadius = u(11).toFloat(); if (here) setStroke(u(3), Look.accent) }, null)
            box.addView(v, LinearLayout.LayoutParams(u(if (upright) 42 else long), u(if (upright) long else 42)).apply { if (box.childCount > 0) { if (upright) topMargin = u(5) else marginStart = u(5) } })
        }
        fun icon(d: Drawable, pad: Int) = ImageView(c).apply { setImageDrawable(d); setPadding(u(pad), u(pad), u(pad), u(pad)) }
        put(icon(c.getDrawable(R.drawable.i_home)!!.mutate().apply { setTint(0xFF101828.toInt()) }, 8), c.getString(R.string.t_desk), 0xFFF97316.toInt(), false, 42) { pick(0) }
        for ((i, t) in list(c).withIndex()) {
            val l = t.apps.mapNotNull { app(c, it) }; if (l.isEmpty()) continue
            val v = FrameLayout(c)
            for ((n, a) in l.withIndex()) v.addView(ImageView(c).apply { setImageDrawable(a.second.constantState?.newDrawable(c.resources) ?: a.second) },
                if (l.size == 1) FrameLayout.LayoutParams(u(30), u(30), Gravity.CENTER) else FrameLayout.LayoutParams(u(21), u(21), if (n == 0) Gravity.TOP or Gravity.LEFT else Gravity.BOTTOM or Gravity.RIGHT).apply { setMargins(u(4), u(4), u(4), u(4)) })
            put(v, c.getString(R.string.tabs) + ": " + l.joinToString(" + ") { it.first }, Look.alpha(Tab.TINTS[t.tint], 0xD0), now == i + 1, 42) { pick(i + 1) }
        }
        val more = more(c).mapNotNull { key -> app(c, key)?.let { key to it } }
        if (more.isNotEmpty()) box.addView(View(c).apply { setBackgroundColor(Look.alpha(Look.ink, 0x50)) }, if (upright) LinearLayout.LayoutParams(u(30), u(2)).apply { topMargin = u(5); gravity = Gravity.CENTER_HORIZONTAL } else LinearLayout.LayoutParams(u(2), u(30)).apply { marginStart = u(5); gravity = Gravity.CENTER_VERTICAL })
        for ((key, a) in more) put(icon(a.second.constantState?.newDrawable(c.resources) ?: a.second, 6), a.first, Look.alpha(Look.tile, 0xC0), false, 42) { side(key) }
        put(TextView(c).apply { text = if (upright) "‹" else "⌃"; gravity = Gravity.CENTER; includeFontPadding = false; setTextColor(Look.ink); setTextSize(TypedValue.COMPLEX_UNIT_PX, u(22).toFloat()); typeface = Typeface.DEFAULT_BOLD }, c.getString(R.string.hide), Look.alpha(Look.tile, 0xC0), false, 26) { hide() }
        return if (upright) ScrollView(c).apply { isVerticalScrollBarEnabled = false; addView(box) } else HorizontalScrollView(c).apply { isHorizontalScrollBarEnabled = false; addView(box) }
    }
    fun upright(c: Context) = c.resources.displayMetrics.let { it.widthPixels > it.heightPixels }
}
