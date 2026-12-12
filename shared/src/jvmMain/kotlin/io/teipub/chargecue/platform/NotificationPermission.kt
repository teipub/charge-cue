package io.teipub.chargecue.platform

import java.util.concurrent.TimeUnit
import java.util.logging.Level
import java.util.logging.Logger

/** macOS 네이티브 알림 권한 상태. */
enum class NotificationPermission {
    /** 네이티브 알림을 쓰지 않음(macOS가 아니거나 번들 앱이 아님). */
    NOT_APPLICABLE,

    /** 아직 확인 전이거나 사용자가 결정하기 전. */
    UNKNOWN,
    GRANTED,
    DENIED,
}

/** macOS 시스템 설정의 알림 화면을 연다. */
object NotificationSettingsLauncher {
    private const val BUNDLE_ID = "io.teipub.chargecue"
    const val APP_URL = "x-apple.systempreferences:com.apple.Notifications-Settings.extension?id=$BUNDLE_ID"
    const val GENERAL_URL = "x-apple.systempreferences:com.apple.Notifications-Settings.extension"

    private val log = Logger.getLogger(NotificationSettingsLauncher::class.java.name)

    /** 앱 전용 화면을 먼저 시도하고 실패하면 알림 설정 첫 화면을 연다. [exec]는 성공 여부를 돌려준다. */
    fun open(exec: (List<String>) -> Boolean = ::run) {
        if (!exec(listOf("open", APP_URL))) {
            val _ = exec(listOf("open", GENERAL_URL))
        }
    }

    private fun run(command: List<String>): Boolean = try {
        val p = ProcessBuilder(command).redirectErrorStream(true).start()
        val _ = p.inputStream.readBytes()
        p.waitFor(5, TimeUnit.SECONDS) && p.exitValue() == 0
    } catch (e: Exception) {
        log.log(Level.FINE, "시스템 설정 열기 실패", e)
        false
    }
}
