package io.github.jkusa87art.launcher.tabs

/** Zakładka: jedna aplikacja albo dwie obok siebie („pakiet/aktywność”) i numer odcienia. Zakładka 0, czyli pulpit, jest zawsze i nie ma jej na liście. */
data class Tab(val tint: Int, val apps: List<String>) {
    override fun toString() = "$tint;${apps.joinToString("|")}"

    companion object {
        /** odcienie, na których biały napis jest czytelny */
        val TINTS = intArrayOf(0xFF2563C9.toInt(), 0xFF247430.toInt(), 0xFF6A4BC4.toInt(), 0xFF0F7C80.toInt(), 0xFFC02A6B.toInt(), 0xFFB45309.toInt(), 0xFFB91C1C.toInt(), 0xFF475569.toInt())
        const val MAX = 12
        private val APP = Regex("[\\w.]+/[\\w.$]+")

        fun of(s: String): Tab? {
            val (t, a) = s.split(';').takeIf { it.size == 2 } ?: return null
            val l = a.split('|'); val n = t.toIntOrNull() ?: return null
            return Tab(n.mod(TINTS.size), l).takeIf { l.size in 1..2 && l.all(APP::matches) && l.distinct().size == l.size }
        }
        fun read(s: String?): List<Tab> = s.orEmpty().lines().mapNotNull(::of).take(MAX)
        fun text(l: List<Tab>) = l.joinToString("\n")
        /** Aplikacje pod zakładkami w pasku: najpierw stałe (Yanosik, Radio), potem ostatnio używane, bez tych, które właśnie widać. */
        fun more(fixed: List<String>, used: List<String>, shown: List<String>, max: Int = 3): List<String> = (fixed + used).distinct().filter { it !in shown }.take(max)
        /** Ostatnio używane, od najnowszej. */
        fun used(l: List<String>, key: String, max: Int = 6): List<String> = (listOf(key) + l).distinct().filter(APP::matches).take(max)
        /** Nowa zakładka dostaje pierwszy wolny odcień, więc każda wygląda inaczej. */
        fun add(l: List<Tab>, apps: List<String>): List<Tab> = if (l.size >= MAX) l else l + Tab((0 until TINTS.size).firstOrNull { n -> l.none { it.tint == n } } ?: l.size.mod(TINTS.size), apps)
    }
}
