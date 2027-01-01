package io.github.jkusa87art.launcher

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

class Prefs(c: Context) {
    private val app = c.applicationContext ?: c
    /** Układ i ustawienia: trafiają do kopii. */
    val sp: SharedPreferences = app.getSharedPreferences("launcher", Context.MODE_PRIVATE)
    /** Stan tego jednego telewizora: do kopii nie trafia. */
    val dev: SharedPreferences = app.getSharedPreferences("device", Context.MODE_PRIVATE)

    fun order(r: Row): List<String> = sp.getString("order.$r", "")!!.split('\n').filter { it.isNotEmpty() }
    fun order(r: Row, l: List<String>) = sp.edit().putString("order.$r", l.joinToString("\n")).apply()
    fun rowOf(key: String): Row? = sp.getString("row.$key", null)?.let { n -> Row.entries.firstOrNull { it.name == n } }
    fun rowOf(key: String, r: Row) = sp.edit().putString("row.$key", r.name).apply()
    fun name(key: String): String? = sp.getString("name.$key", null)
    fun name(key: String, v: String?) = sp.edit().putString("name.$key", v).apply()

    private fun set(k: String): Set<String> = HashSet(sp.getStringSet(k, emptySet())!!)
    val hidden: Set<String> get() = set("hidden")
    fun hide(key: String, label: String) = sp.edit().putStringSet("hidden", hidden + key).putString("label.$key", label).apply()
    fun show(key: String) = sp.edit().putStringSet("hidden", hidden - key).remove("label.$key").apply()
    fun hiddenNames(): List<Pair<String, String>> = hidden.map { it to (sp.getString("label.$it", null) ?: it.substringBefore('/')) }.sortedBy { it.second.lowercase() }
    /** Bez ustawionego PIN-u nic nie jest zablokowane. */
    val locked: Set<String> get() = if (pin == null) emptySet() else set("locked")
    fun lock(key: String, on: Boolean) = sp.edit().putStringSet("locked", if (on) set("locked") + key else set("locked") - key).apply()

    /** motyw i kolor wspólne z Menu Start by Paker; kolor działa w motywie klasycznym */
    var skin: Int get() = sp.getInt("skin", 0).coerceIn(0, 5); set(v) = sp.edit().putInt("skin", v).apply()
    var color: Int get() = sp.getInt("color", 0).coerceIn(0, 4); set(v) = sp.edit().putInt("color", v).apply()
    /** tylko telefon: 0 jak w systemie, 1 jasny, 2 ciemny */
    var mode: Int get() = sp.getInt("mode", 0); set(v) = sp.edit().putInt("mode", v).apply()
    /** ekran główny telefonu i pasek na dole, zapis z phone.Layout */
    var home: String? get() = sp.getString("home", null); set(v) = sp.edit().putString("home", v).apply()
    var dock: String? get() = sp.getString("dock", null); set(v) = sp.edit().putString("dock", v).apply()
    /** widżety tego telefonu, od góry: „numer;wysokość w dp” */
    var widgets: List<Pair<Int, Int>>
        get() = dev.getString("widgets", "")!!.lines().mapNotNull { l -> l.split(';').mapNotNull { it.toIntOrNull() }.takeIf { it.size == 2 }?.let { it[0] to it[1] } }
        set(v) = dev.edit().putString("widgets", v.joinToString("\n") { "${it.first};${it.second}" }).apply()

    /** 0 zdjęcia z internetu, 1 rysunki Paker, 2 ciemne tło, 3 własne zdjęcia, 4 tapeta motywu. W aucie domyślnie 4, żeby nie zużywać internetu. */
    var wall: Int get() = sp.getInt("wall", if (Device.kind(app) == Kind.CAR) 4 else 0); set(v) = sp.edit().putInt("wall", v).apply()
    var minutes: Int get() = sp.getInt("minutes", 15); set(v) = sp.edit().putInt("minutes", v).apply()
    /** szerokość kafelka w dp */
    var tile: Int get() = sp.getInt("tile", 144); set(v) = sp.edit().putInt("tile", v).apply()
    /** przezroczystość ramek kafelków w procentach */
    var glass: Int get() = sp.getInt("glass", 40).coerceIn(0, 100); set(v) = sp.edit().putInt("glass", v).apply()
    /** matowe szkło pod kafelkami; na najsłabszych urządzeniach domyślnie wyłączone */
    var frost: Boolean get() = sp.getBoolean("frost", !low); set(v) = sp.edit().putBoolean("frost", v).apply()
    private val low by lazy { (app.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager).isLowRamDevice }
    /** wszystkie aplikacje jako ikona z nazwą zamiast banerów */
    var icons: Boolean get() = sp.getBoolean("icons", false); set(v) = sp.edit().putBoolean("icons", v).apply()
    /** powitanie po włączeniu telewizora */
    var hello: Boolean get() = sp.getBoolean("hello", true); set(v) = sp.edit().putBoolean("hello", v).apply()
    /** miasto do pogody: „szerokość;długość”; bez miasta pogoda jest wyłączona */
    val spot: Pair<Double, Double>? get() = sp.getString("place", null)?.split(';')?.mapNotNull { it.toDoubleOrNull() }?.takeIf { it.size == 2 && it[0] in -90.0..90.0 && it[1] in -180.0..180.0 }?.let { it[0] to it[1] }
    val placeName: String get() = sp.getString("placeName", "")!!
    fun place(p: Place?) = sp.edit().putString("place", p?.let { "${it.lat};${it.lon}" }).putString("placeName", p?.name).apply()
    /** po ilu minutach bezczynności zostają sama tapeta i zegar; 0 = nigdy */
    var idle: Int get() = sp.getInt("idle", 10); set(v) = sp.edit().putInt("idle", v).apply()
    /** kafelek uruchamiany po włączeniu telewizora */
    var auto: String? get() = sp.getString("auto", null); set(v) = sp.edit().putString("auto", v).apply()
    var autoName: String get() = sp.getString("autoName", "")!!; set(v) = sp.edit().putString("autoName", v).apply()
    var next: Boolean get() = sp.getBoolean("next", false); set(v) = sp.edit().putBoolean("next", v).apply()
    var lang: String? get() = sp.getString("lang", null); set(v) = sp.edit().putString("lang", v).apply()
    var pin: String? get() = sp.getString("pin", null); set(v) = sp.edit().putString("pin", v).apply()
    var asked: Boolean get() = dev.getBoolean("asked", false) || sp.getBoolean("asked", false); set(v) = dev.edit().putBoolean("asked", v).apply()

    fun resetLayout() {
        val e = sp.edit()
        for (k in sp.all.keys) if (k.startsWith("order.") || k.startsWith("row.") || k.startsWith("name.") || k.startsWith("label.") || k == "hidden") e.remove(k)
        e.apply()
    }

    fun export(): String = Copy.write(sp.all)
    fun import(json: String): Boolean {
        val m = Copy.read(json) ?: return false
        val e = sp.edit()
        for (k in sp.all.keys) if (Copy.mine(k)) e.remove(k)
        for ((k, v) in m) when (v) {
            is Int -> e.putInt(k, v); is Boolean -> e.putBoolean(k, v); is String -> e.putString(k, v)
            is Set<*> -> e.putStringSet(k, v.map { it.toString() }.toSet())
        }
        return e.commit()
    }
}

/** Plik kopii ustawień: tylko znane pola i typy, bez PIN-u. Testy w CopyTest. */
object Copy {
    private val INTS = mapOf("wall" to 0..4, "skin" to 0..5, "color" to 0..4, "mode" to 0..2, "minutes" to 1..1440, "tile" to 100..220, "glass" to 0..100, "idle" to 0..60)
    private val BOOLS = setOf("next", "frost", "icons", "hello")
    private val SETS = setOf("hidden", "locked")
    private val TEXTS = setOf("home", "dock", "auto", "autoName", "lang", "place", "placeName")
    private val PREFIX = listOf("order.", "row.", "name.", "label.")

    fun mine(k: String) = k in INTS || k in BOOLS || k in SETS || k in TEXTS || PREFIX.any { k.startsWith(it) }

    fun write(all: Map<String, *>): String {
        val d = JSONObject()
        for ((k, v) in all) if (mine(k) && v != null) d.put(k, if (v is Set<*>) JSONArray(v.toList()) else v)
        return JSONObject().put("app", "launcher-by-paker").put("format", 1).put("data", d).toString(1)
    }

    fun read(json: String): Map<String, Any>? = try {
        val o = JSONObject(json)
        if (o.optString("app") != "launcher-by-paker" || o.optInt("format") != 1) null else {
            val d = o.getJSONObject("data"); val out = HashMap<String, Any>()
            for (k in d.keys()) {
                val v = d.get(k)
                when {
                    k in INTS -> if (v is Int && v in INTS.getValue(k)) out[k] = v
                    k in BOOLS -> if (v is Boolean) out[k] = v
                    k in SETS -> if (v is JSONArray) out[k] = (0 until v.length()).map { v.get(it).toString() }.toSet()
                    k in TEXTS || PREFIX.any { k.startsWith(it) } -> if (v is String && v.length < 100_000) out[k] = v
                }
            }
            out
        }
    } catch (e: Exception) { null }
}
