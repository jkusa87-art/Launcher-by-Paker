package io.github.jkusa87art.launcher

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.Log
import java.net.HttpURLConnection
import java.net.URL

/** „Kontynuuj oglądanie”: niedokończone filmy, które aplikacje same zgłaszają do Androida TV. Czytane tylko na tym telewizorze, po zgodzie użytkownika. */
object WatchNext {
    const val PERMISSION = "android.permission.READ_TV_LISTINGS"

    fun allowed(c: Context) = Build.VERSION.SDK_INT >= 26 && c.checkSelfPermission(PERMISSION) == android.content.pm.PackageManager.PERMISSION_GRANTED

    fun items(c: Context, prefs: Prefs, start: (Intent) -> Unit): List<Item> {
        if (!prefs.next || !allowed(c)) return emptyList()
        val out = ArrayList<Item>()
        val hidden = prefs.hidden.mapTo(HashSet()) { it.substringBefore('/') }
        runCatching {
            c.contentResolver.query(Uri.parse("content://android.media.tv/watch_next_program"), arrayOf("_id", "package_name", "title", "episode_title", "poster_art_uri", "intent_uri", "last_engagement_time_utc_millis"), null, null, null)?.use { q ->
                val rows = ArrayList<Pair<Long, Item>>()
                while (q.moveToNext() && rows.size < 60) {
                    val pkg = q.getString(1) ?: continue
                    if (pkg in hidden) continue
                    val i = intent(c, pkg, q.getString(5) ?: continue) ?: continue
                    val title = q.getString(2)?.takeIf { it.isNotBlank() } ?: continue
                    val app = runCatching { c.packageManager.getApplicationInfo(pkg, 0) }.getOrNull()
                    val item = Item("next.${q.getLong(0)}", title, q.getString(3)?.takeIf { it.isNotBlank() } ?: app?.loadLabel(c.packageManager)?.toString().orEmpty(), owner = pkg) { start(i) }
                    val art = q.getString(4)
                    item.load = {
                        val b = art?.let { runCatching { poster(c, it) }.getOrNull() }
                        if (b != null) { item.wide = true; item.art = b }
                        else item.art = app?.let { Items.draw(it.loadIcon(c.packageManager), 96, 96) }
                    }
                    rows += q.getLong(6) to item
                }
                rows.sortByDescending { it.first }
                out += rows.take(12).map { it.second }
            }
        }.onFailure { Log.w("Launcher", "kontynuuj: $it") }
        return out
    }

    /** Otwieramy tylko ekran aplikacji, która zgłosiła ten tytuł, i bez przekazywania jej naszych uprawnień. */
    private fun intent(c: Context, pkg: String, uri: String): Intent? = runCatching {
        val i = Intent.parseUri(uri, Intent.URI_INTENT_SCHEME)
        i.selector = null; i.component = i.component?.takeIf { it.packageName == pkg }; i.setPackage(pkg)
        i.flags = Intent.FLAG_ACTIVITY_NEW_TASK
        i
    }.getOrNull()

    private fun poster(c: Context, u: String): Bitmap? {
        val bytes = when {
            u.startsWith("content://") || u.startsWith("android.resource://") -> c.contentResolver.openInputStream(Uri.parse(u))!!.use { it.readBytes() }
            u.startsWith("https://") -> { val h = URL(u).openConnection() as HttpURLConnection; h.connectTimeout = 6000; h.readTimeout = 8000
                try { if (h.responseCode != 200 || h.contentLength > 8_000_000) return null; h.inputStream.use { it.readBytes() } } finally { h.disconnect() } }
            else -> return null
        }
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        o.inSampleSize = maxOf(1, Integer.highestOneBit(maxOf(1, o.outWidth / 360))); o.inJustDecodeBounds = false; o.inPreferredConfig = Bitmap.Config.RGB_565
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
    }
}
