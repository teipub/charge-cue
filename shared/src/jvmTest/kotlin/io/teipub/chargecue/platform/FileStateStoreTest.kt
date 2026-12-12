package io.teipub.chargecue.platform

import io.teipub.chargecue.alert.AlertState
import io.teipub.chargecue.alert.DirectionState
import io.teipub.chargecue.alert.TargetAlertState
import io.teipub.chargecue.model.BatteryComponent
import io.teipub.chargecue.monitor.KnownDevice
import io.teipub.chargecue.monitor.PersistedState
import io.teipub.chargecue.provider.HostOs
import io.teipub.chargecue.settings.AppSettings
import io.teipub.chargecue.settings.DeviceSettings
import java.nio.file.Files
import java.nio.file.Paths
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FileStateStoreTest {
    private val dir = Files.createTempDirectory("chargecue-test")

    @Test
    fun missingFilesGiveDefaults() {
        val store = FileStateStore(dir.resolve("nested"))
        assertEquals(AppSettings(), store.loadSettings())
        assertEquals(PersistedState(), store.loadState())
    }

    @Test
    fun roundTripsSettingsAndState() {
        val store = FileStateStore(dir)
        val settings = AppSettings(devices = mapOf("AA:BB:CC:00:00:01" to DeviceSettings(lowThreshold = 10)))
        val state = PersistedState(
            alerts = AlertState(
                targets = mapOf("AA:BB:CC:00:00:01/MAIN" to TargetAlertState(low = DirectionState(true, 123))),
                lastLevels = mapOf("AA:BB:CC:00:00:01/MAIN" to 9),
            ),
            knownDevices = mapOf("AA:BB:CC:00:00:01" to KnownDevice("마우스", mapOf(BatteryComponent.MAIN to 9), 123)),
        )
        store.saveSettings(settings)
        store.saveState(state)

        assertEquals(settings, store.loadSettings())
        val loaded = store.loadState()
        assertEquals(state.knownDevices, loaded.knownDevices)
        assertEquals(state.alerts.targets, loaded.alerts.targets)
        assertEquals(emptyMap(), loaded.alerts.lastLevels) // 직전 관측값은 저장하지 않음
    }

    @Test
    fun corruptFileFallsBackToDefaultsAndIsKept() {
        Files.writeString(dir.resolve(FileStateStore.SETTINGS), "{broken")
        assertEquals(AppSettings(), FileStateStore(dir).loadSettings())
        assertTrue(Files.exists(dir.resolve("settings.json.corrupt")))
    }

    @Test
    fun unknownKeysAreIgnored() {
        Files.writeString(dir.resolve(FileStateStore.SETTINGS), """{"pollIntervalSeconds":120,"futureOption":true}""")
        assertEquals(120, FileStateStore(dir).loadSettings().pollIntervalSeconds)
    }

    @Test
    fun defaultDirectoryPerOs() {
        val env = mapOf("APPDATA" to "C:\\Users\\u\\AppData\\Roaming", "XDG_CONFIG_HOME" to "/xdg")
        assertEquals(Paths.get("/home/u", "Library", "Application Support", "ChargeCue"), FileStateStore.defaultDirectory(HostOs.MAC, env::get, "/home/u"))
        assertEquals(Paths.get("C:\\Users\\u\\AppData\\Roaming", "ChargeCue"), FileStateStore.defaultDirectory(HostOs.WINDOWS, env::get, "/home/u"))
        assertEquals(Paths.get("/xdg", "charge-cue"), FileStateStore.defaultDirectory(HostOs.LINUX, env::get, "/home/u"))
        assertEquals(Paths.get("/home/u", ".config", "charge-cue"), FileStateStore.defaultDirectory(HostOs.LINUX, { null }, "/home/u"))
    }
}
