package io.teipub.chargecue.provider

import io.teipub.chargecue.model.BatteryComponent
import io.teipub.chargecue.model.BatteryReading
import io.teipub.chargecue.model.BluetoothBatteryProvider
import io.teipub.chargecue.model.BluetoothDeviceBattery

/** `CHARGECUE_DEMO=1`일 때 쓰는 고정 기기 목록(연결된 기기만). 끊긴 기기는 [seedKnownDevices]로 저장소에 심는다. README 스크린샷용이며 실제 수집은 하지 않는다. */
class DemoBatteryProvider : BluetoothBatteryProvider {
    override suspend fun fetch(): Result<List<BluetoothDeviceBattery>> = Result.success(devices)

    companion object {
        /** 연결 끊김 예시 기기("MX Master 3", 최근 45%, 10분 전)를 알려진 기기로 반환한다. */
        fun seedKnownDevices(now: Long): Map<String, io.teipub.chargecue.monitor.KnownDevice> = mapOf(
            "demo:mx" to io.teipub.chargecue.monitor.KnownDevice(
                name = "MX Master 3",
                levels = mapOf(BatteryComponent.MAIN to 45),
                lastSeenAt = now - 10 * 60_000L,
            ),
        )


        private fun device(id: String, name: String, connected: Boolean, vararg readings: Pair<BatteryComponent, Int>) =
            BluetoothDeviceBattery(id, name, connected, readings.map { BatteryReading(it.first, it.second) }, "demo")

        private val devices = listOf(
            device("demo:keyboard", "Magic Keyboard", true, BatteryComponent.MAIN to 72),
            device("demo:mouse", "Magic Mouse", true, BatteryComponent.MAIN to 18),
            device(
                "demo:buds", "AirPods Pro", true,
                BatteryComponent.LEFT to 64, BatteryComponent.RIGHT to 61, BatteryComponent.CASE to 90,
            ),
        )
    }
}
