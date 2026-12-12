package io.teipub.chargecue.i18n

/** 사용자에게 보이는 모든 문구. 언어별로 [KoStrings], [EnStrings]가 구현한다. */
interface Strings {
    // 기기 라벨
    val levelUnsupported: String
    fun caseLevel(level: Int): String
    fun statusConnected(levels: String): String
    fun statusDisconnected(last: String, ago: String): String
    val noLevelInfo: String
    fun lastLevels(levels: String): String
    val agoJustNow: String
    fun agoMinutes(n: Long): String
    fun agoHours(n: Long): String
    fun agoDays(n: Long): String

    // 알림
    fun lowTitle(device: String, targetLabel: String, threshold: Int): String
    fun highTitle(device: String, targetLabel: String, threshold: Int): String
    val targetLeft: String
    val targetRight: String
    val targetCase: String
    fun currentLevel(level: Int): String
    val testNotificationTitle: String
    val testNotificationBody: String
    val debugNotificationBody: String

    // 트레이
    val trayCollectFailedSuffix: String
    val trayCheckingDevices: String
    val trayNoConnectedDevices: String
    val trayRefreshNow: String
    val traySettings: String
    val trayQuit: String

    // 설정 창
    val windowTitle: String
    val notificationsDisabledWarning: String
    val openSystemSettings: String
    val sectionDevices: String
    val refreshNow: String
    fun collectFailed(error: String): String
    val checkingDevices: String
    val noDevices: String
    val sectionDefaults: String
    val defaultsHint: String
    val lowBatteryAlert: String
    val chargeCompleteAlert: String
    val orBelow: String
    val orAbove: String
    val hysteresis: String
    val cooldownMinutes: String
    val repeatMinutes: String
    val pollIntervalSeconds: String
    val sectionGeneral: String
    val launchAtLogin: String
    val sendTestNotification: String
    val deviceDetails: String
    val advanced: String
    val followDefaults: String
    val budsModeLabel: String
    val budsModeMin: String
    val budsModeEach: String
    val includeCaseAlert: String
    fun autoStartChangeFailed(error: String): String
    val autoStartInstalledOnly: String
    fun autoStartRegisterFailed(code: Int): String
    fun commandNotRunnable(command: String, detail: String): String
    fun commandTimedOut(timeout: String, command: String): String
    fun commandExitCode(code: Int, command: String, stderr: String): String
    fun allSourcesFailed(detail: String): String
    val windowsScriptMissing: String
}

/** 기본 언어는 한국어. 시작 시 [forLanguage]로 결정해 설정한다. */
object I18n {
    var strings: Strings = KoStrings

    /** `"ko"`로 시작하면 한국어, 그 외(null 포함)는 영어. */
    fun forLanguage(lang: String?): Strings =
        if (lang != null && lang.trim().lowercase().startsWith("ko")) KoStrings else EnStrings
}

object KoStrings : Strings {
    override val levelUnsupported = "잔량 미지원"
    override fun caseLevel(level: Int) = "케이스 $level%"
    override fun statusConnected(levels: String) = "연결됨 · $levels"
    override fun statusDisconnected(last: String, ago: String) = "연결 끊김 · $last ($ago)"
    override val noLevelInfo = "잔량 정보 없음"
    override fun lastLevels(levels: String) = "마지막 $levels"
    override val agoJustNow = "방금 전"
    override fun agoMinutes(n: Long) = "${n}분 전"
    override fun agoHours(n: Long) = "${n}시간 전"
    override fun agoDays(n: Long) = "${n}일 전"

    override fun lowTitle(device: String, targetLabel: String, threshold: Int) = "$device$targetLabel $threshold% 이하"
    override fun highTitle(device: String, targetLabel: String, threshold: Int) = "$device$targetLabel $threshold% 이상"
    override val targetLeft = " (왼쪽)"
    override val targetRight = " (오른쪽)"
    override val targetCase = " (케이스)"
    override fun currentLevel(level: Int) = "현재 $level%"
    override val testNotificationTitle = "ChargeCue 테스트 알림"
    override val testNotificationBody = "알림이 이렇게 표시됩니다."
    override val debugNotificationBody = "디버그 훅에서 보낸 알림입니다."

    override val trayCollectFailedSuffix = " (수집 실패)"
    override val trayCheckingDevices = "기기 확인 중…"
    override val trayNoConnectedDevices = "연결된 기기 없음"
    override val trayRefreshNow = "지금 새로고침"
    override val traySettings = "설정…"
    override val trayQuit = "종료"

    override val windowTitle = "ChargeCue 설정"
    override val notificationsDisabledWarning = "알림 권한이 꺼져 있어 ChargeCue 이름으로 알림을 보낼 수 없습니다."
    override val openSystemSettings = "시스템 설정 열기"
    override val sectionDevices = "기기"
    override val refreshNow = "지금 새로고침"
    override fun collectFailed(error: String) = "수집 실패: $error"
    override val checkingDevices = "기기를 확인하는 중…"
    override val noDevices = "배터리를 확인할 수 있는 블루투스 기기가 없습니다."
    override val sectionDefaults = "알림 기본값"
    override val defaultsHint = "기기별로 따로 정하지 않은 기기에 적용됩니다."
    override val lowBatteryAlert = "배터리 낮음 알림"
    override val chargeCompleteAlert = "충전 완료 알림"
    override val orBelow = "이하"
    override val orAbove = "이상"
    override val hysteresis = "재알림 여유폭 (히스테리시스)"
    override val cooldownMinutes = "같은 알림 사이 최소 간격 (분)"
    override val repeatMinutes = "낮음 상태 반복 알림 (분, 0=끔)"
    override val pollIntervalSeconds = "확인 주기 (초)"
    override val sectionGeneral = "일반"
    override val launchAtLogin = "로그인 시 자동 실행"
    override val sendTestNotification = "테스트 알림 보내기"
    override val deviceDetails = "세부 설정"
    override val advanced = "고급"
    override val followDefaults = "알림 기본값 따르기"
    override val budsModeLabel = "이어버드 적용 방식"
    override val budsModeMin = "L/R 중 낮은 쪽"
    override val budsModeEach = "L, R 각각"
    override val includeCaseAlert = "케이스 잔량도 알림"
    override fun autoStartChangeFailed(error: String) = "변경 실패: $error"
    override val autoStartInstalledOnly = "설치된 앱에서만 설정할 수 있습니다 (개발 실행 중)."
    override fun autoStartRegisterFailed(code: Int) = "자동 실행 등록 실패 (reg 종료 코드 $code)"
    override fun commandNotRunnable(command: String, detail: String) = "실행 불가: $command ($detail)"
    override fun commandTimedOut(timeout: String, command: String) = "시간 초과($timeout): $command"
    override fun commandExitCode(code: Int, command: String, stderr: String) = "종료 코드 $code: $command $stderr"
    override fun allSourcesFailed(detail: String) = "모든 소스 실패 — $detail"
    override val windowsScriptMissing = "windows-battery.ps1 리소스가 없습니다"
}

object EnStrings : Strings {
    override val levelUnsupported = "Level unavailable"
    override fun caseLevel(level: Int) = "Case $level%"
    override fun statusConnected(levels: String) = "Connected · $levels"
    override fun statusDisconnected(last: String, ago: String) = "Disconnected · $last ($ago)"
    override val noLevelInfo = "No level info"
    override fun lastLevels(levels: String) = "Last $levels"
    override val agoJustNow = "Just now"
    override fun agoMinutes(n: Long) = "$n min ago"
    override fun agoHours(n: Long) = if (n == 1L) "1 hr ago" else "$n hr ago"
    override fun agoDays(n: Long) = if (n == 1L) "1 day ago" else "$n days ago"

    override fun lowTitle(device: String, targetLabel: String, threshold: Int) = "$device$targetLabel at $threshold% or below"
    override fun highTitle(device: String, targetLabel: String, threshold: Int) = "$device$targetLabel at $threshold% or above"
    override val targetLeft = " (Left)"
    override val targetRight = " (Right)"
    override val targetCase = " (Case)"
    override fun currentLevel(level: Int) = "Now $level%"
    override val testNotificationTitle = "ChargeCue test notification"
    override val testNotificationBody = "This is how notifications will look."
    override val debugNotificationBody = "Notification sent from the debug hook."

    override val trayCollectFailedSuffix = " (check failed)"
    override val trayCheckingDevices = "Checking devices…"
    override val trayNoConnectedDevices = "No connected devices"
    override val trayRefreshNow = "Refresh now"
    override val traySettings = "Settings…"
    override val trayQuit = "Quit"

    override val windowTitle = "ChargeCue Settings"
    override val notificationsDisabledWarning = "Notifications are turned off, so ChargeCue can't show alerts under its own name."
    override val openSystemSettings = "Open System Settings"
    override val sectionDevices = "Devices"
    override val refreshNow = "Refresh now"
    override fun collectFailed(error: String) = "Check failed: $error"
    override val checkingDevices = "Checking devices…"
    override val noDevices = "No Bluetooth devices with battery info."
    override val sectionDefaults = "Alert defaults"
    override val defaultsHint = "Applies to devices without their own settings."
    override val lowBatteryAlert = "Low battery alert"
    override val chargeCompleteAlert = "Charge complete alert"
    override val orBelow = "or below"
    override val orAbove = "or above"
    override val hysteresis = "Re-alert margin (hysteresis)"
    override val cooldownMinutes = "Minimum interval between alerts (min)"
    override val repeatMinutes = "Repeat while low (min, 0 = off)"
    override val pollIntervalSeconds = "Check interval (sec)"
    override val sectionGeneral = "General"
    override val launchAtLogin = "Launch at login"
    override val sendTestNotification = "Send test notification"
    override val deviceDetails = "Details"
    override val advanced = "Advanced"
    override val followDefaults = "Use alert defaults"
    override val budsModeLabel = "Earbuds mode"
    override val budsModeMin = "Lower of L/R"
    override val budsModeEach = "L and R separately"
    override val includeCaseAlert = "Also alert for case battery"
    override fun autoStartChangeFailed(error: String) = "Couldn't change: $error"
    override val autoStartInstalledOnly = "Only available in the installed app (running in dev mode)."
    override fun autoStartRegisterFailed(code: Int) = "Couldn't register launch at login (reg exit code $code)"
    override fun commandNotRunnable(command: String, detail: String) = "Can't run: $command ($detail)"
    override fun commandTimedOut(timeout: String, command: String) = "Timed out ($timeout): $command"
    override fun commandExitCode(code: Int, command: String, stderr: String) = "Exit code $code: $command $stderr"
    override fun allSourcesFailed(detail: String) = "All sources failed — $detail"
    override val windowsScriptMissing = "windows-battery.ps1 resource is missing"
}
