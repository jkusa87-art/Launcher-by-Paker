package io.github.jkusa87art.launcher

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassTest {
    @Test fun jednolityZostaje() { val p = IntArray(20 * 12) { 0xFF336699.toInt() }; assertArrayEquals(p, Glass.blur(p, 20, 12, 5)) }
    @Test fun krawedzSieRozmywa() {
        val o = Glass.blur(IntArray(40 * 10) { if (it % 40 < 20) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }, 40, 10, 3)
        val row = (0 until 40).map { o[5 * 40 + it] and 255 }
        assertTrue(row[0] == 0 && row[39] == 255 && row[19] in 90..165 && row.zipWithNext().all { (a, b) -> b >= a })
    }
}
