package io.teipub.chargecue.platform

import io.teipub.chargecue.provider.HostOs
import io.teipub.chargecue.provider.ProviderFactory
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
    /** 권한 요청 결과(true=허용). 최초 접근 때 한 번만 요청하며, 응답 전 알림은 응답 후에 처리된다. */
    private val authorization: CompletableFuture<Boolean> by lazy { requestAuthorization() }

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
        if (!available) return
        try {
            macBackend.registerDelegate(onClick)
        } catch (e: Throwable) {
            log.log(Level.WARNING, "알림 delegate 등록 실패", e)
        }
        authorization.whenComplete { _, _ ->
            try { macBackend.describeSettings { log.info("알림 설정 상태: $it") } } catch (e: Throwable) { log.log(Level.FINE, "설정 조회 실패", e) }
        }
    }

    private fun requestAuthorization(): CompletableFuture<Boolean> {
        val future = CompletableFuture<Boolean>()
        try {
            macBackend.requestAuthorization { granted, error ->
                log.info("알림 권한 결과 granted=$granted error=$error")
                future.complete(granted)
            }
        } catch (e: Throwable) {
            log.log(Level.WARNING, "알림 권한 요청 실패", e)
            future.complete(false)
        }
        return future
    }

    private fun sendNative(title: String, body: String) {
        authorization.whenComplete { granted, _ ->
            if (granted != true) return@whenComplete fallbackMac(title, body)
            try {
                macBackend.add(UUID.randomUUID().toString(), title, body) { error ->
                    log.info("네이티브 알림 발송 결과 error=$error")
                    if (error != null) fallbackMac(title, body)
                }
            } catch (e: Throwable) {
                log.log(Level.WARNING, "네이티브 알림 발송 실패", e)
                fallbackMac(title, body)
            }
        }
    }

    private fun fallbackMac(title: String, body: String) {
        if (!exec(macCommand(title, body))) trayNotify(title, body)
    }

    fun send(title: String, body: String) {
        if (nativeAvailable()) return sendNative(title, body)
        val delivered = when (os) {
            HostOs.MAC -> exec(macCommand(title, body))
            HostOs.LINUX -> exec(listOf("notify-send", "--app-name=ChargeCue", "--icon=battery-caution", title, body))
            HostOs.WINDOWS, HostOs.UNKNOWN -> false
        }
        if (!delivered) trayNotify(title, body)
    }

    companion object {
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
            p.inputStream.readBytes()
            p.waitFor(5, TimeUnit.SECONDS) && p.exitValue() == 0
        } catch (e: Exception) {
            log.log(Level.FINE, "알림 명령 실패: ${command.first()}", e)
            false
        }
    }
}
