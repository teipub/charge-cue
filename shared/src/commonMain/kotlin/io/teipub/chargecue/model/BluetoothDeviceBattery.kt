package io.teipub.chargecue.model

import kotlinx.serialization.Serializable

/** 배터리를 가진 구성요소. 일반 기기는 [MAIN], AirPods 계열은 [LEFT]/[RIGHT]/[CASE]. */
@Serializable
enum class BatteryComponent { MAIN, LEFT, RIGHT, CASE }

data class BatteryReading(
    val component: BatteryComponent,
    /** 0..100 */
    val level: Int,
) {
    init {
        require(level in 0..100) { "level must be in 0..100: $level" }
    }
}

data class BluetoothDeviceBattery(
    /** 정규화한 MAC 주소 ("AA:BB:CC:DD:EE:FF"). MAC을 얻을 수 없으면 OS별 고유 ID에 접두사를 붙인다. */
    val id: String,
    val name: String,
    val isConnected: Boolean,
    /** 비어 있으면 "잔량 미지원". */
    val readings: List<BatteryReading>,
    /** 수집 소스 이름 (디버깅용). 병합되면 "a+b". */
    val source: String,
) {
    fun level(component: BatteryComponent): Int? = readings.firstOrNull { it.component == component }?.level
}

fun interface BluetoothBatteryProvider {
    /** 실패해도 예외를 던지지 않고 [Result]로 감싼다. */
    suspend fun fetch(): Result<List<BluetoothDeviceBattery>>
}
