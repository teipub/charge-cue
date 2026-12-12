package io.teipub.chargecue.parser

import io.teipub.chargecue.model.BatteryComponent
import io.teipub.chargecue.model.BatteryReading
import io.teipub.chargecue.model.BluetoothDeviceBattery
import io.teipub.chargecue.model.MacAddress
import kotlinx.serialization.json.JsonElement

/**
 * `busctl --system --json=short call org.bluez / org.freedesktop.DBus.ObjectManager GetManagedObjects` 파서.
 * 출력: {"type":"a{oa{sa{sv}}}","data":[{ "<object path>": { "<interface>": { "<prop>": {"type":..,"data":..} } } }]}
 */
object BluezParser {
    const val SOURCE = "bluez"

    fun parse(raw: String): List<BluetoothDeviceBattery> {
        val objects = parseJson(raw).obj?.get("data").arr?.firstOrNull().obj ?: return emptyList()
        return objects.values.mapNotNull { interfaces ->
            val ifaces = interfaces.obj ?: return@mapNotNull null
            val device = ifaces["org.bluez.Device1"].obj ?: return@mapNotNull null
            val id = device.variant("Address").str?.let(MacAddress::normalize) ?: return@mapNotNull null
            val name = device.variant("Alias").str?.takeIf { it.isNotBlank() }
                ?: device.variant("Name").str.orEmpty()
            val percent = ifaces["org.bluez.Battery1"].obj?.variant("Percentage").int?.takeIf { it in 0..100 }
            BluetoothDeviceBattery(
                id = id,
                name = name,
                isConnected = device.variant("Connected").bool ?: false,
                readings = listOfNotNull(percent?.let { BatteryReading(BatteryComponent.MAIN, it) }),
                source = SOURCE,
            )
        }
    }

    /** D-Bus variant는 {"type": "...", "data": ...}로 감싸여 나온다. */
    private fun Map<String, JsonElement>.variant(key: String): JsonElement? = this[key].obj?.get("data")
}
