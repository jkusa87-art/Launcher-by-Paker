package io.github.jkusa87art.launcher.car

import org.junit.Assert.*
import org.junit.Test
import java.util.TimeZone

class WeatherTest {
    private fun h(t: String, c: Int, s: String?) = """{"time":"$t","data":{"instant":{"details":{"air_temperature":$c}}${if (s == null) "" else ""","next_6_hours":{"summary":{"symbol_code":"$s"}}"""}}}"""
    private val json = """{"properties":{"timeseries":[${listOf(h("2027-01-01T09:00:00Z", 1, "cloudy"), h("2027-01-01T10:00:00Z", 2, "rain"), h("2027-01-01T18:00:00Z", -3, "snow"),
        h("2027-01-02T00:00:00Z", -6, "fog"), h("2027-01-02T12:00:00Z", 4, "clearsky_day"), h("2027-01-03T12:00:00Z", 5, "fair_day"), h("2027-01-04T12:00:00Z", 6, "lightsleet"), h("2027-01-05T12:00:00Z", 7, "cloudy"), h("2027-01-06T12:00:00Z", 7, null)).joinToString(",")}]}}"""
    private val at = 1798799400000L // 2027-01-01 10:30 UTC

    @Test fun prognoza() {
        val f = Sky.read(json, at, TimeZone.getTimeZone("UTC"))!!
        assertEquals(2.0, f.temp, 0.0); assertEquals("rain", f.code); assertEquals(4, f.days.size)
        assertEquals(-3.0, f.days[0].low, 0.0); assertEquals(2.0, f.days[0].high, 0.0)
        assertEquals(-6.0, f.days[1].low, 0.0); assertEquals("clearsky_day", f.days[1].code); assertEquals("lightsleet", f.days[3].code)
    }
    @Test fun smieci() { assertNull(Sky.read("{}", at)); assertNull(Sky.read("", at)); assertTrue(Sky.places("x").isEmpty()) }
    @Test fun rodzaje() { assertEquals(7, Sky.kind("heavyrainandthunder")); assertEquals(5, Sky.kind("lightsleetshowers_day")); assertEquals(1, Sky.kind("partlycloudy_night")); assertEquals(2, Sky.kind("cloudy")) }
    @Test fun stopnie() { assertEquals("32°", Sky.degrees(0.0, true)); assertEquals("-3°", Sky.degrees(-2.6, false)); assertEquals("0°", Sky.degrees(-0.4, false)) }
    @Test fun miejsce() { assertEquals(50.85 to 19.97, Prefs.spot("50.85;19.97;Włoszczowa")); assertNull(Prefs.spot("here")) }
}
