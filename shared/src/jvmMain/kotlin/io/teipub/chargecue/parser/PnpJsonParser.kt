package io.teipub.chargecue.parser

import io.teipub.chargecue.model.BatteryComponent
import io.teipub.chargecue.model.BatteryReading
import io.teipub.chargecue.model.BluetoothDeviceBattery
import io.teipub.chargecue.model.MacAddress

/**
 * `windows-battery.ps1` 출력 파서.
 * 같은 기기가 여러 PnP 노드(기기 노드, HFP, A2DP, LE 서비스 등)로 나오므로 MAC 기준으로 묶는다.
 */
object PnpJsonParser {
    const val SOURCE = "pnp"

    // BTHENUM\DEV_AABBCCDDEEFF\..., BTHLE\DEV_AABBCCDDEEFF\..., ...&AABBCCDDEEFF_C00000000
    private val macInInstanceId = Regex("""(?:DEV_|&)([0-9A-F]{12})(?=[_\\]|$)""", RegexOption.IGNORE_CASE)
    private val deviceNode = Regex("""^(BTHENUM|BTHLE)\\DEV_""", RegexOption.IGNORE_CASE)

    private class Node(val instanceId: String, val name: String, val battery: Int?, val connected: Boolean?)

    fun parse(raw: String): List<BluetoothDeviceBattery> {
        val element = parseJson(raw) ?: return emptyList()
        // ConvertTo-Json은 원소가 1개일 때 배열 대신 객체를 낼 수 있다.
        val items = element.arr?.toList() ?: listOfNotNull(element.obj)
        val nodes = items.mapNotNull { it.obj }.map {
            Node(
                instanceId = it["InstanceId"].str.orEmpty(),
                name = it["Name"].str.orEmpty(),
                battery = it["Battery"].int?.takeIf { v -> v in 0..100 },
                connected = it["Connected"].bool,
            )
        }

        return nodes
            .mapNotNull { node -> extractMac(node.instanceId)?.let { it to node } }
            .groupBy({ it.first }, { it.second })
            .map { (mac, group) ->
                val battery = group.mapNotNull { it.battery }.maxOrNull()
                val connectedValues = group.mapNotNull { it.connected }
                val connected = when {
                    connectedValues.isNotEmpty() -> connectedValues.any { it }
                    else -> battery != null // 연결 상태를 못 읽었으면 잔량 보고 여부로 추정
                }
                val name = group.firstOrNull { deviceNode.containsMatchIn(it.instanceId) && it.name.isNotBlank() }?.name
                    ?: group.firstOrNull { it.name.isNotBlank() }?.name.orEmpty()
                BluetoothDeviceBattery(
                    id = mac,
                    name = name,
                    isConnected = connected,
                    readings = listOfNotNull(battery?.let { BatteryReading(BatteryComponent.MAIN, it) }),
                    source = SOURCE,
                )
            }
    }

    internal fun extractMac(instanceId: String): String? =
        macInInstanceId.find(instanceId)?.groupValues?.get(1)?.let(MacAddress::normalize)
}
