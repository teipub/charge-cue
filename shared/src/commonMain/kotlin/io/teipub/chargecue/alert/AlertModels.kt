package io.teipub.chargecue.alert

import io.teipub.chargecue.i18n.I18n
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
    val key: AlertKey get() = AlertKey(deviceId, target, direction)

    val title: String
        get() {
            val s = I18n.strings
            val label = when (target) {
                AlertTarget.MAIN, AlertTarget.BUDS -> ""
                AlertTarget.LEFT -> s.targetLeft
                AlertTarget.RIGHT -> s.targetRight
                AlertTarget.CASE -> s.targetCase
            }
            return if (direction == AlertDirection.LOW) s.lowTitle(deviceName, label, threshold)
            else s.highTitle(deviceName, label, threshold)
        }

    /** 예: "현재 18%". */
    val body: String
        get() = I18n.strings.currentLevel(level)
}

/** 알림 한 건을 식별하는 키(기기·대상·방향). 알림 센터의 알림을 대체·제거할 때 쓴다. */
data class AlertKey(val deviceId: String, val target: AlertTarget, val direction: AlertDirection)

/**
 * 판정 결과. [resolved]는 이번 판정에서 fired가 해제된 키(회복 또는 해당 알림을 끈 경우)로,
 * 해제되는 시점에 한 번만 담긴다.
 */
data class AlertEvaluation(
    val state: AlertState,
    val notifications: List<AlertNotification>,
    val resolved: List<AlertKey> = emptyList(),
)
