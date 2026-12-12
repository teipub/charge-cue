package io.teipub.chargecue.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.teipub.chargecue.i18n.I18n
import dev.nucleusframework.macoscompose.components.CheckBox
import dev.nucleusframework.macoscompose.components.GroupedList
import dev.nucleusframework.macoscompose.components.GroupedListItem
import dev.nucleusframework.macoscompose.components.PushButton
import dev.nucleusframework.macoscompose.components.PushButtonStyle
import dev.nucleusframework.macoscompose.components.SegmentedControl
import dev.nucleusframework.macoscompose.components.Slider
import dev.nucleusframework.macoscompose.components.StepperField
import dev.nucleusframework.macoscompose.components.Switch
import dev.nucleusframework.macoscompose.components.Text
import dev.nucleusframework.macoscompose.theme.MacosTheme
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
    MacosTheme(darkTheme = dark) {
        Box(Modifier.fillMaxSize().background(MacosTheme.colorScheme.background), content = { content() })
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
    /** 내용이 제목 표시줄 아래까지 이어지는 창(macOS)에서 신호등 버튼·제목과 겹치지 않게 둘 위쪽 여백. */
    topInset: Dp = 0.dp,
    /** 시스템에서 알림 권한이 꺼져 있을 때 true. 맨 위에 경고와 설정 열기 버튼을 보여 준다. */
    notificationsDenied: Boolean = false,
    onOpenNotificationSettings: () -> Unit = {},
) {
    Column(
        Modifier.fillMaxSize().padding(top = topInset).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (notificationsDenied) {
            GroupedList {
                GroupedListItem(showDivider = true) {
                    Text(I18n.strings.notificationsDisabledWarning, color = MacosTheme.colorScheme.destructive)
                }
                GroupedListItem(showDivider = false) {
                    PushButton(I18n.strings.openSystemSettings, onClick = onOpenNotificationSettings, style = PushButtonStyle.Default)
                }
            }
            Spacer(Modifier.height(4.dp))
        }
        // 기기
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle(I18n.strings.sectionDevices, Modifier.weight(1f))
            PushButton(I18n.strings.refreshNow, onClick = onRefresh, style = PushButtonStyle.Default)
        }
        snapshot.lastError?.let {
            Text(I18n.strings.collectFailed(it), color = MacosTheme.colorScheme.destructive, style = MacosTheme.typography.footnote)
        }
        if (snapshot.devices.isEmpty()) {
            Text(
                if (snapshot.lastPollAt == null) I18n.strings.checkingDevices else I18n.strings.noDevices,
                color = MacosTheme.colorScheme.textSecondary,
            )
        }
        snapshot.devices.forEach { device ->
            DeviceGroup(
                device = device,
                settings = settings,
                now = now,
                onChange = { ds -> onSettingsChange(settings.copy(devices = settings.devices + (device.id to ds))) },
            )
        }

        // 전역 기본값
        Spacer(Modifier.height(8.dp))
        SectionTitle(I18n.strings.sectionDefaults)
        Text(
            I18n.strings.defaultsHint,
            color = MacosTheme.colorScheme.textSecondary,
            style = MacosTheme.typography.footnote,
        )
        val d = settings.defaults
        fun setDefaults(nd: AlertDefaults) = onSettingsChange(settings.copy(defaults = nd))
        GroupedList {
            ThresholdRows(I18n.strings.lowBatteryAlert, I18n.strings.orBelow, d.lowEnabled, d.lowThreshold, AppSettings.LOW_RANGE,
                onEnabled = { setDefaults(d.copy(lowEnabled = it)) }, onValue = { setDefaults(d.copy(lowThreshold = it)) })
            ThresholdRows(I18n.strings.chargeCompleteAlert, I18n.strings.orAbove, d.highEnabled, d.highThreshold, AppSettings.HIGH_RANGE,
                onEnabled = { setDefaults(d.copy(highEnabled = it)) }, onValue = { setDefaults(d.copy(highThreshold = it)) })
            GroupedListItem(showDivider = true) { Text(I18n.strings.hysteresis) }
            GroupedListItem { IntSlider(d.hysteresis, AppSettings.HYSTERESIS_RANGE, "%p", enabled = true) { setDefaults(d.copy(hysteresis = it)) } }
            GroupedListItem(
                trailing = { NumberStepper(d.cooldownMinutes, AppSettings.COOLDOWN_RANGE, step = 5) { setDefaults(d.copy(cooldownMinutes = it)) } },
            ) { Text(I18n.strings.cooldownMinutes) }
            GroupedListItem(
                trailing = { NumberStepper(d.repeatMinutes, AppSettings.REPEAT_RANGE, step = 5) { setDefaults(d.copy(repeatMinutes = it)) } },
            ) { Text(I18n.strings.repeatMinutes) }
            GroupedListItem(
                showDivider = false,
                trailing = { NumberStepper(settings.pollIntervalSeconds, AppSettings.POLL_RANGE, step = 30) { onSettingsChange(settings.copy(pollIntervalSeconds = it)) } },
            ) { Text(I18n.strings.pollIntervalSeconds) }
        }

        // 일반
        Spacer(Modifier.height(8.dp))
        SectionTitle(I18n.strings.sectionGeneral)
        GroupedList {
            GroupedListItem(
                trailing = { Switch(autoStart.enabled, onCheckedChange = onAutoStartChange, enabled = autoStart.supported) },
            ) {
                Column {
                    Text(I18n.strings.launchAtLogin)
                    autoStart.message?.let {
                        Text(it, color = MacosTheme.colorScheme.textSecondary, style = MacosTheme.typography.footnote)
                    }
                }
            }
            GroupedListItem(showDivider = false) {
                PushButton(I18n.strings.sendTestNotification, onClick = onTestNotification, style = PushButtonStyle.Default)
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.padding(start = 4.dp),
        color = MacosTheme.colorScheme.textSecondary,
        style = MacosTheme.typography.headline,
    )
}

@Composable
private fun DeviceGroup(device: DeviceStatus, settings: AppSettings, now: Long, onChange: (DeviceSettings) -> Unit) {
    val ds = settings.devices[device.id] ?: DeviceSettings()
    val effective = settings.effective(device.id)
    var expanded by remember(device.id) { mutableStateOf(false) }
    val hasBuds = device.readings.any { it.component == BatteryComponent.LEFT || it.component == BatteryComponent.RIGHT }
    val hasCase = device.readings.any { it.component == BatteryComponent.CASE }
    val usesDefaults = ds.lowEnabled == null && ds.lowThreshold == null && ds.highEnabled == null && ds.highThreshold == null

    GroupedList {
        GroupedListItem(
            showDivider = true,
            trailing = { Switch(ds.notificationsEnabled, onCheckedChange = { onChange(ds.copy(notificationsEnabled = it)) }) },
        ) {
            Column {
                Text(DeviceLabels.name(device), style = MacosTheme.typography.headline)
                Text(DeviceLabels.status(device, now), color = MacosTheme.colorScheme.textSecondary, style = MacosTheme.typography.footnote)
            }
        }
        GroupedListItem(
            onClick = { expanded = !expanded },
            showDivider = expanded,
            trailing = { Text(if (expanded) "⌄" else "›", color = MacosTheme.colorScheme.textSecondary) },
        ) { Text(I18n.strings.deviceDetails) }
        if (expanded) {
            GroupedListItem {
                CheckBox(usesDefaults, label = I18n.strings.followDefaults, onCheckedChange = { useDefaults ->
                    onChange(
                        if (useDefaults) ds.copy(lowEnabled = null, lowThreshold = null, highEnabled = null, highThreshold = null)
                        else ds.copy(
                            lowEnabled = effective.lowEnabled, lowThreshold = effective.lowThreshold,
                            highEnabled = effective.highEnabled, highThreshold = effective.highThreshold,
                        ),
                    )
                })
            }
            if (!usesDefaults) {
                ThresholdRows(I18n.strings.lowBatteryAlert, I18n.strings.orBelow, effective.lowEnabled, effective.lowThreshold, AppSettings.LOW_RANGE,
                    onEnabled = { onChange(ds.copy(lowEnabled = it)) }, onValue = { onChange(ds.copy(lowThreshold = it)) })
                ThresholdRows(I18n.strings.chargeCompleteAlert, I18n.strings.orAbove, effective.highEnabled, effective.highThreshold, AppSettings.HIGH_RANGE,
                    onEnabled = { onChange(ds.copy(highEnabled = it)) }, onValue = { onChange(ds.copy(highThreshold = it)) })
            }
            val showBuds = hasBuds || ds.budsMode != BudsMode.MIN
            val showCase = hasCase || ds.includeCase
            if (showBuds) {
                GroupedListItem(
                    showDivider = showCase,
                    trailing = {
                        SegmentedControl(
                            options = listOf(I18n.strings.budsModeMin, I18n.strings.budsModeEach),
                            selectedIndex = if (ds.budsMode == BudsMode.EACH) 1 else 0,
                            onSelectedIndexChange = { onChange(ds.copy(budsMode = if (it == 1) BudsMode.EACH else BudsMode.MIN)) },
                        )
                    },
                ) { Text(I18n.strings.budsModeLabel) }
            }
            if (showCase) {
                GroupedListItem(showDivider = false) {
                    CheckBox(ds.includeCase, label = I18n.strings.includeCaseAlert, onCheckedChange = { onChange(ds.copy(includeCase = it)) })
                }
            }
        }
    }
}

/** 스위치 줄 + 슬라이더 줄 한 쌍. */
@Composable
private fun ThresholdRows(
    label: String,
    suffix: String,
    enabled: Boolean,
    value: Int,
    range: IntRange,
    onEnabled: (Boolean) -> Unit,
    onValue: (Int) -> Unit,
) {
    GroupedListItem(trailing = { Switch(enabled, onCheckedChange = onEnabled) }) { Text(label) }
    GroupedListItem { IntSlider(value, range, "% $suffix", enabled, onValue) }
}

/** 드래그 중에는 화면만 바꾸고, 손을 뗄 때 저장한다. */
@Composable
private fun IntSlider(value: Int, range: IntRange, unit: String, enabled: Boolean, onCommit: (Int) -> Unit) {
    var current by remember(value) { mutableFloatStateOf(value.toFloat()) }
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
        Text(
            "${current.toInt()}$unit",
            modifier = Modifier.width(140.dp),
            color = if (enabled) MacosTheme.colorScheme.textPrimary else MacosTheme.colorScheme.textTertiary,
        )
    }
}

/** 범위 안의 정수가 입력됐을 때만 반영한다. 범위 밖이거나 숫자가 아니면 에러 표시. */
@Composable
private fun NumberStepper(value: Int, range: IntRange, step: Int, onCommit: (Int) -> Unit) {
    var text by remember(value) { mutableStateOf(value.toString()) }
    val parsed = text.toIntOrNull()
    val valid = parsed != null && parsed in range
    fun bump(delta: Int) {
        val next = ((parsed ?: value) + delta).coerceIn(range.first, range.last)
        text = next.toString()
        onCommit(next)
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!valid) {
            Text("${range.first}–${range.last}", color = MacosTheme.colorScheme.destructive, style = MacosTheme.typography.footnote)
        }
        StepperField(
            value = text,
            onValueChange = { input ->
                text = input.filter(Char::isDigit).take(5)
                text.toIntOrNull()?.takeIf { it in range }?.let(onCommit)
            },
            onIncrement = { bump(step) },
            onDecrement = { bump(-step) },
        )
    }
}
