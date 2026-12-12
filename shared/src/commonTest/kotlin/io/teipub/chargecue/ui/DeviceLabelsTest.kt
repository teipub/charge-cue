package io.teipub.chargecue.ui

import io.teipub.chargecue.model.BatteryComponent
import io.teipub.chargecue.model.BatteryReading
import io.teipub.chargecue.monitor.DeviceStatus
import io.teipub.chargecue.monitor.MonitorSnapshot
import io.teipub.chargecue.settings.AppSettings
import io.teipub.chargecue.settings.DeviceSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val MIN = 60_000L

private fun status(id: String, name: String, connected: Boolean, vararg r: Pair<BatteryComponent, Int>, lastSeen: Long = 0) =
    DeviceStatus(id, name, connected, r.map { BatteryReading(it.first, it.second) }, lastSeen)

class DeviceLabelsTest {
    @Test
    fun trayItems() {
        assertEquals("MX Master 3 — 45%", DeviceLabels.trayItem(status("A", "MX Master 3", true, BatteryComponent.MAIN to 45)))
        assertEquals(
            "AirPods Pro — L 80% · R 75% · 케이스 50%",
            DeviceLabels.trayItem(
                status("B", "AirPods Pro", true, BatteryComponent.CASE to 50, BatteryComponent.LEFT to 80, BatteryComponent.RIGHT to 75),
            ),
        )
        assertEquals("AA:BB — 잔량 미지원", DeviceLabels.trayItem(status("AA:BB", "", true)))
    }

    @Test
    fun statusLines() {
        val now = 100 * MIN
        assertEquals("연결됨 · 45%", DeviceLabels.status(status("A", "m", true, BatteryComponent.MAIN to 45), now))
        assertEquals(
            "연결 끊김 · 마지막 45% (10분 전)",
            DeviceLabels.status(status("A", "m", false, BatteryComponent.MAIN to 45, lastSeen = 90 * MIN), now),
        )
        assertEquals("연결 끊김 · 잔량 정보 없음 (방금 전)", DeviceLabels.status(status("A", "m", false, lastSeen = now), now))
    }

    @Test
    fun ago() {
        assertEquals("방금 전", DeviceLabels.ago(MIN - 1, 0))
        assertEquals("59분 전", DeviceLabels.ago(59 * MIN, 0))
        assertEquals("2시간 전", DeviceLabels.ago(150 * MIN, 0))
        assertEquals("3일 전", DeviceLabels.ago(3 * 24 * 60 * MIN, 0))
        assertEquals("방금 전", DeviceLabels.ago(0, MIN)) // 시계가 거꾸로 가도 음수 표시 안 함
    }
}

class TrayModelTest {
    @Test
    fun summarizesLowestConnectedLevelAndWarning() {
        val snapshot = MonitorSnapshot(
            devices = listOf(
                status("A", "Mouse", true, BatteryComponent.MAIN to 45),
                status("B", "AirPods", true, BatteryComponent.LEFT to 80, BatteryComponent.RIGHT to 18, BatteryComponent.CASE to 3),
                status("C", "Old", false, BatteryComponent.MAIN to 1),
            ),
            lastPollAt = 1,
        )
        val s = TrayModel.summarize(snapshot, AppSettings())
        assertEquals(18, s.lowestLevel) // 케이스(제외)와 연결 끊긴 기기는 무시
        assertEquals("AirPods", s.lowestDeviceName)
        assertEquals(true, s.warning)
        assertEquals("ChargeCue — AirPods 18%", s.tooltip)
    }

    @Test
    fun mutedDeviceDoesNotWarn() {
        val snapshot = MonitorSnapshot(listOf(status("A", "Mouse", true, BatteryComponent.MAIN to 5)), lastPollAt = 1)
        val settings = AppSettings(devices = mapOf("A" to DeviceSettings(notificationsEnabled = false)))
        assertEquals(false, TrayModel.summarize(snapshot, settings).warning)
    }

    @Test
    fun emptyAndError() {
        val s = TrayModel.summarize(MonitorSnapshot(lastPollAt = 1, lastError = "x"), AppSettings())
        assertNull(s.lowestLevel)
        assertEquals(false, s.warning)
        assertEquals("ChargeCue (수집 실패)", s.tooltip)
    }
}
