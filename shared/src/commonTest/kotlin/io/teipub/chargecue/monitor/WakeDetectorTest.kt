package io.teipub.chargecue.monitor

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class WakeDetectorTest {
    private var wall = 1_000_000L
    private var mono = 5_000L
    private val detector = WakeDetector({ wall }, { mono })

    private fun elapse(wallMs: Long, monoMs: Long = wallMs) { wall += wallMs; mono += monoMs }

    @Test
    fun normalTicksAreNotWake() {
        repeat(5) { elapse(15_000); assertFalse(detector.tick()) }
    }

    @Test
    fun smallJitterIsNotWake() {
        elapse(wallMs = 15_000 + 20_000, monoMs = 15_000)
        assertFalse(detector.tick())
    }

    @Test
    fun wallClockJumpWithoutMonotonicIsWake() {
        elapse(wallMs = 3_600_000, monoMs = 15_000) // 1시간 절전
        assertTrue(detector.tick())
        elapse(15_000)
        assertFalse(detector.tick()) // 기준이 갱신돼 한 번만 감지
    }

    @Test
    fun watchCallsOnWakeAfterSleep() = runTest {
        var wakes = 0
        val job = launch { detector.watch(15_000) { wakes++ } }
        // 가상 시간 15초마다 두 시계를 함께 진행시키되, 두 번째 틱 전에 절전을 흉내 낸다.
        advanceTimeBy(15_000); wall += 15_000; mono += 15_000; runCurrent()
        assertEquals(0, wakes)
        wall += 600_000 // 절전: 벽시계만 진행
        advanceTimeBy(15_000); wall += 15_000; mono += 15_000; runCurrent()
        assertEquals(1, wakes)
        job.cancel()
    }
}
