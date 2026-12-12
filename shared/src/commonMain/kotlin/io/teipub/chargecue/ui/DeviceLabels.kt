package io.teipub.chargecue.ui

import io.teipub.chargecue.model.BatteryComponent
import io.teipub.chargecue.model.BatteryReading
import io.teipub.chargecue.monitor.DeviceStatus

object DeviceLabels {
    /** "45%" 또는 "L 80% · R 75% · 케이스 50%". 잔량이 없으면 "잔량 미지원". */
    fun levels(readings: List<BatteryReading>): String {
        if (readings.isEmpty()) return "잔량 미지원"
        return readings.sortedBy { it.component }.joinToString(" · ") {
            when (it.component) {
                BatteryComponent.MAIN -> "${it.level}%"
                BatteryComponent.LEFT -> "L ${it.level}%"
                BatteryComponent.RIGHT -> "R ${it.level}%"
                BatteryComponent.CASE -> "케이스 ${it.level}%"
            }
        }
    }

    fun name(device: DeviceStatus) = device.name.ifBlank { device.id }

    /** 트레이 메뉴 항목: "MX Master 3 — 45%". */
    fun trayItem(device: DeviceStatus) = "${name(device)} — ${levels(device.readings)}"

    /** 설정 화면 상태 줄: "연결됨 · 45%" / "연결 끊김 · 마지막 45% (10분 전)". */
    fun status(device: DeviceStatus, now: Long): String =
        if (device.isConnected) {
            "연결됨 · ${levels(device.readings)}"
        } else {
            val last = if (device.readings.isEmpty()) "잔량 정보 없음" else "마지막 ${levels(device.readings)}"
            "연결 끊김 · $last (${ago(now, device.lastSeenAt)})"
        }

    fun ago(now: Long, then: Long): String {
        val minutes = ((now - then).coerceAtLeast(0) / 60_000)
        return when {
            minutes < 1 -> "방금 전"
            minutes < 60 -> "${minutes}분 전"
            minutes < 60 * 24 -> "${minutes / 60}시간 전"
            else -> "${minutes / (60 * 24)}일 전"
        }
    }
}
