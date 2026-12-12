package io.teipub.chargecue.i18n

import io.teipub.chargecue.alert.AlertDirection
import io.teipub.chargecue.alert.AlertNotification
import io.teipub.chargecue.alert.AlertTarget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class I18nTest {
    @Test
    fun languageMapping() {
        assertSame(KoStrings, I18n.forLanguage("ko"))
        assertSame(KoStrings, I18n.forLanguage("ko-KR"))
        assertSame(KoStrings, I18n.forLanguage("KO"))
        assertSame(EnStrings, I18n.forLanguage("en"))
        assertSame(EnStrings, I18n.forLanguage("ja"))
        assertSame(EnStrings, I18n.forLanguage(null))
    }

    @Test
    fun englishNotifications() {
        val saved = I18n.strings
        try {
            I18n.strings = EnStrings
            val low = AlertNotification("id", "Mouse", AlertTarget.MAIN, AlertDirection.LOW, 18, 20)
            assertEquals("Mouse at 20% or below", low.title)
            assertEquals("Now 18%", low.body)
            val high = AlertNotification("id", "Pods", AlertTarget.LEFT, AlertDirection.HIGH, 80, 80)
            assertEquals("Pods (Left) at 80% or above", high.title)
        } finally {
            I18n.strings = saved
        }
    }
}
