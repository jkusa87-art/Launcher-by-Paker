package io.github.jkusa87art.launcher

import org.json.JSONObject

/** Zdjęcie z Wikimedia Commons razem z podpisem, którego wymaga licencja. */
data class Photo(val file: String, val url: String, val credit: String)

/** Odpowiedzi API Wikimedia Commons; testy w CommonsTest. */
object Commons {
    const val API = "https://commons.wikimedia.org/w/api.php?format=json&action=query"
    val CATEGORIES = listOf("Featured pictures of landscapes", "Featured pictures of mountains")

    fun titles(json: String): List<String> {
        val a = JSONObject(json).optJSONObject("query")?.optJSONArray("categorymembers") ?: return emptyList()
        return (0 until a.length()).map { a.getJSONObject(it).getString("title") }.filter { it.endsWith(".jpg", true) || it.endsWith(".jpeg", true) }
    }

    /** tall: telefon w pionie przycina zdjęcie do środka, więc bierzemy wyższe i większe */
    fun photos(json: String, tall: Boolean = false): List<Photo> {
        val pages = JSONObject(json).optJSONObject("query")?.optJSONObject("pages") ?: return emptyList()
        val out = ArrayList<Photo>()
        for (k in pages.keys()) {
            val i = pages.getJSONObject(k).optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
            val w = i.optInt("width"); val h = i.optInt("height")
            if (w < 1920 || h < 1 || if (tall) h < 2400 || w < 3840 || w.toDouble() / h !in .5..1.6 else w.toDouble() / h !in 1.4..2.4) continue // tylko zdjęcia, które wypełnią ekran 16:9
            val url = i.optString("thumburl")
            if (!Regex("https://[a-z]+\\.wikimedia\\.org/.*").matches(url)) continue
            val m = i.optJSONObject("extmetadata") ?: continue
            fun meta(n: String) = plain(m.optJSONObject(n)?.optString("value") ?: "")
            val license = meta("LicenseShortName")
            val author = meta("Artist").take(60)
            if (license.isEmpty() || author.isEmpty()) continue // bez autora i licencji nie pokazujemy
            out += Photo("p" + k.trimStart('-') + ".jpg", url, "$author · $license · Wikimedia Commons")
        }
        return out
    }

    fun plain(html: String) = html.replace(Regex("<[^>]*>"), " ").replace("&amp;", "&").replace("&quot;", "\"").replace("&#039;", "'")
        .replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">").replace(Regex("\\s+"), " ").trim()
}
