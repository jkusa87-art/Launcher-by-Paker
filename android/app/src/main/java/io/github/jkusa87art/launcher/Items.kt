package io.github.jkusa87art.launcher

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import android.os.Build

/** Jeden kafelek. */
class Item(
    val key: String, val title: String, val sub: String = "", val icon: Int = 0, val pkg: String? = null,
    val dim: Boolean = false, val owner: String? = pkg, val open: () -> Unit = {},
) {
    var locked = false
    var art: Bitmap? = null
    var wide = false // baner 16:9 zamiast ikony
    var load: (() -> Unit)? = null
}

object Items {
    private val SKIP = setOf("com.android.tv.settings", "com.android.settings", "com.google.android.apps.tv.launcherx", "com.google.android.tvlauncher", "com.google.android.tv.remote.service")

    /** Wszystkie aplikacje podzielone na rzędy. Wołane w tle. */
    @Suppress("DEPRECATION")
    fun apps(c: Context, prefs: Prefs, start: (Intent) -> Unit): Map<Row, List<Item>> {
        val pm = c.packageManager
        val seen = HashSet<String>()
        val rows = HashMap<Row, ArrayList<Item>>()
        for (cat in arrayOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)) {
            val tv = cat == Intent.CATEGORY_LEANBACK_LAUNCHER
            val found = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(cat), 0)
            val before = HashSet(seen)
            for (r in found) {
                val a = r.activityInfo ?: continue
                val pkg = a.packageName
                if (pkg == c.packageName || pkg in SKIP || pkg in before) continue // wersja na telewizor ma pierwszeństwo
                val comp = ComponentName(pkg, a.name)
                val key = comp.flattenToShortString()
                if (!seen.add(key)) continue
                val ai = a.applicationInfo
                val row = prefs.rowOf(key) ?: Model.rowOf(pkg, if (Build.VERSION.SDK_INT >= 26) ai.category else -1, ai.flags and ApplicationInfo.FLAG_IS_GAME != 0)
                val item = Item(key, r.loadLabel(pm).toString().trim(), pkg = pkg) {
                    start(Intent(Intent.ACTION_MAIN).addCategory(cat).setComponent(comp).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED))
                }
                item.load = {
                    val banner = if (tv && !prefs.icons) runCatching { a.loadBanner(pm) ?: ai.loadBanner(pm) }.getOrNull() else null
                    val px = c.resources.displayMetrics.density
                    if (banner != null) { item.wide = true; item.art = Art.clear(draw(banner, (prefs.tile * px).toInt(), (prefs.tile * px * 9 / 16).toInt()), px) }
                    else item.art = runCatching { r.loadIcon(pm) }.getOrNull()?.let { draw(it, (48 * px).toInt(), (48 * px).toInt()) }
                }
                rows.getOrPut(row) { ArrayList() } += item
            }
            for (r in found) r.activityInfo?.let { seen += it.packageName }
        }
        val hidden = prefs.hidden; val locked = prefs.locked
        for (l in rows.values) for (i in l) i.locked = i.key in locked
        return rows.mapValues { (row, l) ->
            val sorted = l.sortedWith(compareBy<Item> { Model.rank(row, it.pkg!!) }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.title })
            val by = sorted.associateBy { it.key }
            Model.arrange(prefs.order(row), sorted.map { it.key }).filter { it !in hidden }.map { by.getValue(it) }
        }
    }

    fun draw(d: Drawable, w: Int, h: Int): Bitmap {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, w, h); d.draw(Canvas(b))
        return b
    }

    /** Kolejność, ukrycie i blokada ustawione przez użytkownika. */
    fun own(prefs: Prefs, l: List<Item>): List<Item> {
        val by = l.associateBy { it.key }; val hidden = prefs.hidden; val locked = prefs.locked
        for (i in l) i.locked = i.key in locked
        return Model.arrange(prefs.order(Row.INPUTS), l.map { it.key }).filter { it !in hidden }.map { by.getValue(it) }
    }

    /** Wejścia obrazu, które udostępnia producent telewizora. Na przystawkach lista jest pusta. */
    @SuppressLint("NewApi")
    fun inputs(c: Context, prefs: Prefs, start: (Intent) -> Unit): List<Item> {
        val m = c.getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager ?: return emptyList()
        val all = runCatching { m.tvInputList }.getOrNull() ?: return emptyList()
        val out = ArrayList<Item>()
        val n24 = Build.VERSION.SDK_INT >= 24
        for (i in all.filter { it.isPassthroughInput && it.parentId == null }.sortedWith(compareBy({ it.type != TvInputInfo.TYPE_HDMI }, { it.type }, { it.id }))) {
            if (n24 && i.isHidden(c)) continue
            val name = (if (n24) i.loadCustomLabel(c) else null)?.toString()?.takeIf { it.isNotBlank() } ?: runCatching { i.loadLabel(c)?.toString() }.getOrNull() ?: i.id
            // urządzenie zgłoszone przez HDMI-CEC, np. nazwa dekodera
            val device = all.firstOrNull { it.parentId == i.id }?.let { d -> runCatching { d.loadLabel(c)?.toString() }.getOrNull() }.orEmpty()
            val off = runCatching { m.getInputState(i.id) == TvInputManager.INPUT_STATE_DISCONNECTED }.getOrDefault(false)
            val own = prefs.name(i.id)
            out += Item(i.id, own ?: name, if (own != null) name else if (device == name) "" else device, if (i.type == TvInputInfo.TYPE_HDMI) R.drawable.i_hdmi else R.drawable.i_input, dim = off) {
                start(Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(i.id)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
        if (all.any { it.type == TvInputInfo.TYPE_TUNER && it.serviceInfo.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0 })
            Intent(Intent.ACTION_VIEW, TvContract.Channels.CONTENT_URI).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).let { out += Item("tuner", c.getString(R.string.tuner), icon = R.drawable.i_tuner) { start(it) } }
        val list = Intent("com.android.tv.action.VIEW_INPUTS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (out.isNotEmpty() && c.packageManager.resolveActivity(list, PackageManager.MATCH_DEFAULT_ONLY) != null)
            out += Item("inputs", c.getString(R.string.all_inputs), icon = R.drawable.i_input) { start(list) }
        return own(prefs, out)
    }
}
