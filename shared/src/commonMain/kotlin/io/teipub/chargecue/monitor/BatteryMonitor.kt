package io.teipub.chargecue.monitor

import io.teipub.chargecue.alert.AlertEngine
import io.teipub.chargecue.alert.AlertKey
import io.teipub.chargecue.alert.AlertNotification
import io.teipub.chargecue.model.BatteryReading
import io.teipub.chargecue.model.BluetoothBatteryProvider
import io.teipub.chargecue.model.BluetoothDeviceBattery
import io.teipub.chargecue.settings.AppSettings
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

/** UI에 보여 줄 기기 상태. */
data class DeviceStatus(
    val id: String,
    val name: String,
    val isConnected: Boolean,
    val readings: List<BatteryReading>,
    /** 연결된 기기는 이번 관측 시각, 끊긴 기기는 마지막으로 본 시각. */
    val lastSeenAt: Long,
)

data class MonitorSnapshot(
    val devices: List<DeviceStatus> = emptyList(),
    val lastPollAt: Long? = null,
    val lastError: String? = null,
)

/**
 * 수집 → 알림 판정 → 상태 저장을 묶는다.
 * [pollOnce]는 수동 새로고침에도 쓰고, [run]은 설정한 주기로 반복한다.
 */
class BatteryMonitor(
    private val provider: BluetoothBatteryProvider,
    private val store: StateStore,
    private val onNotification: (AlertNotification) -> Unit,
    private val clock: () -> Long,
    /** 알림 판정에서 fired가 해제된 키들(회복 등). 알림 센터의 지난 알림을 지우는 데 쓴다. */
    private val onResolved: (List<AlertKey>) -> Unit = {},
) {
    private val mutex = Mutex()
    /** [requestPoll] 신호. 여러 번 와도 한 번으로 합쳐진다. */
    private val pollTrigger = Channel<Unit>(Channel.CONFLATED)
    private val _settings = MutableStateFlow(store.loadSettings().normalized())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()
    private var state: PersistedState = store.loadState()

    private val _snapshot = MutableStateFlow(MonitorSnapshot(devices = statuses(emptyList())))
    val snapshot: StateFlow<MonitorSnapshot> = _snapshot.asStateFlow()

    val currentSettings: AppSettings get() = _settings.value

    suspend fun updateSettings(newSettings: AppSettings) = mutex.withLock {
        val normalized = newSettings.normalized()
        if (normalized == _settings.value) return@withLock
        _settings.value = normalized
        store.saveSettings(normalized)
    }

    suspend fun pollOnce() = mutex.withLock {
        val now = clock()
        val result = provider.fetch()
        val devices = result.getOrElse { error ->
            _snapshot.update { it.copy(lastPollAt = now, lastError = error.message ?: error.toString()) }
            return@withLock
        }

        val evaluation = AlertEngine.evaluate(devices, _settings.value, state.alerts, now)
        val known = state.knownDevices.toMutableMap()
        for (d in devices.filter { it.isConnected }) {
            known[d.id] = KnownDevice(
                name = d.name.ifBlank { known[d.id]?.name.orEmpty() },
                levels = d.readings.associate { it.component to it.level }.ifEmpty { known[d.id]?.levels.orEmpty() },
                lastSeenAt = now,
            )
        }
        val newState = PersistedState(evaluation.state, known)
        // lastLevels는 저장 대상이 아니므로 저장 여부는 나머지 필드로 판단한다.
        if (newState.alerts.targets != state.alerts.targets || newState.knownDevices != state.knownDevices) {
            store.saveState(newState)
        }
        state = newState

        _snapshot.value = MonitorSnapshot(statuses(devices), lastPollAt = now, lastError = null)
        if (evaluation.resolved.isNotEmpty()) onResolved(evaluation.resolved)
        evaluation.notifications.forEach(onNotification)
    }

    /** 대기 중인 [run] 루프를 주기와 상관없이 바로 깨워 수집하게 한다(절전 해제 직후 등). 짧은 시간에 여러 번 불러도 합쳐진다. */
    fun requestPoll() {
        pollTrigger.trySend(Unit)
    }

    /** 취소될 때까지 [AppSettings.pollIntervalSeconds] 간격으로, 또는 [requestPoll] 요청이 오면 즉시 수집한다. */
    suspend fun run() {
        while (true) {
            // 수집 전에 쌓인 요청은 이번 수집으로 충족되므로 비운다. 수집 중에 온 요청은 남겨 바로 다시 수집한다.
            pollTrigger.tryReceive()
            pollOnce()
            withTimeoutOrNull(_settings.value.pollIntervalSeconds.seconds) { pollTrigger.receive() }
        }
    }

    /** 연결된 기기 + 연결된 적이 있지만 지금은 끊긴 기기. */
    private fun statuses(devices: List<BluetoothDeviceBattery>): List<DeviceStatus> {
        val connected = devices.filter { it.isConnected }
        val connectedIds = connected.map { it.id }.toSet()
        val now = clock()
        return connected.map { DeviceStatus(it.id, it.name.ifBlank { state.knownDevices[it.id]?.name.orEmpty() }, true, it.readings, now) } +
            state.knownDevices.filterKeys { it !in connectedIds }.map { (id, k) ->
                DeviceStatus(id, k.name, false, k.levels.map { (c, l) -> BatteryReading(c, l) }.sortedBy { it.component }, k.lastSeenAt)
            }.sortedByDescending { it.lastSeenAt }
    }
}
