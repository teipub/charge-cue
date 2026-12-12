package io.teipub.chargecue.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MacAddressTest {
    @Test
    fun normalizesCommonFormats() {
        val expected = "AA:BB:CC:DD:EE:0F"
        assertEquals(expected, MacAddress.normalize("aa-bb-cc-dd-ee-0f"))
        assertEquals(expected, MacAddress.normalize("AABBCCDDEE0F"))
        assertEquals(expected, MacAddress.normalize("dev_AA_BB_CC_DD_EE_0F"))
        assertEquals(expected, MacAddress.normalize(" aa:bb:cc:dd:ee:0f "))
    }

    @Test
    fun rejectsNonMac() {
        assertNull(MacAddress.normalize("BAT0"))
        assertNull(MacAddress.normalize("AABBCCDDEE"))
        assertNull(MacAddress.normalize("GGBBCCDDEEFF"))
    }
}
