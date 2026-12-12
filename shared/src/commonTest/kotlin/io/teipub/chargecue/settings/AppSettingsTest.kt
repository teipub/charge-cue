package io.teipub.chargecue.settings

import kotlin.test.Test
import kotlin.test.assertEquals

class AppSettingsTest {
    @Test
    fun defaultsMatchPrd() {
        val e = AppSettings().effective("X")
        assertEquals(true, e.lowEnabled)
        assertEquals(20, e.lowThreshold)
        assertEquals(true, e.highEnabled)
        assertEquals(80, e.highThreshold)
        assertEquals(5, e.hysteresis)
        assertEquals(60 * 60_000L, e.cooldownMillis)
        assertEquals(60, AppSettings().pollIntervalSeconds)
    }

    @Test
    fun clampsOutOfRangeValues() {
        val s = AppSettings(
            defaults = AlertDefaults(lowThreshold = 0, highThreshold = 150, hysteresis = 50, cooldownMinutes = -1),
            pollIntervalSeconds = 5,
        ).normalized()
        assertEquals(1, s.defaults.lowThreshold)
        assertEquals(100, s.defaults.highThreshold)
        assertEquals(20, s.defaults.hysteresis)
        assertEquals(0, s.defaults.cooldownMinutes)
        assertEquals(30, s.pollIntervalSeconds)
    }

    @Test
    fun highIsAlwaysAboveLow() {
        val e = AppSettings(devices = mapOf("X" to DeviceSettings(lowThreshold = 50, highThreshold = 40))).effective("X")
        assertEquals(50, e.lowThreshold)
        assertEquals(51, e.highThreshold)
    }

    @Test
    fun repeatMinutesDefaultsToOffAndIsNormalized() {
        assertEquals(0L, AppSettings().effective("x").repeatMillis)
        assertEquals(30 * 60_000L, AppSettings(defaults = AlertDefaults(repeatMinutes = 30)).effective("x").repeatMillis)
        assertEquals(0, AppSettings(defaults = AlertDefaults(repeatMinutes = -5)).normalized().defaults.repeatMinutes)
        assertEquals(1440, AppSettings(defaults = AlertDefaults(repeatMinutes = 9999)).normalized().defaults.repeatMinutes)
    }
}
