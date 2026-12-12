package io.teipub.chargecue.platform

import io.teipub.chargecue.alert.AlertKey
import io.teipub.chargecue.alert.AlertNotification
import io.teipub.chargecue.provider.HostOs
import io.teipub.chargecue.provider.ProviderFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.logging.Level
import java.util.logging.Logger

/**
 * OS 알림 (PRD §8).
 * - macOS: 패키징된 앱이면 네이티브 알림(UNUserNotificationCenter, 앱 이름·아이콘으로 표시). 권한 거부·오류·
 *   개발 실행(번들 아님)이면 `osascript`의 `display notification`으로 폴백. AWT 트레이 알림은 최신 macOS에서 표시되지 않는 경우가 있다.
 * - Linux: `notify-send` (libnotify). 없으면 트레이 알림.
 * - Windows: 트레이 알림 (AWT TrayIcon → 토스트).
 *
 * [trayNotify]는 Compose `TrayState.sendNotification` 호출이다. [onClick]은 네이티브 알림 클릭 시(임의 스레드) 호출된다.
 */
class SystemNotifier(
    private val trayNotify: (title: String, body: String) -> Unit,
    private val os: HostOs = ProviderFactory.currentOs(),
    private val exec: (List<String>) -> Boolean = ::runQuietly,
    private val macBackend: MacNotificationBackend = NucleusMacNotificationBackend,
    private val onClick: () -> Unit = {},
) {
    /** 최초 권한 요청의 완료 신호(결과는 [permission]에 반영). 요청은 최초 접근 때 한 번만 하며, 응답 전 알림은 응답 후에 처리된다. */
    private val authorization: CompletableFuture<Boolean> by lazy { requestAuthorization() }

    private val _permission = MutableStateFlow(if (os == HostOs.MAC) NotificationPermission.UNKNOWN else NotificationPermission.NOT_APPLICABLE)

    /** macOS 네이티브 알림 권한 상태. 네이티브를 쓸 수 없으면 [NotificationPermission.NOT_APPLICABLE]. */
    val permission: StateFlow<NotificationPermission> = _permission.asStateFlow()

    private fun nativeAvailable(): Boolean = os == HostOs.MAC && try {
        macBackend.isAvailable
    } catch (e: Throwable) {
        log.log(Level.WARNING, "네이티브 알림 확인 실패", e)
        false
    }

    /** 앱 시작 시 호출: delegate를 등록하고 권한을 미리 요청해 첫 알림 때 팝업이 늦게 뜨지 않게 한다. */
    fun start() {
        val available = nativeAvailable()
        log.info("네이티브 알림 isAvailable=$available")
        if (!available) {
            _permission.value = NotificationPermission.NOT_APPLICABLE
            return
        }
        try {
            macBackend.registerDelegate(onClick)
        } catch (e: Throwable) {
            log.log(Level.WARNING, "알림 delegate 등록 실패", e)
        }
        authorization.whenComplete { _, _ -> refreshPermission() }
    }

    /** 시스템 설정에서 바뀐 권한을 다시 읽는다. 설정 창을 열 때 등에 호출한다. */
    fun refreshPermission() {
        if (!nativeAvailable()) return
        try {
            macBackend.queryPermission { status ->
                log.info("알림 권한 상태: $status")
                // 최초 권한 요청이 아직 진행 중이면 그 결과가 오기 전의 미결정 상태로 덮어쓰지 않는다.
                if (status != NotificationPermission.UNKNOWN || _permission.value == NotificationPermission.UNKNOWN) _permission.value = status
            }
        } catch (e: Throwable) {
            log.log(Level.FINE, "권한 상태 조회 실패", e)
        }
    }

    private fun requestAuthorization(): CompletableFuture<Boolean> {
        val future = CompletableFuture<Boolean>()
        try {
            macBackend.requestAuthorization { granted, error ->
                log.info("알림 권한 결과 granted=$granted error=$error")
                _permission.value = if (granted) NotificationPermission.GRANTED else NotificationPermission.DENIED
                future.complete(granted)
            }
        } catch (e: Throwable) {
            log.log(Level.WARNING, "알림 권한 요청 실패", e)
            _permission.value = NotificationPermission.NOT_APPLICABLE
            future.complete(false)
        }
        return future
    }

    private fun sendNative(title: String, body: String, identifier: String) {
        when (_permission.value) {
            NotificationPermission.GRANTED -> addNative(title, body, identifier)
            NotificationPermission.DENIED -> fallbackMac(title, body)
            // 권한 요청 결과를 기다린 뒤 결정한다.
            else -> authorization.whenComplete { _, _ ->
                if (_permission.value == NotificationPermission.GRANTED) addNative(title, body, identifier) else fallbackMac(title, body)
            }
        }
    }

    private fun addNative(title: String, body: String, identifier: String) {
        try {
            macBackend.add(identifier, title, body) { error ->
                log.info("네이티브 알림 발송 결과 error=$error")
                if (error != null) fallbackMac(title, body)
            }
        } catch (e: Throwable) {
            log.log(Level.WARNING, "네이티브 알림 발송 실패", e)
            fallbackMac(title, body)
        }
    }

    private fun fallbackMac(title: String, body: String) {
        if (!exec(macCommand(title, body))) trayNotify(title, body)
    }

    /** 판정 알림 발송. 대상별 고정 identifier를 써서 같은 대상의 재알림이 이전 알림을 대체하게 한다. */
    fun send(notification: AlertNotification) = deliver(notification.title, notification.body, identifier(notification.key))

    /** 테스트 알림 등 임의 알림 발송(고유 identifier). */
    fun send(title: String, body: String) = deliver(title, body, UUID.randomUUID().toString())

    /** 회복된 대상의 지난 알림을 알림 센터에서 지운다. 네이티브 알림일 때만 동작하고 그 외에는 아무것도 하지 않는다. */
    fun resolve(keys: List<AlertKey>) {
        if (keys.isEmpty() || !nativeAvailable()) return
        try {
            macBackend.removeDelivered(keys.map(::identifier))
        } catch (e: Throwable) {
            log.log(Level.FINE, "알림 제거 실패", e)
        }
    }

    private fun deliver(title: String, body: String, identifier: String) {
        if (nativeAvailable()) return sendNative(title, body, identifier)
        val delivered = when (os) {
            HostOs.MAC -> exec(macCommand(title, body))
            HostOs.LINUX -> exec(listOf("notify-send", "--app-name=ChargeCue", "--icon=battery-caution", title, body))
            HostOs.WINDOWS, HostOs.UNKNOWN -> false
        }
        if (!delivered) trayNotify(title, body)
    }

    companion object {
        /** 대상별 고정 알림 identifier. */
        fun identifier(key: AlertKey) = "chargecue/${key.deviceId}/${key.target}/${key.direction}"

        private val log = Logger.getLogger(SystemNotifier::class.java.name)

        /** 제목·본문을 argv로 넘겨 AppleScript 문자열 이스케이프 문제를 피한다. */
        fun macCommand(title: String, body: String) = listOf(
            "osascript",
            "-e", "on run argv",
            "-e", "display notification (item 2 of argv) with title (item 1 of argv)",
            "-e", "end run",
            title, body,
        )

        private fun runQuietly(command: List<String>): Boolean = try {
            val p = ProcessBuilder(command).redirectErrorStream(true).start()
            val _ = p.inputStream.readBytes()
            p.waitFor(5, TimeUnit.SECONDS) && p.exitValue() == 0
        } catch (e: Exception) {
            log.log(Level.FINE, "알림 명령 실패: ${command.first()}", e)
            false
        }
    }
}
