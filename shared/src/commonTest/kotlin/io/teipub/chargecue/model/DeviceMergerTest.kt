package io.teipub.chargecue.model

import io.teipub.chargecue.model.BatteryComponent.CASE
import io.teipub.chargecue.model.BatteryComponent.LEFT
import io.teipub.chargecue.model.BatteryComponent.MAIN
import kotlin.test.Test
import kotlin.test.assertEquals

class DeviceMergerTest {
    private fun device(id: String, name: String, connected: Boolean, source: String, vararg r: Pair<BatteryComponent, Int>) =
        BluetoothDeviceBattery(id, name, connected, r.map { BatteryReading(it.first, it.second) }, source)

    @Test
    fun firstSourceWinsForNameAndSameComponent() {
        val a = listOf(device("X", "AirPods", true, "sp", LEFT to 80, CASE to 50))
        val b = listOf(device("X", "", false, "ioreg", LEFT to 10, MAIN to 70))

        val result = DeviceMerger.merge(listOf(a, b)).single()

        assertEquals("AirPods", result.name)
        assertEquals(true, result.isConnected)
        assertEquals(listOf(MAIN to 70, LEFT to 80, CASE to 50), result.readings.map { it.component to it.level })
        assertEquals("sp+ioreg", result.source)
    }

    @Test
    fun blankNameFallsBackToLaterSource() {
        val a = listOf(device("X", "", true, "ioreg", MAIN to 59))
        val b = listOf(device("X", "Magic Mouse", true, "sp"))
        assertEquals("Magic Mouse", DeviceMerger.merge(listOf(a, b)).single().name)
    }

    @Test
    fun keepsDistinctDevicesInOrder() {
        val result = DeviceMerger.merge(listOf(listOf(device("A", "a", true, "s")), listOf(device("B", "b", false, "s"))))
        assertEquals(listOf("A", "B"), result.map { it.id })
    }
}
