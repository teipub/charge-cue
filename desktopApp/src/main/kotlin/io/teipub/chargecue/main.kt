package io.teipub.chargecue

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.res.loadImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Notification
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberTrayState
import androidx.compose.ui.window.rememberWindowState
import io.teipub.chargecue.monitor.BatteryMonitor
import io.teipub.chargecue.platform.AutoStart
import io.teipub.chargecue.platform.FileStateStore
import io.teipub.chargecue.platform.SystemNotifier
import io.teipub.chargecue.provider.HostOs
import io.teipub.chargecue.provider.ProviderFactory
import io.teipub.chargecue.ui.AutoStartUi
import io.teipub.chargecue.ui.BatteryTrayPainter
import io.teipub.chargecue.ui.ChargeCueTheme
import io.teipub.chargecue.ui.DeviceLabels
import io.teipub.chargecue.ui.SettingsScreen
import io.teipub.chargecue.ui.TrayModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.SystemTray

fun main() {
    val os = ProviderFactory.currentOs()
    if (os == HostOs.MAC) {
        // 패키징 전(Gradle 실행)에도 Dock 아이콘을 숨긴다. 패키징본은 Info.plist의 LSUIElement로 처리.
        System.setProperty("apple.awt.UIElement", "true")
        // 메뉴바 아이콘을 템플릿 이미지로 써서 라이트/다크 모드에 맞춘다.
        System.setProperty("apple.awt.enableTemplateImages", "true")
        // 창 모양(제목 표시줄 포함)을 시스템 라이트/다크 모드에 맞춘다. 기본값은 항상 라이트라 다크 모드에서 제목 글자가 어둡게 나온다.
        System.setProperty("apple.awt.application.appearance", "system")
    }
    val store = FileStateStore()
    val autoStart = AutoStart.create(os)
    val trayAvailable = SystemTray.isSupported()

    application {
        val scope = rememberCoroutineScope()
        val trayState = rememberTrayState()
        val notifier = remember {
            SystemNotifier(trayNotify = { title, body ->
                trayState.sendNotification(Notification(title, body, Notification.Type.Warning))
            }, os = os)
        }
        val monitor = remember {
            BatteryMonitor(
                provider = ProviderFactory.create(os),
                store = store,
                onNotification = { notifier.send(it.title, it.body) },
                clock = System::currentTimeMillis,
            )
        }
        val snapshot by monitor.snapshot.collectAsState()
        val settings by monitor.settings.collectAsState()
        // 트레이를 쓸 수 없는 환경(예: AppIndicator 확장이 없는 GNOME)에서는 설정 창을 띄워 둔다.
        var settingsOpen by remember { mutableStateOf(!trayAvailable || System.getenv("CHARGECUE_OPEN_SETTINGS") == "1") }
        var autoStartUi by remember { mutableStateOf(autoStartState(autoStart)) }

        LaunchedEffect(Unit) {
            withContext(Dispatchers.Default) { monitor.run() }
        }
        fun refresh() {
            scope.launch(Dispatchers.Default) { monitor.pollOnce() }
        }

        if (trayAvailable) {
            val summary = TrayModel.summarize(snapshot, settings)
            val icon = remember(summary.lowestLevel, summary.warning) {
                BatteryTrayPainter(summary.lowestLevel, summary.warning, template = os == HostOs.MAC)
            }
            Tray(
                icon = icon,
                state = trayState,
                tooltip = summary.tooltip,
                onAction = { settingsOpen = true },
                menu = {
                    val connected = TrayModel.connected(snapshot.devices)
                    if (connected.isEmpty()) {
                        Item(if (snapshot.lastPollAt == null) "기기 확인 중…" else "연결된 기기 없음", enabled = false, onClick = {})
                    }
                    connected.forEach { device ->
                        Item(DeviceLabels.trayItem(device), onClick = { settingsOpen = true })
                    }
                    Separator()
                    Item("지금 새로고침", onClick = ::refresh)
                    Item("설정…", onClick = { settingsOpen = true })
                    Separator()
                    Item("종료", onClick = ::exitApplication)
                },
            )
        }

        // 설정 창 아이콘(Windows/Linux 작업표시줄용). 리소스에서 한 번만 읽는다.
        val appIcon = remember {
            Thread.currentThread().contextClassLoader.getResourceAsStream("icon.png")
                ?.use { BitmapPainter(loadImageBitmap(it)) }
        }

        if (settingsOpen) {
            Window(
                onCloseRequest = { if (trayAvailable) settingsOpen = false else exitApplication() },
                title = "ChargeCue 설정",
                icon = appIcon,
                state = rememberWindowState(width = 520.dp, height = 760.dp),
            ) {
                LaunchedEffect(Unit) {
                    if (os == HostOs.MAC) {
                        // 내용을 제목 표시줄 아래까지 그리고 제목 표시줄을 투명하게 해서 창 배경과 하나로 보이게 한다.
                        window.rootPane.putClientProperty("apple.awt.fullWindowContent", true)
                        window.rootPane.putClientProperty("apple.awt.transparentTitleBar", true)
                    }
                    window.toFront()
                }
                ChargeCueTheme {
                    SettingsScreen(
                        snapshot = snapshot,
                        settings = settings,
                        now = System.currentTimeMillis(),
                        autoStart = autoStartUi,
                        onSettingsChange = { scope.launch(Dispatchers.Default) { monitor.updateSettings(it) } },
                        onAutoStartChange = { enabled ->
                            autoStartUi = try {
                                autoStart.setEnabled(enabled)
                                autoStartState(autoStart)
                            } catch (e: Exception) {
                                autoStartState(autoStart).copy(message = "변경 실패: ${e.message}")
                            }
                        },
                        onRefresh = ::refresh,
                        onTestNotification = { notifier.send("ChargeCue 테스트 알림", "알림이 이렇게 표시됩니다.") },
                        topInset = if (os == HostOs.MAC) 28.dp else 0.dp,
                    )
                }
            }
        }
    }
}

private fun autoStartState(autoStart: AutoStart) = AutoStartUi(
    supported = autoStart.isSupported,
    enabled = autoStart.isSupported && autoStart.isEnabled(),
    message = if (autoStart.isSupported) null else "설치된 앱에서만 설정할 수 있습니다 (개발 실행 중).",
)
