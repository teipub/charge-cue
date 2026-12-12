package io.teipub.chargecue.monitor

import kotlinx.coroutines.delay

/**
 * 절전 해제 감지(시계 점프 방식). 벽시계는 절전 중에도 흐르지만 macOS/Linux의 단조 시계는 멈추므로,
 * 두 시계의 경과 시간 차이가 [thresholdMillis]를 넘으면 그 사이에 절전했다가 깨어난 것으로 본다.
 * 시계는 주입할 수 있다(밀리초 단위).
 */
class WakeDetector(
    private val wallClock: () -> Long,
    private val monotonic: () -> Long,
    private val thresholdMillis: Long = 30_000,
) {
    private var lastWall = wallClock()
    private var lastMono = monotonic()

    /** 주기적으로 호출한다. 직전 호출 이후 절전이 있었다고 판단하면 true. */
    fun tick(): Boolean {
        val wall = wallClock()
        val mono = monotonic()
        val skew = (wall - lastWall) - (mono - lastMono)
        lastWall = wall
        lastMono = mono
        return skew > thresholdMillis
    }

    /** 취소될 때까지 [intervalMillis]마다 [tick]하고, 깨어남이 감지되면 [onWake]를 부른다. */
    suspend fun watch(intervalMillis: Long = 15_000, onWake: () -> Unit) {
        while (true) {
            delay(intervalMillis)
            if (tick()) onWake()
        }
    }
}
