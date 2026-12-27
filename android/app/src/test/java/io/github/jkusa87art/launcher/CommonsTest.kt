package io.github.jkusa87art.launcher

import org.junit.Assert.assertEquals
import org.junit.Test

class CommonsTest {
    private fun page(id: Int, w: Int, h: Int, artist: String, url: String = "https://upload.wikimedia.org/a.jpg") =
        """"$id":{"imageinfo":[{"width":$w,"height":$h,"thumburl":"$url","extmetadata":{"Artist":{"value":"$artist"},"LicenseShortName":{"value":"CC BY-SA 4.0"}}}]}"""

    @Test fun tytuly() = assertEquals(listOf("File:A.jpg"), Commons.titles("""{"query":{"categorymembers":[{"title":"File:A.jpg"},{"title":"File:B.svg"}]}}"""))
    @Test fun wybor() {
        val j = """{"query":{"pages":{${page(1, 4000, 2500, "<a href='x'>Jan &amp; Ola</a>")},${page(2, 2000, 3000, "Pion")},${page(3, 4000, 2500, "")},${page(4, 4000, 2500, "Obcy", "https://example.com/a.jpg")}}}}"""
        assertEquals(listOf(Photo("p1.jpg", "https://upload.wikimedia.org/a.jpg", "Jan & Ola · CC BY-SA 4.0 · Wikimedia Commons")), Commons.photos(j))
    }
    @Test fun puste() { assertEquals(emptyList<Photo>(), Commons.photos("{}")); assertEquals(emptyList<String>(), Commons.titles("{}")) }
}
