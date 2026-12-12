package io.teipub.chargecue.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.teipub.chargecue.model.BatteryComponent
import io.teipub.chargecue.monitor.DeviceStatus
import io.teipub.chargecue.monitor.MonitorSnapshot
import io.teipub.chargecue.settings.AlertDefaults
import io.teipub.chargecue.settings.AppSettings
import io.teipub.chargecue.settings.BudsMode
import io.teipub.chargecue.settings.DeviceSettings

/** 로그인 시 자동 실행 토글 상태. 개발 실행(패키징 전)에서는 [supported]가 false. */
data class AutoStartUi(val supported: Boolean, val enabled: Boolean, val message: String? = null)

@Composable
fun ChargeCueTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
        Surface(Modifier.fillMaxSize(), content = content)
    }
}

@Composable
fun SettingsScreen(
    snapshot: MonitorSnapshot,
    settings: AppSettings,
    now: Long,
    autoStart: AutoStartUi,
    onSettingsChange: (AppSettings) -> Unit,
    onAutoStartChange: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onTestNotification: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 기기
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("기기", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = onRefresh) { Text("지금 새로고침") }
        }
        snapshot.lastError?.let {
            Text("수집 실패: $it", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        if (snapshot.devices.isEmpty()) {
            Text(
                if (snapshot.lastPollAt == null) "기기를 확인하는 중…" else "배터리를 확인할 수 있는 블루투스 기기가 없습니다.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        snapshot.devices.forEach { device ->
            DeviceCard(
                device = device,
                settings = settings,
                now = now,
                onChange = { ds -> onSettingsChange(settings.copy(devices = settings.devices + (device.id to ds))) },
            )
        }

        HorizontalDivider()

        // 전역 기본값
        Text("알림 기본값", style = MaterialTheme.typography.titleLarge)
        Text("기기별로 따로 정하지 않은 기기에 적용됩니다.", style = MaterialTheme.typography.bodySmall)
        val d = settings.defaults
        fun setDefaults(nd: AlertDefaults) = onSettingsChange(settings.copy(defaults = nd))
        ThresholdRow("배터리 낮음 알림", "이하", d.lowEnabled, d.lowThreshold, AppSettings.LOW_RANGE,
            onEnabled = { setDefaults(d.copy(lowEnabled = it)) }, onValue = { setDefaults(d.copy(lowThreshold = it)) })
        ThresholdRow("충전 완료 알림", "이상", d.highEnabled, d.highThreshold, AppSettings.HIGH_RANGE,
            onEnabled = { setDefaults(d.copy(highEnabled = it)) }, onValue = { setDefaults(d.copy(highThreshold = it)) })
        IntSlider("재알림 여유폭 (히스테리시스)", d.hysteresis, AppSettings.HYSTERESIS_RANGE, "%p", enabled = true) {
            setDefaults(d.copy(hysteresis = it))
        }
        NumberField("같은 알림 사이 최소 간격 (분)", d.cooldownMinutes, AppSettings.COOLDOWN_RANGE) {
            setDefaults(d.copy(cooldownMinutes = it))
        }
        NumberField("확인 주기 (초)", settings.pollIntervalSeconds, AppSettings.POLL_RANGE) {
            onSettingsChange(settings.copy(pollIntervalSeconds = it))
        }

        HorizontalDivider()

        // 일반
        Text("일반", style = MaterialTheme.typography.titleLarge)
        LabeledSwitch("로그인 시 자동 실행", autoStart.enabled, enabled = autoStart.supported, onChange = onAutoStartChange)
        autoStart.message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        OutlinedButton(onClick = onTestNotification) { Text("테스트 알림 보내기") }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun DeviceCard(device: DeviceStatus, settings: AppSettings, now: Long, onChange: (DeviceSettings) -> Unit) {
    val ds = settings.devices[device.id] ?: DeviceSettings()
    val effective = settings.effective(device.id)
    var expanded by remember(device.id) { mutableStateOf(false) }
    val hasBuds = device.readings.any { it.component == BatteryComponent.LEFT || it.component == BatteryComponent.RIGHT }
    val hasCase = device.readings.any { it.component == BatteryComponent.CASE }

    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(DeviceLabels.name(device), style = MaterialTheme.typography.titleMedium)
                    Text(DeviceLabels.status(device, now), style = MaterialTheme.typography.bodySmall)
                }
                Text("알림", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.width(8.dp))
                Switch(ds.notificationsEnabled, onCheckedChange = { onChange(ds.copy(notificationsEnabled = it)) })
            }
            TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "세부 설정 닫기" else "세부 설정") }
            if (expanded) {
                val usesDefaults = ds.lowEnabled == null && ds.lowThreshold == null && ds.highEnabled == null && ds.highThreshold == null
                LabeledCheckbox("알림 기본값 따르기", usesDefaults) { useDefaults ->
                    onChange(
                        if (useDefaults) ds.copy(lowEnabled = null, lowThreshold = null, highEnabled = null, highThreshold = null)
                        else ds.copy(
                            lowEnabled = effective.lowEnabled, lowThreshold = effective.lowThreshold,
                            highEnabled = effective.highEnabled, highThreshold = effective.highThreshold,
                        ),
                    )
                }
                if (!usesDefaults) {
                    ThresholdRow("배터리 낮음 알림", "이하", effective.lowEnabled, effective.lowThreshold, AppSettings.LOW_RANGE,
                        onEnabled = { onChange(ds.copy(lowEnabled = it)) }, onValue = { onChange(ds.copy(lowThreshold = it)) })
                    ThresholdRow("충전 완료 알림", "이상", effective.highEnabled, effective.highThreshold, AppSettings.HIGH_RANGE,
                        onEnabled = { onChange(ds.copy(highEnabled = it)) }, onValue = { onChange(ds.copy(highThreshold = it)) })
                }
                if (hasBuds || ds.budsMode != BudsMode.MIN) {
                    Text("이어버드 적용 방식", style = MaterialTheme.typography.labelLarge)
                    LabeledRadio("L/R 중 낮은 쪽", ds.budsMode == BudsMode.MIN) { onChange(ds.copy(budsMode = BudsMode.MIN)) }
                    LabeledRadio("L, R 각각", ds.budsMode == BudsMode.EACH) { onChange(ds.copy(budsMode = BudsMode.EACH)) }
                }
                if (hasCase || ds.includeCase) {
                    LabeledCheckbox("케이스 잔량도 알림", ds.includeCase) { onChange(ds.copy(includeCase = it)) }
                }
            }
        }
    }
}

@Composable
private fun ThresholdRow(
    label: String,
    suffix: String,
    enabled: Boolean,
    value: Int,
    range: IntRange,
    onEnabled: (Boolean) -> Unit,
    onValue: (Int) -> Unit,
) {
    Column {
        LabeledSwitch(label, enabled, onChange = onEnabled)
        IntSlider(null, value, range, "% $suffix", enabled, onValue)
    }
}

/** 드래그 중에는 화면만 바꾸고, 손을 뗄 때 저장한다. */
@Composable
private fun IntSlider(label: String?, value: Int, range: IntRange, unit: String, enabled: Boolean, onCommit: (Int) -> Unit) {
    var current by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Column {
        label?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Slider(
                value = current,
                onValueChange = { current = it },
                onValueChangeFinished = { onCommit(current.toInt()) },
                valueRange = range.first.toFloat()..range.last.toFloat(),
                steps = 0,
                enabled = enabled,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(12.dp))
            Text("${current.toInt()}$unit", modifier = Modifier.width(72.dp))
        }
    }
}

/** 범위 안의 정수가 입력됐을 때만 반영한다. */
@Composable
private fun NumberField(label: String, value: Int, range: IntRange, onCommit: (Int) -> Unit) {
    var text by remember(value) { mutableStateOf(value.toString()) }
    val parsed = text.toIntOrNull()
    val valid = parsed != null && parsed in range
    OutlinedTextField(
        value = text,
        onValueChange = { input ->
            text = input.filter(Char::isDigit).take(5)
            text.toIntOrNull()?.takeIf { it in range }?.let(onCommit)
        },
        label = { Text(label) },
        isError = !valid,
        supportingText = { Text("${range.first}–${range.last}") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun LabeledSwitch(label: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun LabeledCheckbox(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, onCheckedChange = onChange)
        Text(label)
    }
}

@Composable
private fun LabeledRadio(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.selectable(selected, onClick = onSelect, role = Role.RadioButton),
    ) {
        RadioButton(selected, onClick = onSelect)
        Text(label)
    }
}

