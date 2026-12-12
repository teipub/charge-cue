package io.teipub.chargecue.platform

import dev.nucleusframework.notification.AuthorizationOption
import dev.nucleusframework.notification.AuthorizationStatus
import dev.nucleusframework.notification.NotificationCenter
import dev.nucleusframework.notification.NotificationCenterDelegate
import dev.nucleusframework.notification.NotificationContent
import dev.nucleusframework.notification.NotificationRequest
import dev.nucleusframework.notification.NotificationResponse
import dev.nucleusframework.notification.NotificationSound
import dev.nucleusframework.notification.DeliveredNotification
import dev.nucleusframework.notification.PresentationOption

/**
 * macOS 네이티브 알림(UNUserNotificationCenter) 호출부. 테스트에서 가짜로 바꿀 수 있게 인터페이스로 분리했다.
 * 콜백은 임의 스레드에서 호출될 수 있다.
 */
interface MacNotificationBackend {
    /** 네이티브 라이브러리가 로드됐고 .app 번들 안에서 실행 중인지. */
    val isAvailable: Boolean

    /** 알림 클릭 시 [onClick]을 부르고, 앱이 앞에 있어도 배너를 표시하도록 delegate를 등록한다. */
    fun registerDelegate(onClick: () -> Unit)

    /** 알림 권한(alert, sound)을 요청한다. 이미 결정돼 있으면 즉시 결과가 온다. */
    fun requestAuthorization(callback: (granted: Boolean, error: String?) -> Unit)

    /** 현재 알림 권한 상태를 조회한다. 시스템 설정에서 바뀐 값도 반영된다. */
    fun queryPermission(callback: (NotificationPermission) -> Unit)

    /** 알림 센터에 전달된 알림 중 [identifiers]에 해당하는 것을 지운다. */
    fun removeDelivered(identifiers: List<String>)

    /** 즉시 알림을 추가한다. [callback]의 error가 null이면 성공. */
    fun add(identifier: String, title: String, body: String, callback: (error: String?) -> Unit)
}

/** Nucleus `NotificationCenter` 기반 실제 구현. */
object NucleusMacNotificationBackend : MacNotificationBackend {
    override val isAvailable: Boolean get() = NotificationCenter.isAvailable

    override fun registerDelegate(onClick: () -> Unit) {
        NotificationCenter.setDelegate(object : NotificationCenterDelegate {
            // 앱이 활성 상태여도 배너·알림 센터·사운드를 표시한다.
            override fun willPresent(notification: DeliveredNotification): Set<PresentationOption> =
                setOf(PresentationOption.BANNER, PresentationOption.LIST, PresentationOption.SOUND)

            override fun didReceive(response: NotificationResponse) = onClick()
        })
    }

    override fun requestAuthorization(callback: (granted: Boolean, error: String?) -> Unit) {
        NotificationCenter.requestAuthorization(setOf(AuthorizationOption.ALERT, AuthorizationOption.SOUND), callback)
    }

    override fun queryPermission(callback: (NotificationPermission) -> Unit) {
        NotificationCenter.getNotificationSettings {
            callback(
                when (it.authorizationStatus) {
                    AuthorizationStatus.NOT_DETERMINED -> NotificationPermission.UNKNOWN
                    AuthorizationStatus.DENIED -> NotificationPermission.DENIED
                    AuthorizationStatus.AUTHORIZED, AuthorizationStatus.PROVISIONAL, AuthorizationStatus.EPHEMERAL -> NotificationPermission.GRANTED
                },
            )
        }
    }

    override fun removeDelivered(identifiers: List<String>) {
        NotificationCenter.removeDeliveredNotifications(identifiers)
    }

    override fun add(identifier: String, title: String, body: String, callback: (error: String?) -> Unit) {
        NotificationCenter.add(
            NotificationRequest(identifier, NotificationContent(title = title, body = body, sound = NotificationSound.Default)),
            callback,
        )
    }
}
