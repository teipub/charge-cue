package io.teipub.chargecue.platform

import io.teipub.chargecue.provider.HostOs
import io.teipub.chargecue.provider.ProviderFactory
import java.util.concurrent.TimeUnit
import java.util.logging.Level
import java.util.logging.Logger

/**
 * OS 알림 (PRD §8).
 * - macOS: `osascript`의 `display notification`. AWT 트레이 알림은 최신 macOS에서 표시되지 않는 경우가 있다.
 * - Linux: `notify-send` (libnotify). 없으면 트레이 알림.
 * - Windows: 트레이 알림 (AWT TrayIcon → 토스트).
 *
 * [trayNotify]는 Compose `TrayState.sendNotification` 호출이다.
 */
class SystemNotifier(
    private val trayNotify: (title: String, body: String) -> Unit,
    private val os: HostOs = ProviderFactory.currentOs(),
    private val exec: (List<String>) -> Boolean = ::runQuietly,
) {
    fun send(title: String, body: String) {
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
