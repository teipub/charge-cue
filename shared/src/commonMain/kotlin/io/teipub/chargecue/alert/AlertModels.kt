package io.teipub.chargecue.alert

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

enum class AlertDirection { LOW, HIGH }

/** 알림 판정 대상. AirPods 계열은 L/R 최소값([BUDS]) 또는 L/R 각각. */
@Serializable
enum class AlertTarget { MAIN, BUDS, LEFT, RIGHT, CASE }

/** 한 방향(Low 또는 High)의 알림 상태. */
@Serializable
data class DirectionState(
    /** true면 이미 알림을 보냈고 히스테리시스 해제 전까지 다시 보내지 않는다 (PRD의 *_FIRED). */
    val fired: Boolean = false,
    val lastNotifiedAt: Long? = null,
)

@Serializable
data class TargetAlertState(
    val low: DirectionState = DirectionState(),
    val high: DirectionState = DirectionState(),
)

/**
 * 알림 엔진 상태.
 * [targets]는 디스크에 저장한다. [lastLevels]는 "연결된 동안의 직전 관측값"이라 저장하지 않는다:
 * 앱 재시작이나 재연결 직후의 첫 관측은 이전 값이 없는 것으로 본다 (PRD §5.2 규칙 3·8).
 */
@Serializable
data class AlertState(
    val targets: Map<String, TargetAlertState> = emptyMap(),
    @Transient val lastLevels: Map<String, Int> = emptyMap(),
) {
    companion object {
        fun key(deviceId: String, target: AlertTarget) = "$deviceId/$target"
    }
}

data class AlertNotification(
    val deviceId: String,
    val deviceName: String,
    val target: AlertTarget,
    val direction: AlertDirection,
    val level: Int,
    val threshold: Int,
) {
    val title: String
        get() {
            val label = when (target) {
                AlertTarget.MAIN, AlertTarget.BUDS -> ""
                AlertTarget.LEFT -> " (왼쪽)"
                AlertTarget.RIGHT -> " (오른쪽)"
                AlertTarget.CASE -> " (케이스)"
            }
            val state = if (direction == AlertDirection.LOW) "배터리 낮음" else "배터리 충분"
            return "$deviceName$label $state"
        }

    val body: String
        get() = when (direction) {
            AlertDirection.LOW -> "현재 $level% (기준 $threshold%) — 충전이 필요합니다"
            AlertDirection.HIGH -> "현재 $level% (기준 $threshold%) — 충전을 멈춰도 됩니다"
        }
}

data class AlertEvaluation(val state: AlertState, val notifications: List<AlertNotification>)
