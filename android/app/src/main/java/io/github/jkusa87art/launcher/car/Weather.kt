package io.github.jkusa87art.launcher.car

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Resources
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import io.github.jkusa87art.launcher.BuildConfig
import io.github.jkusa87art.launcher.R
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

@android.annotation.TargetApi(28)
object Net {
    /** head dostaje połączenie z nagłówkami odpowiedzi. */
    fun get(u: String, head: (HttpURLConnection) -> Unit = {}): String {
        val h = (URL(u).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000; readTimeout = 20_000
            setRequestProperty("User-Agent", "LauncherByPaker/${BuildConfig.VERSION_NAME} (https://pakersoft.com; pakersoft@gmail.com)")
        }
        try { if (h.responseCode != 200) error("HTTP ${h.responseCode}"); head(h); return h.inputStream.use { it.readBytes().toString(Charsets.UTF_8) } } finally { h.disconnect() }
    }
}

@android.annotation.TargetApi(28)
class Place(val name: String, val about: String, val lat: Double, val lon: Double)
@android.annotation.TargetApi(28)
class Day(val at: Long, val low: Double, val high: Double, val code: String)
/** Pogoda teraz i najbliższe dni; pierwszy dzień to dzisiaj. */
@android.annotation.TargetApi(28)
class Forecast(val temp: Double, val code: String, val days: List<Day>)

/** Odpowiedzi serwisów; testy w WeatherTest. */
@android.annotation.TargetApi(28)
object Sky {
    fun read(json: String, at: Long, zone: TimeZone = TimeZone.getDefault()): Forecast? = runCatching {
        val t = JSONObject(json).getJSONObject("properties").getJSONArray("timeseries")
        val f = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val key = SimpleDateFormat("yyyyMMdd", Locale.ROOT).apply { timeZone = zone }
        val hour = SimpleDateFormat("H", Locale.ROOT).apply { timeZone = zone }
        class Hour(val at: Long, val temp: Double, val code: String?)
        val all = (0 until t.length()).map { i ->
            val o = t.getJSONObject(i); val d = o.getJSONObject("data")
            val s = (d.optJSONObject("next_1_hours") ?: d.optJSONObject("next_6_hours") ?: d.optJSONObject("next_12_hours"))?.optJSONObject("summary")?.optString("symbol_code")
            Hour(f.parse(o.getString("time"))!!.time, d.getJSONObject("instant").getJSONObject("details").getDouble("air_temperature"), s?.ifEmpty { null })
        }
        val now = all.lastOrNull { it.at <= at } ?: all.first()
        val today = key.format(Date(at))
        val days = all.filter { it.at >= now.at }.groupBy { key.format(Date(it.at)) }.filterKeys { it >= today }.toSortedMap().values.mapNotNull { h ->
            val noon = h.filter { it.code != null }.minByOrNull { kotlin.math.abs(hour.format(Date(it.at)).toInt() - 12) } ?: return@mapNotNull null
            Day(noon.at, h.minOf { it.temp }, h.maxOf { it.temp }, noon.code!!)
        }.take(4)
        Forecast(now.temp, now.code ?: return null, days)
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

/** Pogoda pod zegarem: tam, gdzie jest auto, albo dla wpisanego miasta. Pobierana tylko, gdy ekran główny jest widoczny. */
@android.annotation.TargetApi(28)
class Weather(private val c: Context, private val prefs: Prefs, private val show: () -> Unit) {
    private val ui = Handler(Looper.getMainLooper())
    @Volatile private var busy = false
    private var asked = 0L
    val fahrenheit = (prefs.lang ?: Locale.getDefault().language) == "en" && Resources.getSystem().configuration.locales[0].country in setOf("US", "LR", "BS", "BZ", "KY", "PW", "FM", "MH")
    /** null, gdy nie ma świeżej prognozy */
    var now: Forecast? = null; private set

    fun changed() { now = null; prefs.dev.edit().remove("sky").remove("skyAt").remove("skyNext").remove("skyPlace").apply(); show(); tick() }

    fun tick() {
        val w = prefs.weather
        if (w == null || w == "off") { if (now != null) { now = null; show() }; return }
        val at = (if (w == "here") here() else Prefs.spot(w)) ?: return
        val time = System.currentTimeMillis(); val dev = prefs.dev
        val old = time - dev.getLong("skyAt", 0)
        val fresh = if (old in 0..6 * HOUR) dev.getString("sky", null)?.let { Sky.read(it, time) } else null
        if (fresh != null || now != null) { now = fresh; show() }
        val moved = dev.getString("skyPlace", null)?.let(Prefs::spot)?.let { far(it, at) > 20_000 } ?: true
        val next = dev.getLong("skyNext", 0)
        // w trasie nowe miejsce najwyżej co kwadrans, na postoju co godzinę
        if (busy || (if (moved && fresh != null) old in 0..HOUR / 4 else time < next && next - time <= 3 * HOUR)) return
        busy = true
        Thread({
            var wait = HOUR / 4; var got: String? = null
            runCatching {
                // dwa miejsca po przecinku (ok. 1 km) wystarczą do pogody
                val json = Net.get(String.format(Locale.ROOT, "https://api.met.no/weatherapi/locationforecast/2.0/compact?lat=%.2f&lon=%.2f", at.first, at.second)) { h -> wait = (h.expiration - time).coerceIn(HOUR, 3 * HOUR) }
                Sky.read(json, time) ?: error("nieznana odpowiedź"); got = json
            }.onFailure { wait = HOUR / 12; Log.w("CarLauncher", "pogoda: $it") }
            ui.post {
                busy = false
                if (prefs.weather != w) { changed(); return@post }
                dev.edit().putLong("skyNext", time + wait).apply { got?.let { putString("sky", it); putLong("skyAt", time); putString("skyPlace", String.format(Locale.ROOT, "%.2f;%.2f", at.first, at.second)) } }.apply()
                if (got != null) { Log.i("CarLauncher", "pogoda pobrana"); tick() }
            }
        }, "pogoda").start()
    }

    fun allowed() = c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Przybliżone położenie: najpierw ostatnie znane systemowi, a gdy jest stare, jedno zapytanie. */
    @android.annotation.SuppressLint("MissingPermission") // sprawdza allowed()
    private fun here(): Pair<Double, Double>? {
        if (!allowed()) return null
        val m = c.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val all = runCatching { m.getProviders(true) }.getOrDefault(emptyList())
        val last = all.mapNotNull { p -> runCatching { m.getLastKnownLocation(p) }.getOrNull() }.maxByOrNull { it.time }
        val time = System.currentTimeMillis()
        if ((last == null || time - last.time > HOUR / 4) && time - asked !in 0..HOUR / 12) {
            asked = time
            val p = listOf("fused", LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER).firstOrNull { it in all }
            if (p != null && Build.VERSION.SDK_INT >= 30) runCatching { m.getCurrentLocation(p, null, c.mainExecutor) { l: Location? -> if (l != null) tick() } }.onFailure { Log.w("CarLauncher", "położenie: $it") }
        }
        return last?.let { it.latitude to it.longitude }
    }
    private fun far(a: Pair<Double, Double>, b: Pair<Double, Double>) = FloatArray(1).also { Location.distanceBetween(a.first, a.second, b.first, b.second, it) }[0]

    companion object {
        private const val HOUR = 3_600_000L
        private val WIKI = setOf("pl", "en", "de", "fr", "es", "it", "pt", "nl", "cs", "sk", "uk", "ru", "tr", "zh")
        /** null = brak połączenia */
        fun find(l: String, name: String): List<Place>? =
            runCatching { Sky.places(Net.get("https://${l.takeIf { it in WIKI } ?: "en"}.wikipedia.org/w/api.php?format=json&formatversion=2&action=query&generator=prefixsearch&gpslimit=20&redirects=1&prop=coordinates%7Cdescription&coprop=type%7Cglobe&colimit=20&gpssearch=" + Uri.encode(name))) }
                .onFailure { Log.w("CarLauncher", "miasto: $it") }.getOrNull()
    }
}
