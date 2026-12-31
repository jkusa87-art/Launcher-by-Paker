package io.github.jkusa87art.carlauncher

import android.content.Context
import android.content.SharedPreferences

class Prefs(c: Context) {
    private val sp: SharedPreferences = (c.applicationContext ?: c).getSharedPreferences("carlauncher", Context.MODE_PRIVATE)
    /** stan aktualizacji i uruchomień tego urządzenia */
    val dev: SharedPreferences = (c.applicationContext ?: c).getSharedPreferences("device", Context.MODE_PRIVATE)

    val seeded: Boolean get() = sp.contains("sets")
    var sets: List<Pair2> get() = Pair2.list(sp.getString("sets", null)); set(v) = sp.edit().putString("sets", Pair2.text(v)).apply()
    var last: Pair2? get() = Pair2.of(sp.getString("last", null)); set(v) = sp.edit().putString("last", v?.toString()).apply()
    /** wolny pas przy lewej krawędzi, gdzie stoi pasek Yanosika */
    var guard: Boolean get() = sp.getBoolean("guard", true); set(v) = sp.edit().putBoolean("guard", v).apply()
    /** po uruchomieniu auta otwórz ostatni zestaw */
    var auto: Boolean get() = sp.getBoolean("auto", false); set(v) = sp.edit().putBoolean("auto", v).apply()
    /** aplikacja uruchamiana przed zestawem, np. Yanosik */
    var before: String? get() = sp.getString("before", null); set(v) = sp.edit().putString("before", v).apply()
    /** 1 przez puste okno, 2 oba okna naraz, 3 jedno po drugim */
    var way: Int get() = sp.getInt("way", 1).coerceIn(1, 3); set(v) = sp.edit().putInt("way", v).apply()
    var lang: String? get() = sp.getString("lang", null); set(v) = sp.edit().putString("lang", v).commit().let { }
}
