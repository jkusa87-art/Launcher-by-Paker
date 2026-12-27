package io.github.jkusa87art.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelTest {
    @Test fun rzedy() {
        assertEquals(Row.WATCH, Model.rowOf("io.github.jkusa87art.iptv", -1, false))
        assertEquals(Row.WATCH, Model.rowOf("com.netflix.ninja", -1, false))
        assertEquals(Row.WATCH, Model.rowOf("com.nieznana.telewizja", 2, false))
        assertEquals(Row.TOOLS, Model.rowOf("com.google.android.tv.remote.service", -1, false))
        assertEquals(Row.TOOLS, Model.rowOf("io.github.jkusa87art.paker", -1, false))
        assertEquals(Row.TOOLS, Model.rowOf("com.nieznany.program", -1, false))
        assertEquals(Row.GAMES, Model.rowOf("com.jakas.gra", 0, false))
        assertEquals(Row.GAMES, Model.rowOf("com.stara.gra", -1, true))
    }
    @Test fun domyslnaKolejnosc() {
        assertTrue(Model.rank(Row.WATCH, "io.github.jkusa87art.iptv") < Model.rank(Row.WATCH, "com.netflix.ninja"))
        assertTrue(Model.rank(Row.WATCH, "com.netflix.ninja") < Model.rank(Row.WATCH, "com.zzz"))
    }
    @Test fun noweNaKoncuUsunieteZnikaja() = assertEquals(listOf("c", "a", "n"), Model.arrange(listOf("c", "x", "a", "c"), listOf("a", "c", "n")))
    @Test fun przesuwanie() {
        val l = listOf("a", "b", "c")
        assertEquals(listOf("b", "a", "c"), Model.move(l, "b", -1))
        assertEquals(listOf("c", "a", "b"), Model.move(l, "c", -99))
        assertEquals(l, Model.move(l, "c", 1))
        assertEquals(l, Model.move(l, "brak", 1))
    }
}
