package io.github.jkusa87art.launcher.tabs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TabTest {
    private val a = "com.a/com.a.Main"; private val b = "com.b/.Main\$X"; private val c = "com.c/com.c.C"

    @Test fun zapisIOdczyt() { val l = listOf(Tab(0, listOf(a)), Tab(3, listOf(a, b))); assertEquals(l, Tab.read(Tab.text(l))) }
    @Test fun zleWpisySaPomijane() {
        for (s in listOf("", "a", "0;", "x;$a", "0;$a|$a", "0;$a|$b|$c", "0;zło")) assertNull(s, Tab.of(s))
        assertEquals(listOf(Tab(1, listOf(c))), Tab.read("śmieci\n1;$c\n2;")); assertEquals(emptyList<Tab>(), Tab.read(null))
    }
    @Test fun kazdaNowaMaInnyOdcien() {
        var l = emptyList<Tab>(); repeat(Tab.TINTS.size) { l = Tab.add(l, listOf(a)) }
        assertEquals(Tab.TINTS.size, l.map { it.tint }.distinct().size)
        val less = l.filter { it.tint != 2 }; assertEquals(2, Tab.add(less, listOf(b)).last().tint)
    }
    @Test fun najwyzejDwanascie() { var l = emptyList<Tab>(); repeat(20) { l = Tab.add(l, listOf(a)) }; assertEquals(Tab.MAX, l.size); assertEquals(Tab.MAX, Tab.read(Tab.text(l + l)).size) }
    @Test fun odcienPozaZakresemWraca() = assertEquals(1, Tab.of("9;$a")!!.tint)
}
