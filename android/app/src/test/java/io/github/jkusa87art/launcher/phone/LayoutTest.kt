package io.github.jkusa87art.launcher.phone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class LayoutTest {
    private fun c(vararg k: String) = k.map { Cell(listOf(it)) }
    private fun s(l: List<Cell>) = l.joinToString(" ") { if (it.folder) "${it.name}(${it.keys.joinToString(",")})" else it.keys[0] }
    private fun d(home: List<Cell>, dock: List<Cell>, from: Pos, to: Pos, side: Int) = Layout.drop(listOf(home, dock), from, to, side, "F").joinToString(" | ") { s(it) }

    @Test fun zapisIOdczyt() {
        val l = c("a/.A", "b/.B") + Cell(listOf("c/.C", "d/.D"), "Zdjęcia i \"wideo\"") + Cell(listOf("e/.E", "f/.F"), "")
        assertEquals(l, Layout.read(Layout.write(l)))
        assertEquals(emptyList<Cell>(), Layout.read("zepsute")); assertEquals(emptyList<Cell>(), Layout.read(null))
    }
    @Test fun kolejnosc() {
        assertEquals("b c a d | x", d(c("a", "b", "c", "d"), c("x"), Pos(0, 0), Pos(0, 2), 1))
        assertEquals("b a c d | x", d(c("a", "b", "c", "d"), c("x"), Pos(0, 0), Pos(0, 2), -1))
        assertEquals("d a b c | x", d(c("a", "b", "c", "d"), c("x"), Pos(0, 3), Pos(0, 0), -1))
        assertEquals("a b c d | x", d(c("a", "b", "c", "d"), c("x"), Pos(0, 1), Pos(0, 1), 1))
    }
    @Test fun foldery() {
        assertEquals("F(b,a) c | x", d(c("a", "b", "c"), c("x"), Pos(0, 0), Pos(0, 1), 0))
        assertEquals("b c | F(x,a)", d(c("a", "b", "c"), c("x"), Pos(0, 0), Pos(1, 0), 0))
        val f = listOf(Cell(listOf("p", "q"), "Gry"))
        assertEquals("Gry(p,q,a) | x", d(c("a") + f, c("x"), Pos(0, 0), Pos(0, 1), 0))
        assertEquals("folder na aplikacji tylko zmienia miejsce", "Gry(p,q) a | x", d(c("a") + f, c("x"), Pos(0, 1), Pos(0, 0), 0))
    }
    @Test fun pasek() {
        assertEquals("b | x a", d(c("a", "b"), c("x"), Pos(0, 0), Pos(1, 0), 1))
        assertEquals("pełny pasek", "a b | 1 2 3 4 5", d(c("a", "b"), c("1", "2", "3", "4", "5"), Pos(0, 0), Pos(1, 2), 1))
        assertEquals("a 1 b | 2", d(c("a", "b"), c("1", "2"), Pos(1, 0), Pos(0, 0), 1))
        assertEquals("pusty ekran", " | 2", d(emptyList(), c("1", "2"), Pos(1, 0), Pos(0, 0), 1).replace("1 |", " |"))
    }
    @Test fun usuwanieIWyjmowanie() {
        val l = c("a") + Cell(listOf("b", "c"), "F") + c("d")
        assertEquals("a b d", s(Layout.remove(l, "c"))); assertEquals("a F(b,c)", s(Layout.remove(l, "d")))
        assertEquals("a b c d", s(Layout.pull(l, 1, "c")))
        assertSame(l, Layout.add(l, "b")); assertEquals("a F(b,c) d e", s(Layout.add(l, "e")))
    }
    @Test fun odinstalowane() {
        val l = c("a", "b") + Cell(listOf("b", "c"), "F")
        assertEquals(listOf(0 to "a", 2 to "F(c)"), Layout.shown(l) { it != "b" }.map { it.index to s(listOf(it.value)) })
    }
    @Test fun szukanie() {
        assertEquals("zolw lodz", Find.fold(" Żółw ŁÓDŹ ")); assertEquals(0, Find.rank("mapy google", "ma")); assertEquals(1, Find.rank("mapy google", "goo"))
        assertEquals(2, Find.rank("mapy google", "oogl")); assertEquals(-1, Find.rank("mapy google", "x")); assertEquals(-1, Find.rank("mapy google", "o"))
    }
}
