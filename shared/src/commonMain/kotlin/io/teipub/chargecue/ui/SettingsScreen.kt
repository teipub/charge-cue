package io.teipub.chargecue.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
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
import dev.nucleusframework.macoscompose.theme.ControlSize
import dev.nucleusframework.macoscompose.theme.LocalControlSize
import dev.nucleusframework.macoscompose.theme.MacosTheme
import dev.nucleusframework.macoscompose.theme.Typography
import io.teipub.chargecue.model.BatteryComponent
import io.teipub.chargecue.monitor.DeviceStatus
import io.teipub.chargecue.monitor.MonitorSnapshot
import io.teipub.chargecue.settings.AlertDefaults
import io.teipub.chargecue.settings.AppSettings
import io.teipub.chargecue.settings.BudsMode
import io.teipub.chargecue.settings.DeviceSettings

/** 로그인 시 자동 실행 토글 상태. 개발 실행(패키징 전)에서는 [supported]가 false. */
data class AutoStartUi(val supported: Boolean, val enabled: Boolean, val message: String? = null)

/** macOS 시스템 설정 크기(본문 13pt, 보조 11pt). 라이브러리 기본값은 iOS 크기(17sp)라 그대로 쓰면 크다. */
private fun macTypography(): Typography {
    fun ts(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
        TextStyle(fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = 0.sp)
    return Typography(
        largeTitle = ts(26, 32, FontWeight.Bold),
        title1 = ts(22, 28),
        title2 = ts(17, 22),
        title3 = ts(15, 20),
        headline = ts(13, 16, FontWeight.SemiBold),
        body = ts(13, 16),
        callout = ts(12, 15),
        subheadline = ts(12, 15),
        footnote = ts(11, 14),
        caption1 = ts(11, 14),
        caption2 = ts(10, 12),
    )
}

private val RowMinHeight = 32.dp
private val ContentPadding = 16.dp

@Composable
fun ChargeCueTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MacosTheme(darkTheme = dark, typography = macTypography()) {
        CompositionLocalProvider(LocalControlSize provides ControlSize.Small) {
            Box(Modifier.fillMaxSize().background(MacosTheme.colorScheme.background), content = { content() })
        }
    }
}

/** 한 줄 높이를 줄이고 안쪽 여백을 줄인 [GroupedListItem]. */
@Composable
private fun Item(
    onClick: (() -> Unit)? = null,
    showDivider: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) = GroupedListItem(
    onClick = onClick,
    showDivider = showDivider,
    dividerInset = 12.dp,
    minHeight = RowMinHeight,
    trailing = trailing,
    content = content,
)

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
    /** 내용 전체(topInset·여백 포함)의 높이. 창이 내용에 맞게 크기를 조정할 때 쓴다. */
    onContentHeightChange: (Dp) -> Unit = {},
) {
    val density = LocalDensity.current
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Column(
            Modifier
                .fillMaxWidth()
                .onSizeChanged { onContentHeightChange(with(density) { it.height.toDp() }) }
                .padding(top = topInset)
                .padding(horizontal = ContentPadding, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (notificationsDenied) {
                GroupedList {
                    Item(trailing = {
                        PushButton(I18n.strings.openSystemSettings, onClick = onOpenNotificationSettings, style = PushButtonStyle.Default)
                    }) {
                        Text(I18n.strings.notificationsDisabledWarning, color = MacosTheme.colorScheme.destructive, style = MacosTheme.typography.footnote)
                    }
                }
            }
            // 기기
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle(I18n.strings.sectionDevices, Modifier.weight(1f))
                PushButton(I18n.strings.refreshNow, onClick = onRefresh, style = PushButtonStyle.Secondary)
            }
            snapshot.lastError?.let {
                Text(I18n.strings.collectFailed(it), color = MacosTheme.colorScheme.destructive, style = MacosTheme.typography.footnote)
            }
            if (snapshot.devices.isEmpty()) {
                Text(
                    if (snapshot.lastPollAt == null) I18n.strings.checkingDevices else I18n.strings.noDevices,
                    color = MacosTheme.colorScheme.textSecondary,
                    style = MacosTheme.typography.footnote,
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
            Spacer(Modifier.height(6.dp))
            SectionTitle(I18n.strings.sectionDefaults)
            val d = settings.defaults
            fun setDefaults(nd: AlertDefaults) = onSettingsChange(settings.copy(defaults = nd))
            var advancedOpen by remember { mutableStateOf(false) }
            GroupedList {
                ThresholdRows(I18n.strings.lowBatteryAlert, I18n.strings.orBelow, d.lowEnabled, d.lowThreshold, AppSettings.LOW_RANGE,
                    onEnabled = { setDefaults(d.copy(lowEnabled = it)) }, onValue = { setDefaults(d.copy(lowThreshold = it)) })
                ThresholdRows(I18n.strings.chargeCompleteAlert, I18n.strings.orAbove, d.highEnabled, d.highThreshold, AppSettings.HIGH_RANGE,
                    onEnabled = { setDefaults(d.copy(highEnabled = it)) }, onValue = { setDefaults(d.copy(highThreshold = it)) })
                Item(
                    onClick = { advancedOpen = !advancedOpen },
                    showDivider = advancedOpen,
                    trailing = { Chevron(advancedOpen) },
                ) { Text(I18n.strings.advanced) }
                if (advancedOpen) {
                    GroupedListItem(minHeight = RowMinHeight, dividerInset = 12.dp) {
                        LabeledSlider(I18n.strings.hysteresis, d.hysteresis, AppSettings.HYSTERESIS_RANGE, "%p") { setDefaults(d.copy(hysteresis = it)) }
                    }
                    Item(trailing = { NumberStepper(d.cooldownMinutes, AppSettings.COOLDOWN_RANGE, step = 5) { setDefaults(d.copy(cooldownMinutes = it)) } }) {
                        Text(I18n.strings.cooldownMinutes)
                    }
                    Item(trailing = { NumberStepper(d.repeatMinutes, AppSettings.REPEAT_RANGE, step = 5) { setDefaults(d.copy(repeatMinutes = it)) } }) {
                        Text(I18n.strings.repeatMinutes)
                    }
                    Item(
                        showDivider = false,
                        trailing = { NumberStepper(settings.pollIntervalSeconds, AppSettings.POLL_RANGE, step = 30) { onSettingsChange(settings.copy(pollIntervalSeconds = it)) } },
                    ) { Text(I18n.strings.pollIntervalSeconds) }
                }
            }
            Text(
                I18n.strings.defaultsHint,
                modifier = Modifier.padding(start = 4.dp),
                color = MacosTheme.colorScheme.textSecondary,
                style = MacosTheme.typography.footnote,
            )

            // 일반
            Spacer(Modifier.height(6.dp))
            SectionTitle(I18n.strings.sectionGeneral)
            GroupedList {
                Item(trailing = { Switch(autoStart.enabled, onCheckedChange = onAutoStartChange, enabled = autoStart.supported) }) {
                    Column {
                        Text(I18n.strings.launchAtLogin)
                        autoStart.message?.let {
                            Text(it, color = MacosTheme.colorScheme.textSecondary, style = MacosTheme.typography.footnote)
                        }
                    }
                }
                Item(showDivider = false) {
                    PushButton(I18n.strings.sendTestNotification, onClick = onTestNotification, style = PushButtonStyle.Secondary)
                }
            }
        }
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
private fun Chevron(expanded: Boolean) {
    Text(if (expanded) "⌄" else "›", color = MacosTheme.colorScheme.textSecondary)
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
        Item(
            onClick = { expanded = !expanded },
            showDivider = expanded,
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Chevron(expanded)
                    Switch(ds.notificationsEnabled, onCheckedChange = { onChange(ds.copy(notificationsEnabled = it)) })
                }
            },
        ) {
            Column {
                Text(DeviceLabels.name(device), style = MacosTheme.typography.headline)
                Text(DeviceLabels.status(device, now), color = MacosTheme.colorScheme.textSecondary, style = MacosTheme.typography.footnote)
            }
        }
        if (expanded) {
            val showBuds = hasBuds || ds.budsMode != BudsMode.MIN
            val showCase = hasCase || ds.includeCase
            Item(showDivider = !usesDefaults || showBuds || showCase) {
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
                    onEnabled = { onChange(ds.copy(lowEnabled = it)) }, onValue = { onChange(ds.copy(lowThreshold = it)) },
                    showDivider = true)
                ThresholdRows(I18n.strings.chargeCompleteAlert, I18n.strings.orAbove, effective.highEnabled, effective.highThreshold, AppSettings.HIGH_RANGE,
                    onEnabled = { onChange(ds.copy(highEnabled = it)) }, onValue = { onChange(ds.copy(highThreshold = it)) },
                    showDivider = showBuds || showCase)
            }
            if (showBuds) {
                Item(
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
                Item(showDivider = false) {
                    CheckBox(ds.includeCase, label = I18n.strings.includeCaseAlert, onCheckedChange = { onChange(ds.copy(includeCase = it)) })
                }
            }
        }
    }
}

/** 스위치 줄. 켜져 있을 때만 슬라이더 줄이 이어진다. 이하/이상은 제목 괄호에 넣는다. */
@Composable
private fun ThresholdRows(
    label: String,
    suffix: String,
    enabled: Boolean,
    value: Int,
    range: IntRange,
    onEnabled: (Boolean) -> Unit,
    onValue: (Int) -> Unit,
    showDivider: Boolean = true,
) {
    Item(showDivider = showDivider || enabled, trailing = { Switch(enabled, onCheckedChange = onEnabled) }) { Text("$label ($suffix)") }
    if (enabled) {
        GroupedListItem(minHeight = RowMinHeight, dividerInset = 12.dp, showDivider = showDivider) {
            IntSlider(value, range, "%", enabled = true, onCommit = onValue)
        }
    }
}

/** 제목 + 값 한 줄, 그 아래 슬라이더. */
@Composable
private fun LabeledSlider(label: String, value: Int, range: IntRange, unit: String, onCommit: (Int) -> Unit) {
    var current by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, modifier = Modifier.weight(1f))
            Text("${current.toInt()}$unit", color = MacosTheme.colorScheme.textSecondary)
        }
        Slider(
            value = current,
            onValueChange = { current = it },
            onValueChangeFinished = { onCommit(current.toInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = 0,
            modifier = Modifier.fillMaxWidth(),
        )
    }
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
        Spacer(Modifier.width(8.dp))
        Text(
            "${current.toInt()}$unit",
            modifier = Modifier.width(36.dp),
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
