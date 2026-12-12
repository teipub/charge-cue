package io.teipub.chargecue.monitor

import io.teipub.chargecue.alert.AlertNotification
import io.teipub.chargecue.model.BatteryComponent
import io.teipub.chargecue.model.BatteryReading
import io.teipub.chargecue.model.BluetoothBatteryProvider
import io.teipub.chargecue.model.BluetoothDeviceBattery
import io.teipub.chargecue.settings.AppSettings
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private class MemoryStore : StateStore {
    var settings = AppSettings()
    var state = PersistedState()
    var stateSaves = 0
    override fun loadSettings() = settings
    override fun saveSettings(settings: AppSettings) { this.settings = settings }
    override fun loadState() = state
    override fun saveState(state: PersistedState) { this.state = state; stateSaves++ }
}

private fun mouse(level: Int?, connected: Boolean = true) = BluetoothDeviceBattery(
    "AA:BB:CC:00:00:01", "MX Master 3", connected,
    listOfNotNull(level?.let { BatteryReading(BatteryComponent.MAIN, it) }), "test",
)

class BatteryMonitorTest {
    private var now = 0L
    private var next: Result<List<BluetoothDeviceBattery>> = Result.success(emptyList())
    private val provider = BluetoothBatteryProvider { next }
    private val notifications = mutableListOf<AlertNotification>()

    private fun monitor(store: StateStore) = BatteryMonitor(provider, store, { notifications += it }, { now })

    @Test
    fun pollNotifiesAndPersists() = runTest {
        val store = MemoryStore()
        val m = monitor(store)
        next = Result.success(listOf(mouse(15)))
        now = 1_000
        m.pollOnce()

        assertEquals(listOf(15), notifications.map { it.level })
        assertEquals(true, store.state.alerts.targets.values.single().low.fired)
        assertEquals(KnownDevice("MX Master 3", mapOf(BatteryComponent.MAIN to 15), 1_000), store.state.knownDevices.values.single())
        assertEquals(listOf(true), m.snapshot.value.devices.map { it.isConnected })
    }

    @Test
    fun restartWithSameStoreDoesNotRenotify() = runTest {
        val store = MemoryStore()
        next = Result.success(listOf(mouse(15)))
        monitor(store).pollOnce()
        now += 5 * 60_000
        monitor(store).pollOnce() // 재시작
        assertEquals(1, notifications.size)
    }

    @Test
    fun disconnectedDeviceShowsLastSeen() = runTest {
        val store = MemoryStore()
        val m = monitor(store)
        next = Result.success(listOf(mouse(45)))
        now = 1_000
        m.pollOnce()
        next = Result.success(listOf(mouse(null, connected = false)))
        now = 61_000
        m.pollOnce()

        val status = m.snapshot.value.devices.single()
        assertEquals(false, status.isConnected)
        assertEquals(45, status.readings.single().level)
        assertEquals(1_000, status.lastSeenAt)
    }

    @Test
    fun failureKeepsPreviousDevicesAndReportsError() = runTest {
        val store = MemoryStore()
        val m = monitor(store)
        next = Result.success(listOf(mouse(45)))
        m.pollOnce()
        next = Result.failure(RuntimeException("ioreg 시간 초과"))
        m.pollOnce()

        assertEquals("ioreg 시간 초과", m.snapshot.value.lastError)
        assertEquals(1, m.snapshot.value.devices.size)
        next = Result.success(listOf(mouse(44)))
        m.pollOnce()
        assertNull(m.snapshot.value.lastError)
    }

    @Test
    fun unchangedStateIsNotRewritten() = runTest {
        val store = MemoryStore()
        val m = monitor(store)
        next = Result.success(listOf(mouse(50)))
        m.pollOnce()
        val saves = store.stateSaves
        m.pollOnce() // 같은 시각, 같은 값
        assertEquals(saves, store.stateSaves)
    }

    @Test
    fun updateSettingsNormalizesAndSaves() = runTest {
        val store = MemoryStore()
        val m = monitor(store)
        m.updateSettings(AppSettings(pollIntervalSeconds = 1))
        assertEquals(30, store.settings.pollIntervalSeconds)
        assertEquals(30, m.currentSettings.pollIntervalSeconds)
    }
}

class BatteryMonitorSettingsFlowTest {
    @Test
    fun settingsFlowReflectsUpdates() = runTest {
        val store = MemoryStore()
        val m = BatteryMonitor({ Result.success(emptyList()) }, store, {}, { 0L })
        m.updateSettings(m.settings.value.copy(pollIntervalSeconds = 120))
        assertEquals(120, m.settings.value.pollIntervalSeconds)
    }
}
