package io.teipub.chargecue.parser

import io.teipub.chargecue.model.BatteryComponent.MAIN
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WindowsParserTest {
    @Test
    fun groupsPnpNodesByMac() {
        val devices = PnpJsonParser.parse(fixture("windows/pnp.json")).associateBy { it.id }

        assertEquals(3, devices.size) // PAN 노드는 MAC이 없어 제외
        val headset = devices.getValue("AA:BB:CC:00:02:01")
        assertEquals("WH-1000XM5", headset.name) // 기기 노드 이름 우선
        assertEquals(85, headset.level(MAIN))
        assertEquals(true, headset.isConnected)

        val mouse = devices.getValue("AA:BB:CC:00:02:02")
        assertEquals(true, mouse.isConnected)
        assertEquals(emptyList(), mouse.readings) // BLE HID는 잔량 미노출일 수 있음

        assertEquals(false, devices.getValue("AA:BB:CC:00:02:03").isConnected)
    }

    @Test
    fun singleObjectAndEmptyOutput() {
        val single = """{"InstanceId":"BTHLE\\DEV_AABBCC000202\\7&3B","Name":"Mouse","Battery":40,"Connected":null}"""
        val device = PnpJsonParser.parse(single).single()
        assertEquals(40, device.level(MAIN))
        assertEquals(true, device.isConnected) // 연결 상태를 못 읽으면 잔량 보고 여부로 추정

        assertEquals(emptyList(), PnpJsonParser.parse(""))
        assertEquals(emptyList(), PnpJsonParser.parse("[]"))
        assertEquals(emptyList(), PnpJsonParser.parse("[null]"))
    }

    @Test
    fun extractsMacFromInstanceIds() {
        assertEquals("AA:BB:CC:DD:EE:FF", PnpJsonParser.extractMac("BTHENUM\\DEV_AABBCCDDEEFF\\7&1&0&BLUETOOTHDEVICE_AABBCCDDEEFF"))
        assertEquals("AA:BB:CC:DD:EE:FF", PnpJsonParser.extractMac("BTHENUM\\{0000111E-0000-1000-8000-00805F9B34FB}_LOCALMFG&005D\\7&2A1C3E4F&0&AABBCCDDEEFF_C00000000"))
        assertEquals("AA:BB:CC:DD:EE:FF", PnpJsonParser.extractMac("BTHLE\\DEV_aabbccddeeff\\7&3B4C5D6E&0&AABBCCDDEEFF"))
        assertNull(PnpJsonParser.extractMac("BTH\\MS_BTHPAN\\7&9F8E7D6C&0&2"))
    }
}
