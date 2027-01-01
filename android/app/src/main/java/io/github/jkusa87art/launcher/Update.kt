package io.github.jkusa87art.launcher

import android.app.AlertDialog
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.util.concurrent.Executors
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory

/** Numery wersji i plik sum kontrolnych. Testy w UpdateTest. */
object Versions {
    fun parts(s: String?): List<Int>? = Regex("^v?(\\d{1,4})\\.(\\d{1,4})\\.(\\d{1,4})$").find(s.orEmpty())?.groupValues?.drop(1)?.map { it.toInt() }
    fun newer(a: String?, b: String?): Boolean {
        val x = parts(a) ?: return false; val y = parts(b) ?: return false
        for (i in 0..2) if (x[i] != y[i]) return x[i] > y[i]
        return false
    }
    /** Wersja z adresu, na który GitHub przekierowuje z /releases/latest. */
    fun tag(location: String?): String? = location?.substringAfter("/releases/tag/", "")?.removePrefix("v")?.takeIf { parts(it) != null }
    fun sum(text: String, file: String): String? = text.lines().map { it.trim().split(Regex("\\s+\\*?")) }.firstOrNull { it.size == 2 && it[1] == file }?.get(0)?.lowercase()?.takeIf { Regex("[0-9a-f]{64}").matches(it) }
}

/** Android 6 i 7 nie znają dzisiejszych urzędów certyfikacji, więc dostają ich listę od nas. Sprawdzanie certyfikatu zostaje pełne. */
object OldTls {
    private var made: SSLSocketFactory? = null
    @Synchronized fun get(c: Context): SSLSocketFactory? = if (Build.VERSION.SDK_INT >= 26) null else made ?: run {
        val store = KeyStore.getInstance(KeyStore.getDefaultType()).apply { load(null, null) }
        val pem = c.resources.openRawResource(R.raw.korzenie).use { it.readBytes().toString(Charsets.US_ASCII) }
        Regex("-----BEGIN CERTIFICATE-----[^-]+-----END CERTIFICATE-----").findAll(pem).forEachIndexed { n, m ->
            store.setCertificateEntry("k$n", CertificateFactory.getInstance("X.509").generateCertificate(m.value.byteInputStream()))
        }
        val t = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(store) }
        SSLContext.getInstance("TLS").apply { init(null, t.trustManagers, null) }.socketFactory.also { made = it }
    }
}

/** Nowa wersja z GitHuba: pytanie „Aktualizuj” albo „Pomiń”, pobranie, suma kontrolna i systemowy instalator. */
class Update(private val a: Base) {
    private val dev = a.prefs.dev
    private val work = Executors.newSingleThreadExecutor()
    private var found: String? = null
    private var box: AlertDialog? = null
    private var busy = false

    fun close() { box?.dismiss(); work.shutdown() }

    /** Wołane co minutę i przy każdym pokazaniu ekranu: sprawdza po włączeniu telewizora, a potem co 6 godzin. */
    fun tick() {
        if (busy) return
        if (found != null) return show()
        val now = System.currentTimeMillis()
        if (now - dev.getLong(AT, 0) in 0..6 * HOUR || now - dev.getLong(TRIED, 0) in 0..HOUR / 6 || !a.online()) return
        check(false)
    }

    fun check(hand: Boolean) {
        if (busy || work.isShutdown) return
        busy = true
        dev.edit().putLong(TRIED, System.currentTimeMillis()).apply()
        work.execute {
            val v = runCatching { latest() }.onFailure { Log.w(TAG, "aktualizacja: $it") }.getOrNull()
            Log.i(TAG, "aktualizacja: najnowsza $v, jest ${BuildConfig.VERSION_NAME}")
            a.runOnUiThread {
                busy = false
                if (v != null) dev.edit().putLong(AT, System.currentTimeMillis()).apply()
                if (Versions.newer(v, BuildConfig.VERSION_NAME) && (hand || dev.getString(SKIP, null) != v)) { found = v; if (hand) show() else a.window.decorView.postDelayed({ show() }, 2000) } // najpierw pytanie o przycisk Home
                else if (hand) say(if (v == null) a.getString(R.string.up_fail) else a.getString(R.string.up_none, BuildConfig.VERSION_NAME))
            }
        }
    }

    /** Okno pojawia się tylko nad spokojnym ekranem głównym, nigdy na innym oknie ani w trakcie uruchamiania aplikacji. */
    fun show() {
        val v = found ?: return
        if (box != null || a.isFinishing || !a.calm()) return
        box = Win(a).setTitle(R.string.up_title).setMessage(a.getString(R.string.up_text, v, BuildConfig.VERSION_NAME))
            .setPositiveButton(R.string.up_yes) { _, _ -> start(v) }
            .setNegativeButton(R.string.up_skip) { _, _ -> dev.edit().putString(SKIP, v).apply() }
            .setOnDismissListener { box = null; found = null }.show()
        box?.setCanceledOnTouchOutside(false)
        box?.getButton(AlertDialog.BUTTON_POSITIVE)?.requestFocus()
    }

    private fun allowed() = Build.VERSION.SDK_INT < 26 || a.packageManager.canRequestPackageInstalls()

    private fun start(v: String) {
        if (allowed()) return load(v)
        Win(a).setTitle(R.string.up_yes).setMessage(if (a is HomeActivity) R.string.up_allow else R.string.c_up_allow).setNegativeButton(android.R.string.cancel, null).setPositiveButton(android.R.string.ok) { _, _ ->
            dev.edit().putString(GO, v).putLong(GO_AT, System.currentTimeMillis()).commit() // po zgodzie Android potrafi zamknąć program
            val own = Uri.parse("package:${a.packageName}")
            // telewizory często nie mają ekranu zgody dla jednego programu, wtedy otwieramy najbliższy istniejący
            for (i in listOf(Intent("android.settings.MANAGE_UNKNOWN_APP_SOURCES", own), Intent("android.settings.MANAGE_UNKNOWN_APP_SOURCES"), Intent(Settings.ACTION_SECURITY_SETTINGS), Intent(Settings.ACTION_SETTINGS)))
                if (runCatching { a.startActivity(i) }.isSuccess) break
        }.show()
    }

    /** Powrót z ekranu zgody: dokańczamy to, o co użytkownik już poprosił. */
    fun back() {
        val v = dev.getString(GO, null)
        if (v != null) {
            val fresh = System.currentTimeMillis() - dev.getLong(GO_AT, 0) in 0..HOUR / 6
            if (!fresh || allowed()) dev.edit().remove(GO).apply()
            if (fresh && allowed() && Versions.newer(v, BuildConfig.VERSION_NAME)) return load(v)
        }
        show()
    }

    private fun say(s: String) = Toast.makeText(a, s, Toast.LENGTH_LONG).show()

    private fun load(v: String) {
        if (busy || work.isShutdown) return
        busy = true; say(a.getString(R.string.up_get, v))
        work.execute {
            val f = File(a.cacheDir, "update.apk")
            val r = runCatching {
                val from = "$SITE/releases/download/v$v"
                val want = Versions.sum(open("$from/SHA256SUMS.txt").run { try { inputStream.use { it.readBytes().toString(Charsets.UTF_8) } } finally { disconnect() } }, APK) ?: error("brak sumy")
                val md = MessageDigest.getInstance("SHA-256"); var size = 0L
                val h = open("$from/$APK")
                try { h.inputStream.use { i -> f.outputStream().use { o ->
                    val b = ByteArray(65536)
                    while (true) { val n = i.read(b); if (n < 0) break; size += n; if (size > 50_000_000) error("za duży plik"); md.update(b, 0, n); o.write(b, 0, n) }
                } } } finally { h.disconnect() }
                if (md.digest().joinToString("") { "%02x".format(it) } != want) error("zła suma kontrolna")
                Log.i(TAG, "aktualizacja: suma zgodna, $size B")
                @Suppress("DEPRECATION") val p = a.packageManager.getPackageArchiveInfo(f.path, 0)
                if (p?.packageName != a.packageName || !Versions.newer(p?.versionName, BuildConfig.VERSION_NAME)) error("nie ten program")
                install(f)
            }
            f.delete()
            r.exceptionOrNull()?.let { Log.w(TAG, "aktualizacja: $it") }
            a.runOnUiThread { busy = false; if (r.isFailure) say(a.getString(R.string.up_fail)) }
        }
    }

    /** Podpis sprawdza Android: aktualizacja z innym kluczem nie zostanie zainstalowana. */
    private fun install(f: File) {
        val pi = a.packageManager.packageInstaller
        pi.mySessions.forEach { s -> runCatching { pi.abandonSession(s.sessionId) } }
        val id = pi.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(a.packageName); setSize(f.length())
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED) // użytkownik już wybrał „Aktualizuj”
        })
        pi.openSession(id).use { s ->
            s.openWrite("launcher", 0, f.length()).use { o -> f.inputStream().use { it.copyTo(o) }; s.fsync(o) }
            dev.edit().putLong(BACK, System.currentTimeMillis()).putString(FROM, BuildConfig.VERSION_NAME).commit()
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            s.commit(PendingIntent.getBroadcast(a, 0, Intent(a, UpdateDone::class.java), flags).intentSender)
        }
    }

    /** GitHub bez API, więc bez limitu zapytań: /releases/latest przekierowuje na najnowsze wydanie. */
    private fun latest(): String? {
        val h = connect("$SITE/releases/latest")
        try { return Versions.tag(h.getHeaderField("Location")) ?: error("HTTP ${h.responseCode}") } finally { h.disconnect() }
    }

    private fun open(from: String): HttpURLConnection {
        var u = from
        repeat(6) {
            val h = connect(u)
            when (h.responseCode) {
                200 -> return h
                301, 302, 303, 307, 308 -> { val to = URL(URL(u), h.getHeaderField("Location")).toString(); h.disconnect(); if (SITE.startsWith("https:") && !to.startsWith("https:")) error("nie https"); u = to }
                else -> { val n = h.responseCode; h.disconnect(); error("HTTP $n") }
            }
        }
        error("za dużo przekierowań")
    }

    private fun connect(u: String): HttpURLConnection {
        fun one(tls: SSLSocketFactory?) = (URL(u).openConnection() as HttpURLConnection).apply {
            if (tls != null) (this as? HttpsURLConnection)?.sslSocketFactory = tls
            instanceFollowRedirects = false; connectTimeout = 15_000; readTimeout = 20_000
            setRequestProperty("User-Agent", "LauncherByPaker/${BuildConfig.VERSION_NAME}")
            responseCode
        }
        return try { one(null) } catch (e: SSLException) { one(OldTls.get(a) ?: throw e) }
    }

    companion object {
        private const val TAG = "Launcher"
        private const val SITE = BuildConfig.UPDATE
        private const val APK = "Launcher-Android.apk"
        private const val HOUR = 3_600_000L
        const val AT = "upAt"; const val TRIED = "upTried"
        private const val SKIP = "upSkip"; private const val GO = "upGo"; private const val GO_AT = "upGoAt"; private const val BACK = "upBack"; private const val FROM = "upFrom"

        /** Program właśnie sam się zaktualizował, więc trzeba wrócić na ekran główny. Stara wersja nie może tu dać „tak”, bo zasłoniłaby okno instalatora. */
        fun justDone(c: Context) = Prefs(c).dev.run { System.currentTimeMillis() - getLong(BACK, 0) in 0..180_000 && getString(FROM, BuildConfig.VERSION_NAME) != BuildConfig.VERSION_NAME }
    }
}

/** Odpowiedź instalatora i koniec aktualizacji. */
class UpdateDone : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            if (Update.justDone(c)) runCatching { c.startActivity(Intent(c, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            return
        }
        when (val s = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            // CLEAR_TASK: bez tego Android 6–11 pokazuje porzucone okno poprzedniej próby, które już nic nie instaluje
            PackageInstaller.STATUS_PENDING_USER_ACTION -> @Suppress("DEPRECATION") i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)?.let { n -> runCatching { c.startActivity(n.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) }.onFailure { fail(c) } }
            PackageInstaller.STATUS_SUCCESS, PackageInstaller.STATUS_FAILURE_ABORTED -> {}
            else -> { Log.w("Launcher", "instalator: $s ${i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}"); fail(c) }
        }
    }
    private fun fail(c: Context) = Toast.makeText(c, R.string.up_fail, Toast.LENGTH_LONG).show()
}
