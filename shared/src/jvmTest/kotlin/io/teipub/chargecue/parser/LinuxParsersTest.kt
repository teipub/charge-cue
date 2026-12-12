package io.teipub.chargecue.parser

import io.teipub.chargecue.model.BatteryComponent.MAIN
import io.teipub.chargecue.model.DeviceMerger
import kotlin.test.Test
import kotlin.test.assertEquals

class LinuxParsersTest {
    @Test
    fun bluezReadsDevicesAndBattery1() {
        val devices = BluezParser.parse(fixture("linux/busctl.json")).associateBy { it.id }

        assertEquals(3, devices.size) // 어댑터 객체는 제외
        val mouse = devices.getValue("AA:BB:CC:00:03:01")
        assertEquals("내 마우스", mouse.name) // Alias 우선
        assertEquals(64, mouse.level(MAIN))
        assertEquals(true, mouse.isConnected)

        assertEquals(emptyList(), devices.getValue("AA:BB:CC:00:03:02").readings) // Battery1 없음
        assertEquals(false, devices.getValue("AA:BB:CC:00:03:03").isConnected)
    }

    @Test
    fun upowerReadsOnlyBluetoothDevices() {
        val devices = UpowerParser.parse(fixture("linux/upower.txt")).associateBy { it.id }

        assertEquals(setOf("AA:BB:CC:00:03:01", "AA:BB:CC:00:03:02"), devices.keys) // BAT0, AC, DisplayDevice 제외
        assertEquals(40, devices.getValue("AA:BB:CC:00:03:02").level(MAIN))
        assertEquals("MX Master 3", devices.getValue("AA:BB:CC:00:03:01").name)
    }

    @Test
    fun upowerFillsMissingBluezBattery() {
        val merged = DeviceMerger.merge(
            listOf(BluezParser.parse(fixture("linux/busctl.json")), UpowerParser.parse(fixture("linux/upower.txt"))),
        ).associateBy { it.id }

        assertEquals(64, merged.getValue("AA:BB:CC:00:03:01").level(MAIN)) // BlueZ 우선
        val headset = merged.getValue("AA:BB:CC:00:03:02")
        assertEquals(40, headset.level(MAIN)) // upower로 보완
        assertEquals("bluez+upower", headset.source)
    }

    @Test
    fun emptyOutput() {
        assertEquals(emptyList(), BluezParser.parse(""))
        assertEquals(emptyList(), BluezParser.parse("""{"type":"a{oa{sa{sv}}}","data":[{}]}"""))
        assertEquals(emptyList(), UpowerParser.parse(""))
    }
}
