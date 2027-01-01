package io.github.jkusa87art.launcher.car

import io.github.jkusa87art.launcher.Versions
import org.junit.Assert.*
import org.junit.Test

class ModelTest {
    private val m = "${Known.MAPS}/com.google.android.maps.MapsActivity"; private val r = "io.github.jkusa87art.radio/.MainActivity"
    @Test fun zapis() { val l = listOf(Pair2(m, r), Pair2(r, m)); assertEquals(l, Pair2.list(Pair2.text(l))); assertEquals(Pair2(r, m), Pair2(m, r).swap()) }
    @Test fun smieci() { assertNull(Pair2.of(null)); assertNull(Pair2.of("x")); assertNull(Pair2.of("$m|$m")); assertNull(Pair2.of("$m|; rm")); assertTrue(Pair2.list("").isEmpty()) }
    @Test fun pierwszeZestawy() {
        assertEquals(listOf(Pair2(m, r)), Known.starter(mapOf(Known.MAPS to m, "io.github.jkusa87art.radio" to r, "inna.apka" to "inna.apka/.A")))
        assertTrue(Known.starter(mapOf("io.github.jkusa87art.radio" to r)).isEmpty())
    }
    @Test fun kolejnosc() { assertEquals(0, Known.rank(Known.MAPS)); assertEquals(1, Known.rank("pl.neptis.yanosik.mobi.android")); assertTrue(Known.rank("io.github.jkusa87art.radio") < Known.rank("io.github.jkusa87art.office")); assertTrue(Known.rank("io.github.jkusa87art.office") < Known.rank("com.android.chrome")) }
    @Test fun wersje() { assertTrue(Versions.newer("0.2.0", "0.1.9")); assertFalse(Versions.newer("0.1.0", "0.1.0")) }
}
