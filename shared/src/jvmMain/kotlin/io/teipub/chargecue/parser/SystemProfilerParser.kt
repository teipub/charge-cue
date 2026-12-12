package io.teipub.chargecue.parser

import io.teipub.chargecue.model.BatteryComponent
import io.teipub.chargecue.model.BatteryReading
import io.teipub.chargecue.model.BluetoothDeviceBattery
import io.teipub.chargecue.model.MacAddress

/**
 * `system_profiler SPBluetoothDataType -json` 파서.
 * 기기는 `device_connected` / `device_not_connected` 배열 아래 `{ "<기기명>": { ... } }` 형태로 나온다.
 */
object SystemProfilerParser {
    const val SOURCE = "system_profiler"

    private val batteryKeys = listOf(
        "device_batteryLevelMain" to BatteryComponent.MAIN,
        "device_batteryLevel" to BatteryComponent.MAIN,
        "device_batteryLevelLeft" to BatteryComponent.LEFT,
        "device_batteryLevelRight" to BatteryComponent.RIGHT,
        "device_batteryLevelCase" to BatteryComponent.CASE,
    )

    fun parse(raw: String): List<BluetoothDeviceBattery> {
        val controllers = parseJson(raw).obj?.get("SPBluetoothDataType").arr ?: return emptyList()
        return controllers.flatMap { controller ->
            val c = controller.obj ?: return@flatMap emptyList()
            parseSection(c["device_connected"], connected = true) + parseSection(c["device_not_connected"], connected = false)
        }
    }

    private fun parseSection(section: kotlinx.serialization.json.JsonElement?, connected: Boolean): List<BluetoothDeviceBattery> =
        section.arr.orEmpty().flatMap { entry -> entry.obj?.entries.orEmpty() }.mapNotNull { (name, value) ->
            val props = value.obj ?: return@mapNotNull null
            val id = props["device_address"].str?.let(MacAddress::normalize) ?: return@mapNotNull null
            val readings = batteryKeys
                .mapNotNull { (key, component) -> parsePercent(props[key].str)?.let { BatteryReading(component, it) } }
                .distinctBy { it.component }
            BluetoothDeviceBattery(id, name, connected, readings, SOURCE)
        }
}
