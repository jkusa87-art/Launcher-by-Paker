package io.github.jkusa87art.launcher

import android.app.Activity
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast

/** Kopia ustawień w pliku. Telewizory często nie mają okna wyboru plików, więc działa też bez niego. */
object Backup {
    const val SAVE = 11
    const val LOAD = 12
    /** Układ telewizora i telefonu to różne rzeczy, więc każdy ma swój plik. */
    private val phone get() = Device.kind(Device.app) == Kind.PHONE
    private val NAME get() = if (phone) "Launcher-telefon-kopia.json" else "Launcher-TV-kopia.json"

    /** Okno wyboru plików, o ile jest prawdziwe (Android TV miewa atrapę). */
    private fun picker(c: Context, action: String): Intent? {
        val i = Intent(action).addCategory(Intent.CATEGORY_OPENABLE).setType(if (action == Intent.ACTION_CREATE_DOCUMENT) "application/json" else "*/*")
        val r = i.resolveActivity(c.packageManager) ?: return null
        return if ("stub" in r.packageName.lowercase() || "Stub" in r.className) null else i
    }

    fun save(a: Activity, prefs: Prefs) {
        if (Build.VERSION.SDK_INT >= 29) {
            val ok = runCatching {
                val dir = if (phone) "Download/Paker/Launcher" else "Download/Paker/Launcher TV"
                own(a).forEach { a.contentResolver.delete(it, null, null) }
                val v = ContentValues().apply { put(MediaStore.Downloads.DISPLAY_NAME, NAME); put(MediaStore.Downloads.MIME_TYPE, "application/json"); put(MediaStore.Downloads.RELATIVE_PATH, dir) }
                val u = a.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v)!!
                a.contentResolver.openOutputStream(u)!!.use { it.write(prefs.export().toByteArray()) }
                Toast.makeText(a, a.getString(R.string.backup_done, "$dir/$NAME"), Toast.LENGTH_LONG).show()
            }.isSuccess
            if (ok) return
        }
        val i = picker(a, Intent.ACTION_CREATE_DOCUMENT)
        if (i == null || runCatching { a.startActivityForResult(i.putExtra(Intent.EXTRA_TITLE, NAME), SAVE) }.isFailure) Toast.makeText(a, R.string.cannot_open, Toast.LENGTH_LONG).show()
    }

    fun load(a: Activity, prefs: Prefs, done: () -> Unit) {
        own(a).firstOrNull()?.let { return ask(a, prefs, it, done) }
        val i = picker(a, Intent.ACTION_OPEN_DOCUMENT)
        if (i == null || runCatching { a.startActivityForResult(i, LOAD) }.isFailure) Toast.makeText(a, R.string.backup_none, Toast.LENGTH_LONG).show()
    }

    private fun own(c: Context): List<Uri> {
        if (Build.VERSION.SDK_INT < 29) return emptyList()
        return runCatching {
            c.contentResolver.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Downloads._ID), "${MediaStore.Downloads.DISPLAY_NAME} LIKE '${NAME.removeSuffix(".json")}%'", null, "${MediaStore.Downloads.DATE_MODIFIED} DESC")!!.use { q ->
                ArrayList<Uri>().apply { while (q.moveToNext()) add(ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, q.getLong(0))) }
            }
        }.getOrDefault(emptyList())
    }

    fun write(a: Activity, prefs: Prefs, u: Uri) {
        val ok = runCatching { a.contentResolver.openOutputStream(u, "wt")!!.use { it.write(prefs.export().toByteArray()) } }.isSuccess
        Toast.makeText(a, if (ok) a.getString(R.string.backup_done, NAME) else a.getString(R.string.cannot_open), Toast.LENGTH_LONG).show()
    }

    fun ask(a: Activity, prefs: Prefs, u: Uri, done: () -> Unit) {
        val text = runCatching { a.contentResolver.openInputStream(u)!!.use { s ->
            val b = ByteArray(1_000_000); var n = 0
            while (n < b.size) { val k = s.read(b, n, b.size - n); if (k < 0) break; n += k }
            String(b, 0, n)
        } }.getOrDefault("")
        if (Copy.read(text) == null) { Toast.makeText(a, R.string.backup_bad, Toast.LENGTH_LONG).show(); return done() }
        Win(a).setMessage(R.string.backup_ask).setPositiveButton(R.string.load) { _, _ -> prefs.import(text) }.setNegativeButton(android.R.string.cancel, null)
            .setOnDismissListener { done() }.show()
    }
}

/** Kopia otwarta w menedżerze plików. Samo wczytanie robi ekran główny, bo tam jest też PIN. */
class ImportActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val u = intent?.data
        if (u != null && u.scheme == "content") startActivity(Intent(this, HomeActivity::class.java).setAction(HomeActivity.IMPORT).setData(u).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION))
        finish()
    }
}
