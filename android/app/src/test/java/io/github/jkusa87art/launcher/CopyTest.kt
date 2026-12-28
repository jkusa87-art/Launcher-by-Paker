package io.github.jkusa87art.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class CopyTest {
    @Test fun wDwieStrony() {
        val all = mapOf("wall" to 1, "glass" to 70, "next" to true, "hidden" to setOf("a/.B"), "order.WATCH" to "a\nb", "auto" to "HDMI1", "pin" to "sekret", "obce" to 5)
        val s = Copy.write(all)
        assertFalse("PIN nie trafia do kopii", "sekret" in s)
        assertEquals(all - "pin" - "obce", Copy.read(s))
    }
    @Test fun zleWartosci() {
        assertEquals(emptyMap<String, Any>(), Copy.read("""{"app":"launcher-by-paker","format":1,"data":{"tile":9999,"glass":101,"wall":"x","pin":"a:b","next":3}}"""))
        assertNull(Copy.read("""{"app":"inny","format":1,"data":{}}""")); assertNull(Copy.read("to nie json"))
    }
}
