package io.github.jkusa87art.launcher

import android.content.Context
import android.content.SharedPreferences

class Prefs(c: Context) {
    val sp: SharedPreferences = (c.applicationContext ?: c).getSharedPreferences("launcher", Context.MODE_PRIVATE)

    fun order(r: Row): List<String> = sp.getString("order.$r", "")!!.split('\n').filter { it.isNotEmpty() }
    fun order(r: Row, l: List<String>) = sp.edit().putString("order.$r", l.joinToString("\n")).apply()
    fun rowOf(key: String): Row? = sp.getString("row.$key", null)?.let { n -> Row.entries.firstOrNull { it.name == n } }
    fun rowOf(key: String, r: Row) = sp.edit().putString("row.$key", r.name).apply()
    var hidden: Set<String>
        get() = HashSet(sp.getStringSet("hidden", emptySet())!!)
        set(v) = sp.edit().putStringSet("hidden", v).apply()

    /** 0 zdjęcia z internetu, 1 rysunki Paker, 2 czarne tło */
    var wall: Int get() = sp.getInt("wall", 0); set(v) = sp.edit().putInt("wall", v).apply()
    var minutes: Int get() = sp.getInt("minutes", 15); set(v) = sp.edit().putInt("minutes", v).apply()
    /** szerokość kafelka w dp */
    var tile: Int get() = sp.getInt("tile", 144); set(v) = sp.edit().putInt("tile", v).apply()
    var asked: Boolean get() = sp.getBoolean("asked", false); set(v) = sp.edit().putBoolean("asked", v).apply()

    fun resetLayout() {
        val e = sp.edit()
        for (k in sp.all.keys) if (k.startsWith("order.") || k.startsWith("row.") || k == "hidden") e.remove(k)
        e.apply()
    }
}
