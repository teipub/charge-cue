package io.teipub.chargecue

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Notification
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberTrayState
import androidx.compose.ui.window.rememberWindowState
import io.teipub.chargecue.i18n.I18n
import io.teipub.chargecue.i18n.LanguageResolver
import io.teipub.chargecue.monitor.BatteryMonitor
import io.teipub.chargecue.monitor.WakeDetector
import io.teipub.chargecue.platform.AutoStart
import io.teipub.chargecue.platform.FileStateStore
import io.teipub.chargecue.platform.NotificationPermission
import io.teipub.chargecue.platform.NotificationSettingsLauncher
import io.teipub.chargecue.platform.SingleInstance
import io.teipub.chargecue.platform.SystemNotifier
import io.teipub.chargecue.provider.DemoBatteryProvider
import io.teipub.chargecue.provider.HostOs
import io.teipub.chargecue.provider.ProviderFactory
import io.teipub.chargecue.ui.AutoStartUi
import io.teipub.chargecue.ui.BatteryTrayPainter
import io.teipub.chargecue.ui.ChargeCueTheme
import io.teipub.chargecue.ui.DeviceLabels
import io.teipub.chargecue.ui.SettingsScreen
import io.teipub.chargecue.ui.TrayModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.awt.SystemTray
import java.awt.desktop.AppReopenedListener
import java.awt.desktop.SystemSleepEvent
import java.awt.desktop.SystemSleepListener
import java.util.concurrent.atomic.AtomicReference
import javax.swing.SwingUtilities
import org.jetbrains.skia.Image

/** 절전 해제 후 수집 예약 동작. composition 안에서 채워진다. */
@Volatile
private var scheduleWake: () -> Unit = {}
private fun scheduleWakePoll() = scheduleWake()

/** 알림 클릭 시 설정 창을 여는 동작. composition 안에서 채워진다. */
private val showHook = java.util.concurrent.atomic.AtomicReference<() -> Unit> {}

fun main() {
    LanguageResolver.apply()
    val os = ProviderFactory.currentOs()
    if (os == HostOs.MAC) {
        // 패키징 전(Gradle 실행)에도 Dock 아이콘을 숨긴다. 패키징본은 Info.plist의 LSUIElement로 처리.
        System.setProperty("apple.awt.UIElement", "true")
        // 메뉴바 아이콘을 템플릿 이미지로 써서 라이트/다크 모드에 맞춘다.
        System.setProperty("apple.awt.enableTemplateImages", "true")
        // 창 모양(제목 표시줄 포함)을 시스템 라이트/다크 모드에 맞춘다. 기본값은 항상 라이트라 다크 모드에서 제목 글자가 어둡게 나온다.
        System.setProperty("apple.awt.application.appearance", "system")
    }
    // 중복 실행 방지: 이미 실행 중이면 그 인스턴스에 설정 창을 열도록 알리고 종료한다.
    // 데모 모드(README 스크린샷용): 가짜 기기, 임시 디렉터리 저장소·잠금, 알림 무시. 실제 설정/상태 파일을 건드리지 않는다.
    val demo = System.getenv("CHARGECUE_DEMO") == "1"
    val demoDir = if (demo) java.nio.file.Files.createTempDirectory("chargecue-demo") else null
    val instanceDir = demoDir ?: FileStateStore.defaultDirectory()
    val instance = SingleInstance.acquire(instanceDir)
    if (instance == null) {
        val signaled = SingleInstance.signalRunning(instanceDir)
        println("ChargeCue가 이미 실행 중입니다. 기존 인스턴스에 설정 창 열기를 요청했습니다(성공=$signaled). 종료합니다.")
        return
    }
    val store = if (demoDir != null) {
        FileStateStore(demoDir).also {
            it.saveState(io.teipub.chargecue.monitor.PersistedState(knownDevices = DemoBatteryProvider.seedKnownDevices(System.currentTimeMillis())))
        }
    } else {
        FileStateStore()
    }
    val autoStart = AutoStart.create(os)
    val trayAvailable = SystemTray.isSupported()

    application {
        val scope = rememberCoroutineScope()
        val trayState = rememberTrayState()
        val notifier = remember {
            SystemNotifier(
                trayNotify = { title, body ->
                    trayState.sendNotification(Notification(title, body, Notification.Type.None))
                },
                os = os,
                // 알림 클릭(임의 스레드) -> AWT 스레드에서 설정 창 열기. requestShow는 아래에서 정의되므로 참조로 넘긴다.
                onClick = { showHook.get().invoke() },
            ).also { it.start() }
        }
        val monitor = remember {
            BatteryMonitor(
                provider = if (demo) DemoBatteryProvider() else ProviderFactory.create(os),
                store = store,
                onNotification = { if (!demo) notifier.send(it) },
                clock = System::currentTimeMillis,
                onResolved = { if (!demo) notifier.resolve(it) },
            )
        }
        val snapshot by monitor.snapshot.collectAsState()
        val settings by monitor.settings.collectAsState()
        val notificationPermission by notifier.permission.collectAsState()
        // 트레이를 쓸 수 없는 환경(예: AppIndicator 확장이 없는 GNOME)에서는 설정 창을 띄워 둔다.
        var settingsOpen by remember { mutableStateOf(!trayAvailable || System.getenv("CHARGECUE_OPEN_SETTINGS") == "1") }
        var autoStartUi by remember { mutableStateOf(autoStartState(autoStart)) }
        // 설정 창 열기 요청 횟수. 창이 이미 열려 있어도 재요청 시 앞으로 가져오는 키로 쓴다.
        var showRequests by remember { mutableStateOf(0) }
        fun requestShow() {
            settingsOpen = true
            showRequests++
        }
        showHook.set { SwingUtilities.invokeLater { requestShow() } }
        // 깨어난 직후엔 블루투스가 아직 재연결되지 않았을 수 있어 10초 뒤에 수집한다. 이미 예약돼 있으면 합친다.
        val wakeJob = remember { AtomicReference<Job?>(null) }
        scheduleWake = {
            if (wakeJob.get()?.isActive != true) {
                wakeJob.set(scope.launch(Dispatchers.Default) { delay(10_000); monitor.requestPoll() })
            }
        }

        // 검증용 디버그 훅: CHARGECUE_TEST_NOTIFICATION=1이면 시작 5초 후 테스트 알림을 1회 보낸다.
        LaunchedEffect(Unit) {
            if (System.getenv("CHARGECUE_TEST_NOTIFICATION") == "1") {
                kotlinx.coroutines.delay(5000)
                notifier.send(I18n.strings.testNotificationTitle, I18n.strings.debugNotificationBody)
            }
        }

        DisposableEffect(Unit) {
            // 콜백은 임의 스레드에서 오므로 AWT 스레드에서 상태를 바꾼다.
            instance.onShowRequest { SwingUtilities.invokeLater { requestShow() } }
            // macOS: 실행 중인 앱을 Finder/Spotlight로 다시 열면 새 프로세스 대신 reopen 이벤트가 온다.
            val desktop = if (Desktop.isDesktopSupported()) Desktop.getDesktop() else null
            val reopenListener = AppReopenedListener { SwingUtilities.invokeLater { requestShow() } }
            val reopenSupported = desktop?.isSupported(Desktop.Action.APP_EVENT_REOPENED) == true
            if (reopenSupported) desktop.addAppEventListener(reopenListener)
            // 절전 해제: 블루투스 재연결 시간을 두고 즉시 수집한다.
            val sleepListener = object : SystemSleepListener {
                override fun systemAboutToSleep(e: SystemSleepEvent) {}
                override fun systemAwoke(e: SystemSleepEvent) = scheduleWakePoll()
            }
            val sleepSupported = desktop?.isSupported(Desktop.Action.APP_EVENT_SYSTEM_SLEEP) == true
            if (sleepSupported) desktop.addAppEventListener(sleepListener)
            onDispose {
                if (reopenSupported) desktop.removeAppEventListener(reopenListener)
                if (sleepSupported) desktop.removeAppEventListener(sleepListener)
            }
        }

        LaunchedEffect(Unit) {
            withContext(Dispatchers.Default) { monitor.run() }
        }
        // 공통 폴백: 시계 점프로 절전 해제를 감지한다(위의 시스템 절전 이벤트와 중복돼도 한 번만 수집).
        LaunchedEffect(Unit) {
            withContext(Dispatchers.Default) {
                WakeDetector(System::currentTimeMillis, { System.nanoTime() / 1_000_000 }).watch { scheduleWakePoll() }
            }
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
                        Item(if (snapshot.lastPollAt == null) I18n.strings.trayCheckingDevices else I18n.strings.trayNoConnectedDevices, enabled = false, onClick = {})
                    }
                    connected.forEach { device ->
                        Item(DeviceLabels.trayItem(device), onClick = { settingsOpen = true })
                    }
                    Separator()
                    Item(I18n.strings.trayRefreshNow, onClick = ::refresh)
                    Item(I18n.strings.traySettings, onClick = { settingsOpen = true })
                    Separator()
                    Item(I18n.strings.trayQuit, onClick = { instance.close(); exitApplication() })
                },
            )
        }

        // 설정 창 아이콘(Windows/Linux 작업표시줄용). 리소스에서 한 번만 읽는다.
        val appIcon = remember {
            Thread.currentThread().contextClassLoader.getResourceAsStream("icon.png")
                ?.use { BitmapPainter(Image.makeFromEncoded(it.readBytes()).toComposeImageBitmap()) }
        }

        if (settingsOpen) {
            val windowState = rememberWindowState(width = SETTINGS_WIDTH, height = 560.dp)
            // 내용 높이가 처음 측정되기 전에는 창을 숨겨, 임시 크기로 깜빡이지 않게 한다.
            var sized by remember { mutableStateOf(false) }
            val closeSettings = { if (trayAvailable) settingsOpen = false else { instance.close(); exitApplication() } }
            Window(
                onCloseRequest = closeSettings,
                // 메뉴 막대가 없는 앱이라 ⌘W(그 외 OS는 Ctrl+W)와 Esc를 직접 처리한다.
                onPreviewKeyEvent = { e ->
                    val closeKey = e.key == Key.Escape ||
                        (e.key == Key.W && (if (os == HostOs.MAC) e.isMetaPressed else e.isCtrlPressed))
                    if (e.type == KeyEventType.KeyDown && closeKey) { closeSettings(); true } else false
                },
                title = I18n.strings.windowTitle,
                icon = appIcon,
                state = windowState,
                resizable = false,
                visible = sized,
            ) {
                var contentHeight by remember { mutableStateOf<androidx.compose.ui.unit.Dp?>(null) }
                // sized를 키에 넣어, 창이 보인 뒤(피어 생성 후) 실제 insets로 한 번 더 보정한다.
                LaunchedEffect(contentHeight, sized) {
                    val h = contentHeight ?: return@LaunchedEffect
                    // 창 장식(제목 표시줄 등) 높이. macOS는 fullWindowContent라 내용이 창 전체를 쓰므로 0.
                    // 그 외 OS는 window.insets(보이기 전에는 0일 수 있어 sized 이후 재계산).
                    val decoration = if (os == HostOs.MAC) 0 else window.insets.top + window.insets.bottom
                    val maxH = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds.height - 40
                    val target = (h.value.toInt() + decoration).coerceIn(200, maxH)
                    windowState.size = androidx.compose.ui.unit.DpSize(SETTINGS_WIDTH, target.dp)
                    sized = true
                }
                LaunchedEffect(Unit) {
                    if (os == HostOs.MAC) {
                        // 내용을 제목 표시줄 아래까지 그리고 제목 표시줄을 투명하게 해서 창 배경과 하나로 보이게 한다.
                        window.rootPane.putClientProperty("apple.awt.fullWindowContent", true)
                        window.rootPane.putClientProperty("apple.awt.transparentTitleBar", true)
                    }
                    bringToFront(window)
                }
                LaunchedEffect(showRequests) {
                    if (showRequests > 0) bringToFront(window)
                    // 창이 열릴 때마다 알림 권한을 다시 읽는다.
                    notifier.refreshPermission()
                }
                // 시스템 설정에서 권한을 바꾸고 돌아온 경우를 반영한다.
                DisposableEffect(window) {
                    val focusListener = object : java.awt.event.WindowAdapter() {
                        override fun windowGainedFocus(e: java.awt.event.WindowEvent) = notifier.refreshPermission()
                    }
                    window.addWindowFocusListener(focusListener)
                    onDispose { window.removeWindowFocusListener(focusListener) }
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
                                autoStartState(autoStart).copy(message = I18n.strings.autoStartChangeFailed(e.message ?: ""))
                            }
                        },
                        onRefresh = ::refresh,
                        onTestNotification = { notifier.send(I18n.strings.testNotificationTitle, I18n.strings.testNotificationBody) },
                        topInset = if (os == HostOs.MAC) 28.dp else 0.dp,
                        onContentHeightChange = { contentHeight = it },
                        notificationsDenied = notificationPermission == NotificationPermission.DENIED,
                        onOpenNotificationSettings = { scope.launch(Dispatchers.IO) { NotificationSettingsLauncher.open() } },
                    )
                }
            }
        }
    }
}

/**
 * 창을 앞으로 가져온다. 메뉴바 전용 앱(LSUIElement)은 앱 자체가 활성화되지 않으면
 * `toFront()`만으로는 창이 비활성(회색 신호등) 상태로 남으므로 앱 활성화도 요청한다.
 */
private fun bringToFront(window: java.awt.Window) {
    if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.APP_REQUEST_FOREGROUND)) {
        Desktop.getDesktop().requestForeground(true)
    }
    window.toFront()
    window.requestFocus()
}

private fun autoStartState(autoStart: AutoStart) = AutoStartUi(
    supported = autoStart.isSupported,
    enabled = autoStart.isSupported && autoStart.isEnabled(),
    message = if (autoStart.isSupported) null else I18n.strings.autoStartInstalledOnly,
)

private val SETTINGS_WIDTH = 400.dp
