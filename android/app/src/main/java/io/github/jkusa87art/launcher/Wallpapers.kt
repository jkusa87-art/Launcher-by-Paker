package io.github.jkusa87art.launcher

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.sin

/** Zmieniające się tapety. Zegar chodzi tylko wtedy, gdy ekran główny jest widoczny, a obraz znika z pamięci, gdy działa inna aplikacja. */
class Wallpapers(private val c: Context, private val prefs: Prefs, private val view: WallView, private val credit: (String) -> Unit) {
    private val dir = File(c.filesDir, "wall").apply { mkdirs() }
    private val index = File(dir, "index.json")
    private val ui = Handler(Looper.getMainLooper())
    private val work = Executors.newSingleThreadExecutor { Thread(it, "tapety").apply { priority = Thread.MIN_PRIORITY } }
    private val low = (c.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).isLowRamDevice
    private val phone = Device.kind(c) == Kind.PHONE
    /** ile zdjęć trzymamy; na telefonie są większe, więc mniej */
    private val KEEP = if (phone) 8 else 12
    private var running = false
    private var shown = false
    private val tick = Runnable { next() }

    fun start() {
        running = true
        if (!shown) show(false) else plan()
        work.execute { runCatching { refresh() }.onFailure { Log.w("Launcher", "tapety: $it") } }
    }

    fun stop() { running = false; ui.removeCallbacks(tick) }

    /** Inna aplikacja jest na wierzchu: oddajemy pamięć. */
    fun drop() { if (!running) { shown = false; view.show(null, null, false) } }

    fun next() { prefs.dev.edit().putInt("at", prefs.dev.getInt("at", 0) + 1).apply(); show(true) }

    fun changed() { show(true); work.execute { runCatching { refresh() } } }

    /** Ta sama tapeta narysowana od nowa, np. po włączeniu matowego szkła. */
    fun again() { if (shown) show(false) }

    private fun plan() {
        ui.removeCallbacks(tick)
        if (!running || prefs.wall == 2) return
        val left = prefs.dev.getLong("since", 0) + prefs.minutes * 60_000L - System.currentTimeMillis()
        ui.postDelayed(tick, left.coerceIn(2_000L, prefs.minutes * 60_000L))
    }

    private fun show(animate: Boolean) {
        val at = prefs.dev.getInt("at", 0); val mode = prefs.wall
        if (animate) prefs.dev.edit().putLong("since", System.currentTimeMillis()).apply()
        shown = true
        work.execute {
            val list = if (mode == 0) read() else emptyList()
            var text = ""
            var b: Bitmap? = null
            if (mode == 0 && list.isNotEmpty()) {
                val p = list[at.mod(list.size)]
                b = decode(File(dir, p.file)); if (b != null) text = p.credit
            }
            val m = c.resources.displayMetrics
            if (mode == 3) b = runCatching { if (phone) Photos.own(c).let { l -> if (l.isEmpty()) null else decode(l[at.mod(l.size)]) } else Photos.pick(c, at, if (low) 1280 else 1920) }.getOrNull()
            if (b == null && (mode == 4 || phone && mode != 2)) b = Look.wall(m.widthPixels / 2, m.heightPixels / 2)
            if (b == null && mode != 2) b = drawn(at) // brak internetu: własny rysunek
            val soft = if (b != null && prefs.frost) runCatching { Glass.soft(b, view.width.takeIf { it > 0 } ?: m.widthPixels, view.height.takeIf { it > 0 } ?: m.heightPixels) }.onFailure { Log.w("Launcher", "szkło: $it") }.getOrNull() else null
            ui.post { if (shown) { view.show(b, soft, animate); credit(text) }; plan() }
        }
    }

    private fun decode(f: File): Bitmap? = if (phone) fit(f) else runCatching {
        BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply {
            inPreferredConfig = if (low || Build.VERSION.SDK_INT < 26) Bitmap.Config.RGB_565 else Bitmap.Config.HARDWARE
        })
    }.getOrNull()

    /** Telefon: od razu w rozmiarze ekranu i przycięte do środka, żeby duże zdjęcie nie zajmowało pamięci. */
    @android.annotation.TargetApi(28)
    private fun fit(f: File): Bitmap? = runCatching {
        val m = c.resources.displayMetrics; val w = view.width.takeIf { it > 0 } ?: m.widthPixels; val h = view.height.takeIf { it > 0 } ?: m.heightPixels
        android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(f)) { d, i, _ ->
            val k = maxOf(w / i.size.width.toFloat(), h / i.size.height.toFloat()); val ww = maxOf(w, (i.size.width * k).toInt()); val hh = maxOf(h, (i.size.height * k).toInt())
            d.setTargetSize(ww, hh); val x = (ww - w) / 2; val y = (hh - h) / 2; d.crop = android.graphics.Rect(x, y, x + w, y + h)
        }
    }.onFailure { Log.w("Launcher", "zdjęcie: $it") }.getOrNull()

    private fun read(): List<Photo> = runCatching {
        val a = JSONArray(index.readText())
        (0 until a.length()).map { a.getJSONObject(it) }.map { Photo(it.getString("file"), it.getString("url"), it.getString("credit")) }.filter { File(dir, it.file).length() > 0 }
    }.getOrDefault(emptyList())

    private fun write(l: List<Photo>) {
        val a = JSONArray()
        for (p in l) a.put(JSONObject().put("file", p.file).put("url", p.url).put("credit", p.credit))
        val t = File(dir, "index.tmp"); t.writeText(a.toString()); t.renameTo(index)
    }

    /** Trzymamy 12 zdjęć; raz na dobę 4 najstarsze wymieniają się na nowe. */
    private fun refresh() {
        if (prefs.wall != 0) return
        var have = read()
        val now = System.currentTimeMillis()
        val daily = now - prefs.dev.getLong("fresh", 0) > 86_400_000L
        if (have.size >= KEEP && !daily) return
        if (phone && (c.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager).isActiveNetworkMetered) return // zdjęcia tylko przez Wi-Fi
        if (now - prefs.dev.getLong("tried", 0) in 0..600_000L && have.isNotEmpty()) return
        prefs.dev.edit().putLong("tried", now).apply()
        val names = Commons.CATEGORIES.flatMap { Commons.titles(get("${Commons.API}&list=categorymembers&cmtype=file&cmlimit=500&cmtitle=" + Uri.encode("Category:$it"))) }.distinct().shuffled().take(24)
        Log.i("Launcher", "tapety: ${names.size} propozycji")
        if (names.isEmpty()) return
        val width = if (phone) 3840 else if (low) 1280 else 1920
        val had = have.map { it.file }.toSet()
        val fresh = Commons.photos(get("${Commons.API}&prop=imageinfo&iiprop=url%7Csize%7Cextmetadata&iiextmetadatafilter=Artist%7CLicenseShortName&iiurlwidth=$width&titles=" + Uri.encode(names.joinToString("|"))), phone).filter { it.file !in had }
        Log.i("Launcher", "tapety: ${fresh.size} pasuje")
        var need = if (have.size < KEEP) KEEP - have.size else if (phone) 2 else 4
        for (p in fresh) {
            if (need <= 0) break
            val t = File(dir, "nowe.tmp")
            if (!runCatching { save(p.url, t) }.getOrDefault(false) || !t.renameTo(File(dir, p.file))) { t.delete(); continue }
            val first = have.isEmpty()
            have = have + p; need--
            write(have)
            if (first) ui.post { if (running) show(true) }
        }
        if (have.size > KEEP) { have = have.takeLast(KEEP); write(have) }
        val keep = have.map { it.file }.toSet()
        dir.listFiles()?.forEach { if (it.name.endsWith(".jpg") && it.name !in keep) it.delete() }
        if (need <= 0) prefs.dev.edit().putLong("fresh", now).apply()
    }

    private fun get(u: String) = Net.get(c, u)

    private fun save(u: String, to: File): Boolean {
        val h = Net.open(c, u)
        try {
            if (h.responseCode != 200) { Log.w("Launcher", "zdjęcie: HTTP ${h.responseCode}"); return false }
            val size = h.contentLength
            h.inputStream.use { i -> to.outputStream().use { o -> i.copyTo(o) } }
            return to.length() > 10_000 && (size <= 0 || to.length() == size.toLong())
        } finally { h.disconnect() }
    }

    /** Własne tapety: fale w kolorach Paker, rysowane na telewizorze, bez pobierania. */
    private fun drawn(at: Int): Bitmap {
        val w = 960; val h = 540
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val g = Canvas(b)
        val k = SKIES[at.mod(SKIES.size)]
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        p.shader = LinearGradient(0f, 0f, w * .3f, h.toFloat(), k[0], k[1], Shader.TileMode.CLAMP); g.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p); p.shader = null
        for (n in 0..2) {
            val path = Path(); path.moveTo(0f, h.toFloat())
            for (x in 0..w step 8) path.lineTo(x.toFloat(), (h * (.5 + n * .16) + sin(x / (150.0 + n * 40) + n * 1.9 + at * .7) * (46 - n * 9)).toFloat())
            path.lineTo(w.toFloat(), h.toFloat()); path.close()
            p.color = k[2 + n]; g.drawPath(path, p)
        }
        return b
    }

    companion object {
        private val SKIES = arrayOf(
            intArrayOf(0xFF10203F.toInt(), 0xFF2B4C86.toInt(), 0xFF5A4B8C.toInt(), 0xFFB9605A.toInt(), 0xFF14264A.toInt()),
            intArrayOf(0xFF2A1733.toInt(), 0xFFB4553C.toInt(), 0xFFF08A24.toInt(), 0xFF8C3B4A.toInt(), 0xFF25152F.toInt()),
            intArrayOf(0xFF0C2B33.toInt(), 0xFF2E7F7B.toInt(), 0xFF1F5F6B.toInt(), 0xFF17474F.toInt(), 0xFF0B252C.toInt()),
            intArrayOf(0xFF1B2433.toInt(), 0xFF5D7086.toInt(), 0xFF43566B.toInt(), 0xFF2E3E52.toInt(), 0xFF172130.toInt()),
        )
    }
}
