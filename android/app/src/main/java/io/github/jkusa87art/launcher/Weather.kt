package io.github.jkusa87art.launcher

import android.content.Context
import android.content.res.Resources
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

class Place(val name: String, val about: String, val lat: Double, val lon: Double)

/** Odpowiedzi serwisów; testy w WeatherTest. */
object Sky {
    /** Temperatura i symbol na teraz z prognozy MET Norway. */
    fun now(json: String, at: Long): Pair<Double, String>? = runCatching {
        val t = JSONObject(json).getJSONObject("properties").getJSONArray("timeseries")
        val f = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }
        var hit = t.getJSONObject(0)
        for (i in 0 until t.length()) { val o = t.getJSONObject(i); if (f.parse(o.getString("time"))!!.time > at) break; hit = o }
        val d = hit.getJSONObject("data")
        val code = (d.optJSONObject("next_1_hours") ?: d.getJSONObject("next_6_hours")).getJSONObject("summary").getString("symbol_code")
        d.getJSONObject("instant").getJSONObject("details").getDouble("air_temperature") to code
    }.getOrNull()

    /** Miejscowości z Wikipedii: tylko hasła ze współrzędnymi na Ziemi, miejscowości przed innymi miejscami. */
    fun places(json: String): List<Place> = runCatching {
        val p = JSONObject(json).optJSONObject("query")?.optJSONArray("pages") ?: return emptyList()
        (0 until p.length()).map { p.getJSONObject(it) }.filter { it.optJSONArray("coordinates") != null }.mapNotNull { o ->
            val c = o.getJSONArray("coordinates").getJSONObject(0)
            if (c.optString("globe", "earth") != "earth") return@mapNotNull null
            Triple(if (c.optString("type") in TOWN) 0 else 1, o.optInt("index"), Place(o.getString("title"), o.optString("description"), c.getDouble("lat"), c.getDouble("lon")))
        }.sortedWith(compareBy({ it.first }, { it.second })).map { it.third }.take(8)
    }.getOrDefault(emptyList())
    private val TOWN = setOf("city", "adm3rd", "adm2nd")

    fun text(code: String) = when (kind(code)) {
        0 -> R.string.w_clear; 1 -> R.string.w_part; 3 -> R.string.w_fog; 4 -> R.string.w_rain; 5 -> R.string.w_sleet; 6 -> R.string.w_snow; 7 -> R.string.w_storm; else -> R.string.w_cloud
    }
    fun icon(code: String) = when (kind(code)) {
        0 -> if (code.endsWith("_night")) R.drawable.w_moon else R.drawable.w_sun
        1 -> if (code.endsWith("_night")) R.drawable.w_part_night else R.drawable.w_part
        3 -> R.drawable.w_fog; 4 -> R.drawable.w_rain; 5, 6 -> R.drawable.w_snow; 7 -> R.drawable.w_storm; else -> R.drawable.w_cloud
    }
    /** 0 pogodnie, 1 małe zachmurzenie, 2 chmury, 3 mgła, 4 deszcz, 5 deszcz ze śniegiem, 6 śnieg, 7 burza */
    fun kind(code: String) = when {
        "thunder" in code -> 7; "sleet" in code -> 5; "snow" in code -> 6; "rain" in code -> 4
        code.startsWith("fog") -> 3; code.startsWith("clearsky") -> 0; code.startsWith("fair") || code.startsWith("partlycloudy") -> 1; else -> 2
    }

    fun degrees(c: Double, f: Boolean) = "${(if (f) c * 9 / 5 + 32 else c).roundToInt()}°"
}

/** Pogoda przy zegarze: tylko dla miasta wpisanego przez użytkownika, najwyżej raz na godzinę i tylko, gdy ekran główny jest widoczny. */
class Weather(private val c: Context, private val prefs: Prefs, private val show: (String, Int) -> Unit) {
    private val ui = Handler(Looper.getMainLooper())
    @Volatile private var busy = false
    private val fahrenheit = @Suppress("DEPRECATION") ((prefs.lang ?: "en") == "en" && Resources.getSystem().configuration.locale.country in setOf("US", "LR", "BS", "BZ", "KY", "PW", "FM", "MH"))

    fun changed() { prefs.dev.edit().remove("sky").remove("skyNext").apply(); tick() }

    fun tick() {
        val at = prefs.spot
        if (at == null) { show("", 0); return }
        val now = System.currentTimeMillis()
        val old = prefs.dev.getString("sky", null)?.split(';')
        val age = now - (old?.getOrNull(2)?.toLongOrNull() ?: 0)
        val temp = old?.getOrNull(0)?.toDoubleOrNull()
        if (temp != null && age in 0..3 * HOUR) show("${Sky.degrees(temp, fahrenheit)}  ${c.getString(Sky.text(old[1]))}", Sky.icon(old[1])) else show("", 0)
        val next = prefs.dev.getLong("skyNext", 0)
        if (busy || now < next && next - now <= 3 * HOUR) return
        busy = true
        Thread({
            var wait = HOUR / 4
            var got: String? = null
            runCatching {
                // dwa miejsca po przecinku (ok. 1 km) wystarczą do pogody
                val json = Net.get(c, String.format(Locale.ROOT, "https://api.met.no/weatherapi/locationforecast/2.0/compact?lat=%.2f&lon=%.2f", at.first, at.second)) { h -> wait = (h.expiration - now).coerceIn(HOUR, 3 * HOUR) }
                val s = Sky.now(json, now) ?: error("nieznana odpowiedź")
                got = "${s.first};${s.second};$now"
            }.onFailure { wait = HOUR / 4; Log.w("Launcher", "pogoda: $it") }
            ui.post {
                busy = false
                if (prefs.spot != at) { changed(); return@post } // w międzyczasie zmieniono miasto
                prefs.dev.edit().putLong("skyNext", now + wait).apply { got?.let { putString("sky", it) } }.apply()
                if (got != null) { Log.i("Launcher", "pogoda: $got"); tick() }
            }
        }, "pogoda").start()
    }

    companion object {
        private const val HOUR = 3_600_000L
        private val WIKI = setOf("pl", "en", "de", "fr", "es", "it", "pt", "nl", "cs", "sk", "uk", "ru", "tr", "zh")
        /** null = brak połączenia */
        fun find(c: Context, name: String): List<Place>? {
            val l = Locale.getDefault().language.takeIf { it in WIKI } ?: "en"
            return runCatching { Sky.places(Net.get(c, "https://$l.wikipedia.org/w/api.php?format=json&formatversion=2&action=query&generator=prefixsearch&gpslimit=20&redirects=1&prop=coordinates%7Cdescription&coprop=type%7Cglobe&colimit=20&gpssearch=" + Uri.encode(name))) }
                .onFailure { Log.w("Launcher", "miasto: $it") }.getOrNull()
        }
    }
}
