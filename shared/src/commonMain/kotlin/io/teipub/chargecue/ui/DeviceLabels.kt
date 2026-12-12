package io.teipub.chargecue.ui

import io.teipub.chargecue.i18n.I18n
import io.teipub.chargecue.model.BatteryComponent
import io.teipub.chargecue.model.BatteryReading
import io.teipub.chargecue.monitor.DeviceStatus

object DeviceLabels {
    /** "45%" 또는 "L 80% · R 75% · 케이스 50%". 잔량이 없으면 "잔량 미지원". */
    fun levels(readings: List<BatteryReading>): String {
        if (readings.isEmpty()) return I18n.strings.levelUnsupported
        return readings.sortedBy { it.component }.joinToString(" · ") {
            when (it.component) {
                BatteryComponent.MAIN -> "${it.level}%"
                BatteryComponent.LEFT -> "L ${it.level}%"
                BatteryComponent.RIGHT -> "R ${it.level}%"
                BatteryComponent.CASE -> I18n.strings.caseLevel(it.level)
            }
        }
    }

    fun name(device: DeviceStatus) = device.name.ifBlank { device.id }

    /** 트레이 메뉴 항목: "MX Master 3 — 45%". */
    fun trayItem(device: DeviceStatus) = "${name(device)} — ${levels(device.readings)}"

    /** 설정 화면 상태 줄: "연결됨 · 45%" / "연결 끊김 · 마지막 45% (10분 전)". */
    fun status(device: DeviceStatus, now: Long): String =
        if (device.isConnected) {
            I18n.strings.statusConnected(levels(device.readings))
        } else {
            val last = if (device.readings.isEmpty()) I18n.strings.noLevelInfo else I18n.strings.lastLevels(levels(device.readings))
            I18n.strings.statusDisconnected(last, ago(now, device.lastSeenAt))
        }

    fun ago(now: Long, then: Long): String {
        val minutes = ((now - then).coerceAtLeast(0) / 60_000)
        return when {
            minutes < 1 -> I18n.strings.agoJustNow
            minutes < 60 -> I18n.strings.agoMinutes(minutes)
            minutes < 60 * 24 -> I18n.strings.agoHours(minutes / 60)
            else -> I18n.strings.agoDays(minutes / (60 * 24))
        }
    }
}
