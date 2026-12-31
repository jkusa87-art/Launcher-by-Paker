package io.github.jkusa87art.launcher

import android.content.Context
import java.net.HttpURLConnection
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/** Wspólne połączenie: tapety, pogoda i wyszukiwanie miasta. */
object Net {
    fun open(c: Context, u: String) = (URL(u).openConnection() as HttpURLConnection).apply {
        OldTls.get(c)?.let { (this as? HttpsURLConnection)?.sslSocketFactory = it }
        connectTimeout = 15_000; readTimeout = 20_000
        setRequestProperty("User-Agent", "LauncherByPaker/${BuildConfig.VERSION_NAME} (https://pakersoft.com; pakersoft@gmail.com)")
    }

    /** head dostaje połączenie z nagłówkami odpowiedzi. */
    fun get(c: Context, u: String, head: (HttpURLConnection) -> Unit = {}): String {
        val h = open(c, u)
        try { if (h.responseCode != 200) error("HTTP ${h.responseCode}"); head(h); return h.inputStream.use { it.readBytes().toString(Charsets.UTF_8) } } finally { h.disconnect() }
    }
}
