package io.teipub.chargecue.alert

import io.teipub.chargecue.alert.AlertDirection.HIGH
import io.teipub.chargecue.alert.AlertDirection.LOW
import io.teipub.chargecue.model.BatteryComponent
import io.teipub.chargecue.model.BatteryReading
import io.teipub.chargecue.model.BluetoothDeviceBattery
import io.teipub.chargecue.settings.AlertDefaults
import io.teipub.chargecue.settings.AppSettings
import io.teipub.chargecue.settings.BudsMode
import io.teipub.chargecue.settings.DeviceSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val MIN = 60_000L

/** 폴링을 순서대로 흉내 내는 테스트 도우미. */
private class Sim(var settings: AppSettings = AppSettings()) {
    var state = AlertState()
    var now = 0L
    var resolved: List<AlertKey> = emptyList()

    /** level == null이면 연결 끊김. 이번 폴링의 알림을 (방향, 잔량) 목록으로 돌려준다. */
    fun poll(level: Int?, advanceMinutes: Long = 1): List<Pair<AlertDirection, Int>> =
        pollDevice(if (level == null) device(connected = false) else device(BatteryComponent.MAIN to level), advanceMinutes)
            .map { it.direction to it.level }

    fun pollDevice(d: BluetoothDeviceBattery, advanceMinutes: Long = 1): List<AlertNotification> {
        now += advanceMinutes * MIN
        val result = AlertEngine.evaluate(listOf(d), settings, state, now)
        state = result.state
        resolved = result.resolved
        return result.notifications
    }

    /** 앱 재시작: 저장되는 부분만 남긴다. */
    fun restart() {
        state = AlertState(state.targets)
    }
}

private fun device(vararg r: Pair<BatteryComponent, Int>, connected: Boolean = true) =
    BluetoothDeviceBattery("AA:BB:CC:00:00:01", "MX Master 3", connected, r.map { BatteryReading(it.first, it.second) }, "test")

class AlertEngineTest {

    @Test
    fun lowFiresOnceWhenCrossingThreshold() {
        val sim = Sim()
        assertEquals(emptyList(), sim.poll(25))
        assertEquals(emptyList(), sim.poll(21))
        assertEquals(listOf(LOW to 20), sim.poll(20)) // 임계치 포함(이하)
        assertEquals(emptyList(), sim.poll(18))
        assertEquals(emptyList(), sim.poll(10))
    }

    @Test
    fun boundaryOscillationDoesNotRepeat() {
        val sim = Sim()
        sim.poll(21)
        assertEquals(listOf(LOW to 20), sim.poll(20))
        // 19 ↔ 21 진동 (21은 상승이지만 20+5 미만이라 해제되지 않음)
        repeat(5) {
            assertEquals(emptyList(), sim.poll(21, advanceMinutes = 90))
            assertEquals(emptyList(), sim.poll(19, advanceMinutes = 90))
        }
    }

    @Test
    fun hysteresisReleaseRearmsLow() {
        val sim = Sim()
        sim.poll(20)
        sim.poll(25) // 20 + 5 → 해제
        assertEquals(listOf(LOW to 20), sim.poll(20, advanceMinutes = 61))
    }

    @Test
    fun cooldownBlocksRearmedLowWithinWindow() {
        val sim = Sim()
        assertEquals(listOf(LOW to 20), sim.poll(20))
        sim.poll(26)
        assertEquals(emptyList(), sim.poll(19)) // 해제됐지만 쿨다운(60분) 안
        assertEquals(listOf(LOW to 19), sim.poll(19, advanceMinutes = 60)) // 쿨다운 경과 후 발송
    }

    @Test
    fun risingLevelSuppressesLow() {
        // 충전 중(직전보다 상승)에는 아직 Low 이하여도 알리지 않는다.
        val sim = Sim()
        sim.poll(10)
        sim.state = AlertState(lastLevels = sim.state.lastLevels) // 미발송 상태, 직전값 10
        assertEquals(emptyList(), sim.poll(15))
        assertEquals(emptyList(), sim.poll(18))
        assertEquals(listOf(LOW to 17), sim.poll(17)) // 다시 하강하면 알림
    }

    @Test
    fun firstObservationBelowLowNotifies() {
        assertEquals(listOf(LOW to 5), Sim().poll(5))
    }

    @Test
    fun highRequiresRisingLevel() {
        val sim = Sim()
        assertEquals(emptyList(), sim.poll(100)) // 첫 관측이 High 이상 → 알리지 않음
        assertEquals(emptyList(), sim.poll(100)) // 상승 아님
        assertEquals(emptyList(), sim.poll(95))
        val charging = Sim()
        charging.poll(70)
        charging.poll(78)
        assertEquals(listOf(HIGH to 80), charging.poll(80))
        assertEquals(emptyList(), charging.poll(85))
        assertEquals(emptyList(), charging.poll(79)) // 80 - 5 = 75 초과라 해제 안 됨
        assertEquals(emptyList(), charging.poll(81))
    }

    @Test
    fun highNotificationText() {
        val sim = Sim()
        sim.poll(78)
        val n = sim.pollDevice(device(BatteryComponent.MAIN to 82)).single()
        assertEquals("MX Master 3 80% 이상", n.title)
        assertEquals("현재 82%", n.body)
    }

    @Test
    fun highRearmsAfterHysteresis() {
        val sim = Sim()
        sim.poll(79)
        assertEquals(listOf(HIGH to 80), sim.poll(80))
        sim.poll(75) // 해제
        sim.poll(76, advanceMinutes = 60)
        assertEquals(listOf(HIGH to 82), sim.poll(82))
    }

    @Test
    fun reconnectWithinCooldownDoesNotRenotify() {
        val sim = Sim()
        assertEquals(listOf(LOW to 15), sim.poll(15))
        assertEquals(emptyList(), sim.poll(null)) // 끊김
        assertEquals(emptyList(), sim.poll(15, advanceMinutes = 10)) // 재연결, 쿨다운 안
    }

    @Test
    fun reconnectAfterCooldownRenotifiesOnceIfStillLow() {
        val sim = Sim()
        sim.poll(15)
        sim.poll(null, advanceMinutes = 5)
        assertEquals(listOf(LOW to 14), sim.poll(14, advanceMinutes = 60))
        assertEquals(emptyList(), sim.poll(13, advanceMinutes = 120)) // 연결 유지 중에는 재알림 없음
    }

    @Test
    fun reconnectAfterChargingOffDoesNotFireHigh() {
        val sim = Sim()
        sim.poll(30)
        sim.poll(null) // 끊긴 채 충전
        assertEquals(emptyList(), sim.poll(100, advanceMinutes = 120)) // 직전값 없음 → High 아님
    }

    @Test
    fun restartKeepsFiredStateWithinCooldown() {
        val sim = Sim()
        sim.poll(15)
        sim.restart()
        assertEquals(emptyList(), sim.poll(15, advanceMinutes = 5))
    }

    @Test
    fun disabledDirectionsAndDevices() {
        val noLow = Sim(AppSettings(defaults = AlertDefaults(lowEnabled = false)))
        assertEquals(emptyList(), noLow.poll(5))

        val muted = Sim(AppSettings(devices = mapOf("AA:BB:CC:00:00:01" to DeviceSettings(notificationsEnabled = false))))
        assertEquals(emptyList(), muted.poll(5))
        // 다시 켜도 이미 지나간 상황을 몰아서 알리지 않는다
        muted.settings = AppSettings()
        assertEquals(emptyList(), muted.poll(5))
    }

    @Test
    fun perDeviceThresholdOverridesDefault() {
        val sim = Sim(AppSettings(devices = mapOf("AA:BB:CC:00:00:01" to DeviceSettings(lowThreshold = 10))))
        assertEquals(emptyList(), sim.poll(15))
        assertEquals(listOf(LOW to 10), sim.poll(10))
    }

    @Test
    fun budsUseMinimumOfLeftAndRightByDefault() {
        val sim = Sim()
        val airpods = device(BatteryComponent.LEFT to 50, BatteryComponent.RIGHT to 18, BatteryComponent.CASE to 5)
        val n = sim.pollDevice(airpods).single()
        assertEquals(AlertTarget.BUDS, n.target)
        assertEquals(18, n.level) // 케이스(5%)는 기본 제외
        assertEquals("MX Master 3 20% 이하", n.title)
        assertEquals("현재 18%", n.body)
    }

    @Test
    fun budsEachModeAndCase() {
        val settings = AppSettings(
            devices = mapOf("AA:BB:CC:00:00:01" to DeviceSettings(budsMode = BudsMode.EACH, includeCase = true)),
        )
        val n = Sim(settings).pollDevice(device(BatteryComponent.LEFT to 10, BatteryComponent.RIGHT to 18, BatteryComponent.CASE to 50))
        assertEquals(setOf(AlertTarget.LEFT to 10, AlertTarget.RIGHT to 18), n.map { it.target to it.level }.toSet())
        assertTrue(n.any { it.title == "MX Master 3 (왼쪽) 20% 이하" })
    }

    @Test
    fun deviceWithoutReadingsIsIgnored() {
        val result = AlertEngine.evaluate(listOf(device()), AppSettings(), AlertState(), 0)
        assertEquals(emptyList(), result.notifications)
        assertEquals(AlertState(), result.state)
    }

    private fun repeating(minutes: Int) = Sim(AppSettings(defaults = AlertDefaults(repeatMinutes = minutes)))

    @Test
    fun repeatOffDoesNotRenotify() {
        val sim = repeating(0)
        assertEquals(listOf(LOW to 15), sim.poll(15))
        repeat(5) { assertEquals(emptyList(), sim.poll(15, advanceMinutes = 120)) }
    }

    @Test
    fun repeatNotifiesEveryInterval() {
        val sim = repeating(30)
        assertEquals(listOf(LOW to 15), sim.poll(15))
        assertEquals(emptyList(), sim.poll(15, advanceMinutes = 29))
        assertEquals(listOf(LOW to 14), sim.poll(14, advanceMinutes = 1)) // 30분 경과
        assertEquals(emptyList(), sim.poll(14, advanceMinutes = 29))
        assertEquals(listOf(LOW to 13), sim.poll(13, advanceMinutes = 1)) // 직전 알림 기준으로 다시 30분
    }

    @Test
    fun repeatSuppressedWhileRisingAndStopsAfterRelease() {
        val sim = repeating(30)
        sim.poll(15)
        assertEquals(emptyList(), sim.poll(16, advanceMinutes = 30)) // 상승 중(충전)
        assertEquals(emptyList(), sim.poll(25, advanceMinutes = 30)) // 해제(20+5)
        assertEquals(emptyList(), sim.poll(25, advanceMinutes = 120)) // Low 이하가 아니므로 반복 없음
    }

    @Test
    fun resolvedReportedOnceWhenLowRecovers() {
        val sim = Sim()
        sim.poll(15)
        assertEquals(emptyList(), sim.resolved)
        sim.poll(22) // 아직 해제폭(25) 미만
        assertEquals(emptyList(), sim.resolved)
        sim.poll(25)
        assertEquals(listOf(AlertKey("AA:BB:CC:00:00:01", AlertTarget.MAIN, LOW)), sim.resolved)
        sim.poll(26)
        assertEquals(emptyList(), sim.resolved)
    }

    @Test
    fun resolvedReportedWhenHighReleases() {
        val sim = Sim()
        sim.poll(70)
        assertEquals(listOf(HIGH to 80), sim.poll(80))
        sim.poll(77)
        assertEquals(emptyList(), sim.resolved)
        sim.poll(75)
        assertEquals(listOf(AlertKey("AA:BB:CC:00:00:01", AlertTarget.MAIN, HIGH)), sim.resolved)
    }

    @Test
    fun resolvedReportedWhenAlertDisabledWhileFired() {
        val sim = Sim()
        sim.poll(15)
        sim.settings = AppSettings(defaults = AlertDefaults(lowEnabled = false))
        sim.poll(15)
        assertEquals(listOf(AlertKey("AA:BB:CC:00:00:01", AlertTarget.MAIN, LOW)), sim.resolved)
        sim.poll(15)
        assertEquals(emptyList(), sim.resolved)
    }
}
