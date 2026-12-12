package io.teipub.chargecue.parser

import io.teipub.chargecue.model.BatteryComponent.CASE
import io.teipub.chargecue.model.BatteryComponent.LEFT
import io.teipub.chargecue.model.BatteryComponent.MAIN
import io.teipub.chargecue.model.BatteryComponent.RIGHT
import io.teipub.chargecue.model.DeviceMerger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class MacParsersTest {
    @Test
    fun systemProfilerRealOutputListsDevicesWithoutBattery() {
        val devices = SystemProfilerParser.parse(fixture("macos/system_profiler_magic.json"))

        val connected = devices.filter { it.isConnected }
        assertEquals(listOf("테스트의 Magic Keyboard", "테스트의 Magic Mouse"), connected.map { it.name })
        assertEquals(listOf("AA:BB:CC:00:00:02", "AA:BB:CC:00:00:01"), connected.map { it.id })
        assertTrue(devices.all { it.readings.isEmpty() }, "이 OS 버전에서는 Magic 기기 잔량이 system_profiler에 없다")
        assertEquals(3, devices.count { !it.isConnected })
    }

    @Test
    fun systemProfilerReadsAirPodsComponents() {
        val devices = SystemProfilerParser.parse(fixture("macos/system_profiler_airpods.json")).associateBy { it.name }

        val airpods = devices.getValue("AirPods Pro")
        assertEquals(mapOf(LEFT to 80, RIGHT to 75, CASE to 50), airpods.readings.associate { it.component to it.level })
        assertEquals(90, devices.getValue("WH-1000XM5").level(MAIN))
        assertEquals(false, devices.getValue("Old Speaker").isConnected)
    }

    @Test
    fun ioregReadsTopLevelBatteryPercentOnly() {
        val devices = IoregParser.parse(fixture("macos/ioreg_magic.plist")).associateBy { it.id }

        assertEquals(2, devices.size)
        val mouse = devices.getValue("AA:BB:CC:00:00:01")
        assertEquals("테스트의 Magic Mouse", mouse.name)
        assertEquals(59, mouse.level(MAIN)) // 자식 엔트리의 BatteryPercent(1)는 무시
        assertEquals(53, devices.getValue("AA:BB:CC:00:00:02").level(MAIN))
    }

    @Test
    fun mergedMacSourcesCombineNameAndBattery() {
        val merged = DeviceMerger.merge(
            listOf(
                SystemProfilerParser.parse(fixture("macos/system_profiler_magic.json")),
                IoregParser.parse(fixture("macos/ioreg_magic.plist")),
            ),
        ).associateBy { it.id }

        val keyboard = merged.getValue("AA:BB:CC:00:00:02")
        assertEquals("테스트의 Magic Keyboard", keyboard.name)
        assertEquals(53, keyboard.level(MAIN))
        assertEquals("system_profiler+ioreg", keyboard.source)
    }

    @Test
    fun emptyOrUnexpectedOutput() {
        assertEquals(emptyList(), SystemProfilerParser.parse(""))
        assertEquals(emptyList(), SystemProfilerParser.parse("""{"SPBluetoothDataType":[]}"""))
        assertEquals(emptyList(), SystemProfilerParser.parse("""{"other":1}"""))
        assertEquals(emptyList(), IoregParser.parse(""))
        assertEquals(emptyList(), IoregParser.parse("""<?xml version="1.0"?><plist version="1.0"><array/></plist>"""))
    }

    @Test
    fun brokenOutputThrows() {
        // 깨진 출력은 예외를 던지고, CompositeBatteryProvider가 소스 실패로 처리한다.
        assertFailsWith<Exception> { SystemProfilerParser.parse("{not json") }
        assertFailsWith<Exception> { IoregParser.parse("<plist><array>") }
    }
}
