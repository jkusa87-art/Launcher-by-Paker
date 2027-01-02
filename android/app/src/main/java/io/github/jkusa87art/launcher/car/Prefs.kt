package io.github.jkusa87art.launcher.car

import android.content.Context
import android.content.SharedPreferences

@android.annotation.TargetApi(28)
class Prefs(c: Context) {
    val sp: SharedPreferences = (c.applicationContext ?: c).getSharedPreferences("carlauncher", Context.MODE_PRIVATE)
    /** stan aktualizacji i uruchomień tego urządzenia */
    val dev: SharedPreferences = (c.applicationContext ?: c).getSharedPreferences("device", Context.MODE_PRIVATE)

    val seeded: Boolean get() = sp.contains("sets")
    var sets: List<Pair2> get() = Pair2.list(sp.getString("sets", null)); set(v) = sp.edit().putString("sets", Pair2.text(v)).apply()
    var last: Pair2? get() = Pair2.of(sp.getString("last", null)); set(v) = sp.edit().putString("last", v?.toString()).apply()
    /** wolny pas przy lewej krawędzi, gdzie stoi pasek Yanosika */
    var guard: Boolean get() = sp.getBoolean("guard", true); set(v) = sp.edit().putBoolean("guard", v).apply()
    /** pasek nad aplikacjami na całą wysokość ekranu */
    var tall: Boolean get() = sp.getBoolean("tall", false); set(v) = sp.edit().putBoolean("tall", v).apply()
    /** po uruchomieniu auta otwórz ostatni zestaw */
    var auto: Boolean get() = sp.getBoolean("auto", false); set(v) = sp.edit().putBoolean("auto", v).apply()
    /** aplikacja uruchamiana przed zestawem, np. Yanosik */
    var before: String? get() = sp.getString("before", null); set(v) = sp.edit().putString("before", v).apply()
    /** 1 przez puste okno, 2 oba okna naraz, 3 jedno po drugim */
    var way: Int get() = sp.getInt("way", 1).coerceIn(1, 3); set(v) = sp.edit().putInt("way", v).apply()
    /** pogoda: null = jeszcze nie wybrano, "off", "here" = tam, gdzie auto, albo „szerokość;długość;miasto” */
    var weather: String? get() = sp.getString("weather", null); set(v) = sp.edit().putString("weather", v).apply()
    /** adres pod przyciskiem „Dom”, zostaje na urządzeniu */
    var home: String? get() = sp.getString("home", null); set(v) = sp.edit().putString("home", v).apply()
    /** pasek wyszukiwania w Mapach */
    var maps: Boolean get() = sp.getBoolean("maps", true); set(v) = sp.edit().putBoolean("maps", v).apply()
    /** język jest wspólny dla całego launchera */
    val lang: String? = io.github.jkusa87art.launcher.Prefs(c).lang

    companion object {
        fun spot(s: String): Pair<Double, Double>? = s.split(';').let { p -> (p.getOrNull(0)?.toDoubleOrNull() ?: return null) to (p.getOrNull(1)?.toDoubleOrNull() ?: return null) }
    }
}
