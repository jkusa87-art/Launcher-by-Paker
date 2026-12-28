package io.github.jkusa87art.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateTest {
    @Test fun wersje() {
        assertTrue(Versions.newer("0.10.0", "0.9.9")); assertTrue(Versions.newer("v1.0.0", "0.99.0"))
        assertFalse(Versions.newer("0.3.0", "0.3.0")); assertFalse(Versions.newer("0.2.9", "0.3.0")); assertFalse(Versions.newer(null, "0.3.0")); assertFalse(Versions.newer("0.4", "0.3.0"))
        assertEquals("0.3.0", Versions.tag("https://github.com/jkusa87-art/Launcher-by-Paker/releases/tag/v0.3.0"))
        assertNull(Versions.tag("https://github.com/login")); assertNull(Versions.tag(null)); assertNull(Versions.tag("https://github.com/x/y/releases/tag/../v1"))
    }
    @Test fun sumy() {
        val h = "a".repeat(64)
        assertEquals(h, Versions.sum("${"b".repeat(64)}  Inny.apk\n$h  Launcher-Android.apk\n", "Launcher-Android.apk"))
        assertNull(Versions.sum("abc  Launcher-Android.apk", "Launcher-Android.apk")); assertNull(Versions.sum("", "Launcher-Android.apk"))
    }
    private val dark = 0xFF101522.toInt()
    private val white = 0xFFFFFFFF.toInt()
    @Test fun tloBanera() {
        val w = 16; val h = 9; val p = IntArray(w * h) { dark }
        for (x in 6..9) p[4 * w + x] = white
        val half = 0xFF888A91.toInt(); p[4 * w + 5] = half // wygładzony brzeg litery
        val k = Art.flat(p, w, h); assertEquals(0x101522, k)
        val o = Art.cut(p, w, h, k)
        assertEquals(0, o[0]); assertEquals(white, o[4 * w + 7])
        assertTrue((o[4 * w + 5] ushr 24) in 120..136); assertTrue((o[4 * w + 5] and 255) > 250)
    }
    @Test fun jasneIZdjeciaBezZmian() {
        assertEquals(-1, Art.flat(IntArray(144) { white }, 16, 9))
        assertEquals(-1, Art.flat(IntArray(144) { (0xFF shl 24) or (it % 60) }, 16, 9))
        assertEquals(-1, Art.flat(IntArray(144), 16, 9))
    }
}
