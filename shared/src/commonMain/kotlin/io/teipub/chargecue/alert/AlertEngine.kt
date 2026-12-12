package io.teipub.chargecue.alert

import io.teipub.chargecue.model.BatteryComponent
import io.teipub.chargecue.model.BluetoothDeviceBattery
import io.teipub.chargecue.settings.AppSettings
import io.teipub.chargecue.settings.BudsMode
import io.teipub.chargecue.settings.EffectiveAlertSettings

/**
 * 알림 판정 상태 머신 (PRD §5). 부수효과 없는 순수 함수다.
 *
 * - Low: `level <= low`이면 1회 알림. `level >= low + hysteresis`가 되면 다시 알림 가능.
 *        상승 중(충전 중 추정)이면 보내지 않는다. 반복 간격을 설정했으면 Low 상태가 계속되는 동안 그 간격마다 다시 알린다.
 * - High: `level >= high`이고 직전 관측값보다 상승했으면 1회 알림. `level <= high - hysteresis`가 되면 다시 알림 가능.
 * - 같은 대상·방향의 알림 사이에는 쿨다운을 둔다.
 * - fired가 해제되는 시점(회복, 알림 끔)에 [AlertEvaluation.resolved]로 알려 알림 센터의 지난 알림을 지울 수 있게 한다.
 * - 연결이 끊긴 기기는 알림 상태를 유지하고 직전 관측값만 지운다.
 *   재연결(또는 재시작) 후 첫 관측에서 아직 Low 이하이고 쿨다운이 지났으면 한 번 더 알린다.
 */
object AlertEngine {

    fun evaluate(
        devices: List<BluetoothDeviceBattery>,
        settings: AppSettings,
        state: AlertState,
        now: Long,
    ): AlertEvaluation {
        val targets = state.targets.toMutableMap()
        val lastLevels = mutableMapOf<String, Int>()
        val notifications = mutableListOf<AlertNotification>()
        val resolved = mutableListOf<AlertKey>()

        for (device in devices.filter { it.isConnected }) {
            val cfg = settings.effective(device.id)
            for ((target, level) in targetLevels(device, cfg)) {
                val key = AlertState.key(device.id, target)
                val previous = state.lastLevels[key]
                lastLevels[key] = level

                val current = targets[key] ?: TargetAlertState()
                val ctx = Ctx(device, target, level, previous, cfg, now, notifications, resolved)
                val updated = TargetAlertState(low = ctx.evaluateLow(current.low), high = ctx.evaluateHigh(current.high))
                if (updated != TargetAlertState()) targets[key] = updated else targets.remove(key)
            }
        }
        // 이번에 관측되지 않은 대상(연결 끊김, 설정 변경으로 대상 제외)은 lastLevels에서 빠진다.
        return AlertEvaluation(AlertState(targets, lastLevels), notifications, resolved)
    }

    /** 기기 판독값을 알림 대상별 잔량으로 바꾼다. */
    fun targetLevels(device: BluetoothDeviceBattery, cfg: EffectiveAlertSettings): List<Pair<AlertTarget, Int>> {
        val byComponent = device.readings.associate { it.component to it.level }
        return buildList {
            byComponent[BatteryComponent.MAIN]?.let { add(AlertTarget.MAIN to it) }
            val left = byComponent[BatteryComponent.LEFT]
            val right = byComponent[BatteryComponent.RIGHT]
            when (cfg.budsMode) {
                BudsMode.MIN -> listOfNotNull(left, right).minOrNull()?.let { add(AlertTarget.BUDS to it) }
                BudsMode.EACH -> {
                    left?.let { add(AlertTarget.LEFT to it) }
                    right?.let { add(AlertTarget.RIGHT to it) }
                }
            }
            if (cfg.includeCase) byComponent[BatteryComponent.CASE]?.let { add(AlertTarget.CASE to it) }
        }
    }

    private class Ctx(
        val device: BluetoothDeviceBattery,
        val target: AlertTarget,
        val level: Int,
        val previous: Int?,
        val cfg: EffectiveAlertSettings,
        val now: Long,
        val out: MutableList<AlertNotification>,
        val resolved: MutableList<AlertKey>,
    ) {
        val rising get() = previous != null && level > previous

        fun cooldownPassed(s: DirectionState) = s.lastNotifiedAt == null || now - s.lastNotifiedAt >= cfg.cooldownMillis

        fun notify(direction: AlertDirection, threshold: Int, s: DirectionState): DirectionState {
            if (cfg.notificationsEnabled) {
                out += AlertNotification(device.id, device.name, target, direction, level, threshold)
            }
            // 알림을 끈 기기도 상태는 진행시켜, 다시 켰을 때 과거 상황으로 몰아서 알리지 않게 한다.
            return DirectionState(fired = true, lastNotifiedAt = if (cfg.notificationsEnabled) now else s.lastNotifiedAt)
        }

        fun resolve(direction: AlertDirection) {
            resolved += AlertKey(device.id, target, direction)
        }

        fun evaluateLow(s: DirectionState): DirectionState {
            if (!cfg.lowEnabled) {
                if (s.fired) resolve(AlertDirection.LOW)
                return DirectionState(lastNotifiedAt = s.lastNotifiedAt)
            }
            val low = cfg.lowThreshold
            return when {
                s.fired && level >= low + cfg.hysteresis -> { resolve(AlertDirection.LOW); s.copy(fired = false) }
                level > low || rising -> s
                // 미발송 상태에서 임계치 이하 진입
                !s.fired && cooldownPassed(s) -> notify(AlertDirection.LOW, low, s)
                // 재연결·재시작 후 첫 관측에서 여전히 임계치 이하 → 쿨다운이 지났으면 재알림
                s.fired && previous == null && cooldownPassed(s) -> notify(AlertDirection.LOW, low, s)
                // 반복 알림: 계속 Low 이하이고 방전 중이면 설정한 간격마다 다시 알린다.
                s.fired && cfg.repeatMillis > 0 && s.lastNotifiedAt != null && now - s.lastNotifiedAt >= cfg.repeatMillis ->
                    notify(AlertDirection.LOW, low, s)
                else -> s
            }
        }

        fun evaluateHigh(s: DirectionState): DirectionState {
            if (!cfg.highEnabled) {
                if (s.fired) resolve(AlertDirection.HIGH)
                return DirectionState(lastNotifiedAt = s.lastNotifiedAt)
            }
            val high = cfg.highThreshold
            return when {
                s.fired && level <= high - cfg.hysteresis -> { resolve(AlertDirection.HIGH); s.copy(fired = false) }
                !s.fired && level >= high && rising && cooldownPassed(s) -> notify(AlertDirection.HIGH, high, s)
                else -> s
            }
        }
    }
}
