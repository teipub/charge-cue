package io.teipub.chargecue.settings

import kotlinx.serialization.Serializable

/** 전역 알림 기본값 (PRD §5.3). */
@Serializable
data class AlertDefaults(
    val lowEnabled: Boolean = true,
    val lowThreshold: Int = 20,
    val highEnabled: Boolean = true,
    val highThreshold: Int = 80,
    val hysteresis: Int = 5,
    val cooldownMinutes: Int = 60,
    /** Low 상태가 계속될 때 다시 알리는 간격(분). 0이면 반복하지 않는다. */
    val repeatMinutes: Int = 0,
)

/** AirPods 계열에서 L/R 잔량에 규칙을 적용하는 방식. */
@Serializable
enum class BudsMode {
    /** L/R 중 낮은 값 하나에 적용 (기본). */
    MIN,

    /** L, R 각각 적용. */
    EACH,
}

/** 기기별 설정. null인 값은 전역 기본값을 따른다. */
@Serializable
data class DeviceSettings(
    val notificationsEnabled: Boolean = true,
    val lowEnabled: Boolean? = null,
    val lowThreshold: Int? = null,
    val highEnabled: Boolean? = null,
    val highThreshold: Int? = null,
    val budsMode: BudsMode = BudsMode.MIN,
    val includeCase: Boolean = false,
)

@Serializable
data class AppSettings(
    val defaults: AlertDefaults = AlertDefaults(),
    val pollIntervalSeconds: Int = 60,
    val launchAtLogin: Boolean = false,
    /** 키: 기기 id (정규화한 MAC). */
    val devices: Map<String, DeviceSettings> = emptyMap(),
) {
    fun effective(deviceId: String): EffectiveAlertSettings {
        val d = devices[deviceId] ?: DeviceSettings()
        val low = clampLow(d.lowThreshold ?: defaults.lowThreshold)
        return EffectiveAlertSettings(
            notificationsEnabled = d.notificationsEnabled,
            lowEnabled = d.lowEnabled ?: defaults.lowEnabled,
            lowThreshold = low,
            highEnabled = d.highEnabled ?: defaults.highEnabled,
            highThreshold = clampHigh(d.highThreshold ?: defaults.highThreshold, low),
            hysteresis = defaults.hysteresis.coerceIn(HYSTERESIS_RANGE),
            cooldownMillis = defaults.cooldownMinutes.coerceIn(COOLDOWN_RANGE) * 60_000L,
            repeatMillis = defaults.repeatMinutes.coerceIn(REPEAT_RANGE) * 60_000L,
            budsMode = d.budsMode,
            includeCase = d.includeCase,
        )
    }

    /** 저장된 값이 허용 범위를 벗어났으면 범위 안으로 보정한다. */
    fun normalized(): AppSettings {
        val low = clampLow(defaults.lowThreshold)
        return copy(
            defaults = defaults.copy(
                lowThreshold = low,
                highThreshold = clampHigh(defaults.highThreshold, low),
                hysteresis = defaults.hysteresis.coerceIn(HYSTERESIS_RANGE),
                cooldownMinutes = defaults.cooldownMinutes.coerceIn(COOLDOWN_RANGE),
                repeatMinutes = defaults.repeatMinutes.coerceIn(REPEAT_RANGE),
            ),
            pollIntervalSeconds = pollIntervalSeconds.coerceIn(POLL_RANGE),
        )
    }

    companion object {
        val LOW_RANGE = 1..99
        val HIGH_RANGE = 1..100
        val HYSTERESIS_RANGE = 1..20
        val COOLDOWN_RANGE = 0..1440
        val REPEAT_RANGE = 0..1440
        val POLL_RANGE = 30..3600

        private fun clampLow(v: Int) = v.coerceIn(LOW_RANGE)

        /** High는 Low보다 커야 한다. */
        private fun clampHigh(v: Int, low: Int) = v.coerceIn(HIGH_RANGE).coerceAtLeast(low + 1)
    }
}

data class EffectiveAlertSettings(
    val notificationsEnabled: Boolean,
    val lowEnabled: Boolean,
    val lowThreshold: Int,
    val highEnabled: Boolean,
    val highThreshold: Int,
    val hysteresis: Int,
    val cooldownMillis: Long,
    /** 0이면 Low 반복 알림 끔. */
    val repeatMillis: Long,
    val budsMode: BudsMode,
    val includeCase: Boolean,
)
