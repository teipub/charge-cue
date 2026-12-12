package io.teipub.chargecue.monitor

import io.teipub.chargecue.alert.AlertState
import io.teipub.chargecue.model.BatteryComponent
import kotlinx.serialization.Serializable

/** 연결된 적이 있는 기기의 마지막 관측 정보. 연결이 끊긴 뒤 설정 화면에 보여 준다 (F-COL-2). */
@Serializable
data class KnownDevice(
    val name: String,
    val levels: Map<BatteryComponent, Int> = emptyMap(),
    val lastSeenAt: Long,
)

/** state.json에 저장하는 내용. */
@Serializable
data class PersistedState(
    val alerts: AlertState = AlertState(),
    val knownDevices: Map<String, KnownDevice> = emptyMap(),
)

/** 설정·상태 저장소. JVM 구현은 OS별 설정 디렉터리의 JSON 파일을 쓴다. */
interface StateStore {
    fun loadSettings(): io.teipub.chargecue.settings.AppSettings
    fun saveSettings(settings: io.teipub.chargecue.settings.AppSettings)
    fun loadState(): PersistedState
    fun saveState(state: PersistedState)
}
