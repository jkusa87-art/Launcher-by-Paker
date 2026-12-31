package io.github.jkusa87art.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WeatherTest {
    private fun hour(t: String, c: Double, s: String) = """{"time":"$t","data":{"instant":{"details":{"air_temperature":$c}},"next_1_hours":{"summary":{"symbol_code":"$s"}}}}"""
    private val json = """{"properties":{"timeseries":[${hour("2026-12-31T12:00:00Z", 6.9, "cloudy")},${hour("2026-12-31T13:00:00Z", 7.5, "partlycloudy_day")},${hour("2026-12-31T14:00:00Z", 7.1, "lightrain")}]}}"""

    @Test fun biezacaGodzina() {
        val h13 = 1798722000000L // 2026-12-31 13:00 UTC
        assertEquals(7.5 to "partlycloudy_day", Sky.now(json, h13 + 1))
        assertEquals(6.9 to "cloudy", Sky.now(json, 0)); assertEquals(7.1 to "lightrain", Sky.now(json, h13 * 2)); assertNull(Sky.now("{}", h13))
    }
    @Test fun symbole() {
        assertEquals(listOf(0, 1, 1, 2, 3, 4, 5, 6, 7, 7), listOf("clearsky_night", "fair_day", "partlycloudy_night", "cloudy", "fog", "lightrainshowers_day", "heavysleet", "snow", "rainandthunder", "snowandthunder").map { Sky.kind(it) })
    }
    @Test fun stopnie() { assertEquals("0°", Sky.degrees(-.4, false)); assertEquals("-3°", Sky.degrees(-3.2, false)); assertEquals("46°", Sky.degrees(7.5, true)) }
    @Test fun miasta() {
        val p = Sky.places("""{"query":{"pages":[{"title":"Zamek","index":1,"coordinates":[{"lat":1,"lon":2,"type":null,"globe":"earth"}]},{"title":"Osoba","index":2},{"title":"Krater","index":3,"coordinates":[{"lat":1,"lon":2,"globe":"moon"}]},{"title":"Włoszczowa","index":4,"description":"miasto","coordinates":[{"lat":50.85,"lon":19.97,"type":"city","globe":"earth"}]}]}}""")
        assertEquals(listOf("Włoszczowa", "Zamek"), p.map { it.name }); assertEquals(50.85, p[0].lat, .001); assertEquals(emptyList<Place>(), Sky.places("""{"batchcomplete":true}"""))
    }
}
