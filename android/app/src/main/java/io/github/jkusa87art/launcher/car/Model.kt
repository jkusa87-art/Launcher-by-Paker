package io.github.jkusa87art.launcher.car

/** Zestaw dwóch aplikacji: co po lewej, co po prawej. Aplikacja to „pakiet/aktywność”. Testy w ModelTest. */
data class Pair2(val left: String, val right: String) {
    fun swap() = Pair2(right, left)
    override fun toString() = "$left|$right"

    companion object {
        private val APP = Regex("[\\w.]+/[\\w.$]+")
        fun of(s: String?): Pair2? = s?.split('|')?.takeIf { it.size == 2 && it.all(APP::matches) && it[0] != it[1] }?.let { Pair2(it[0], it[1]) }
        fun list(s: String?): List<Pair2> = s.orEmpty().lines().mapNotNull(::of).distinct()
        fun text(l: List<Pair2>) = l.distinct().joinToString("\n")
    }
}

object Known {
    const val MAPS = "com.google.android.apps.maps"
    private const val P = "io.github.jkusa87art."
    /** Co proponujemy obok Map przy pierwszym uruchomieniu, w tej kolejności. */
    val RIGHT = listOf(P + "radio", P + "video", "app.revanced.android.youtube", "app.rvx.android.youtube", "com.google.android.youtube", P + "music", P + "iptv", P + "webbrowser")
    /** Stałe miejsca w pasku nad aplikacjami, gdy akurat ich nie widać. */
    val SIDE = listOf("pl.neptis.yanosik", P + "radio/")
    private val FIRST = listOf(MAPS, "pl.neptis.yanosik") + RIGHT + P

    /** Aplikacje do jazdy na początku, reszta alfabetycznie. */
    fun rank(pkg: String): Int = FIRST.indexOfFirst { pkg == it || (it.endsWith('.') || it.startsWith("pl.neptis")) && pkg.startsWith(it) }.let { if (it < 0) FIRST.size else it }

    /** Pierwsze zestawy z tego, co jest zainstalowane; apps: pakiet -> aplikacja. */
    fun starter(apps: Map<String, String>): List<Pair2> {
        val l = apps[MAPS] ?: return emptyList()
        return RIGHT.mapNotNull { apps[it] }.map { Pair2(l, it) }
    }
}
