package io.teipub.chargecue.ui

import io.teipub.chargecue.alert.AlertEngine
import io.teipub.chargecue.i18n.I18n
import io.teipub.chargecue.model.BluetoothDeviceBattery
import io.teipub.chargecue.monitor.DeviceStatus
import io.teipub.chargecue.monitor.MonitorSnapshot
import io.teipub.chargecue.settings.AppSettings

/** 트레이 아이콘·툴팁에 필요한 요약. */
data class TraySummary(
    /** 연결된 기기 중 가장 낮은 잔량 (알림 대상 기준). 없으면 null. */
    val lowestLevel: Int?,
    val lowestDeviceName: String?,
    /** Low 임계치 이하인 연결 기기가 있으면 true (F-TRAY-4). */
    val warning: Boolean,
    val tooltip: String,
)

object TrayModel {
    fun summarize(snapshot: MonitorSnapshot, settings: AppSettings): TraySummary {
        var lowest: Pair<String, Int>? = null
        var warning = false
        for (d in snapshot.devices.filter { it.isConnected }) {
            val cfg = settings.effective(d.id)
            val asDevice = BluetoothDeviceBattery(d.id, d.name, true, d.readings, "")
            for ((_, level) in AlertEngine.targetLevels(asDevice, cfg)) {
                if (lowest == null || level < lowest.second) lowest = DeviceLabels.name(d) to level
                if (cfg.notificationsEnabled && cfg.lowEnabled && level <= cfg.lowThreshold) warning = true
            }
        }
        val tooltip = buildString {
            append("ChargeCue")
            lowest?.let { append(" — ${it.first} ${it.second}%") }
            snapshot.lastError?.let { append(I18n.strings.trayCollectFailedSuffix) }
        }
        return TraySummary(lowest?.second, lowest?.first, warning, tooltip)
    }

    fun connected(devices: List<DeviceStatus>) = devices.filter { it.isConnected }
}
