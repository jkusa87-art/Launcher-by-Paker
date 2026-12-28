package io.github.jkusa87art.launcher

/** Rzędy ekranu głównego, w kolejności od góry. */
enum class Row { INPUTS, NEXT, WATCH, TOOLS, GAMES, SETTINGS }

/** Czysta logika układu, bez Androida: testy w ModelTest. */
object Model {
    private const val PAKER = "io.github.jkusa87art."

    /** Aplikacje do oglądania i słuchania; kolejność = domyślna kolejność w rzędzie. */
    private val WATCH = listOf(
        PAKER + "iptv", PAKER + "video", PAKER + "radio", PAKER + "music",
        "com.netflix.", "com.google.android.youtube", "com.hbo", "com.wbd.", "com.max.", "com.disney.", "com.amazon.amazonvideo", "com.amazon.avod",
        "com.skyshowtime", "com.canal", "com.apple.atve", "pl.tvn", "pl.redge", "pl.tvp", "pl.cyfrowypolsat", "pl.polsat", "pl.onet.vod", "com.rakuten", "com.viaplay",
        "com.cda", "pl.cda", "ar.tvplayer", "org.xbmc", "org.videolan", "com.plexapp", "org.jellyfin", "tv.emby", "com.stremio", "tv.twitch", "com.dazn", "com.eurosport",
        "com.spotify", "com.google.android.apps.youtube.music", "deezer.android", "com.aspiro.tidal", "tunein.", "com.google.android.videos",
        "com.mxtech", "com.brouken", "is.xyz.mpv", "com.nathnetwork", "com.gse", "com.plus", "pl.play", "com.orange.pl", "com.vectra", "com.mubi", "com.crunchyroll", "com.bbc", "uk.co.bbc", "de.zdf", "de.ard", "tv.arte", "tv.pluto", "com.tubitv")
    private val TOOLS = listOf("io.github.jkusa87art.pakermenedzer", PAKER, "pl.paker.", "com.android.vending")

    /** category: ApplicationInfo.category (0 gra, 1 dźwięk, 2 wideo), -1 gdy nieznana. */
    fun rowOf(pkg: String, category: Int, isGame: Boolean): Row = when {
        pkg == "com.google.android.tv" || pkg == "com.android.tv" -> Row.WATCH // Kanały na żywo
        WATCH.any { pkg.startsWith(it) } -> Row.WATCH
        pkg.startsWith(PAKER) -> Row.TOOLS
        category == 0 || isGame -> Row.GAMES
        category == 1 || category == 2 -> Row.WATCH
        else -> Row.TOOLS
    }

    /** Miejsce w domyślnej kolejności: znane najpierw, reszta alfabetycznie za nimi. */
    fun rank(row: Row, pkg: String): Int {
        val l = if (row == Row.WATCH) WATCH else TOOLS
        val i = l.indexOfFirst { pkg.startsWith(it) }
        return if (i < 0) l.size else i
    }

    /** Kolejność użytkownika, a nowe (jeszcze nieustawione) na końcu w kolejności domyślnej. */
    fun arrange(saved: List<String>, present: List<String>): List<String> {
        val here = present.toHashSet()
        val first = saved.filter { it in here }.distinct()
        val used = first.toHashSet()
        return first + present.filter { it !in used }
    }

    fun move(list: List<String>, key: String, by: Int): List<String> {
        val i = list.indexOf(key)
        if (i < 0) return list
        val to = (i + by).coerceIn(0, list.size - 1)
        return list.toMutableList().apply { add(to, removeAt(i)) }
    }
}
