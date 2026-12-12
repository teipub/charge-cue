package io.teipub.chargecue.probe

import io.teipub.chargecue.model.BatteryComponent
import io.teipub.chargecue.model.BluetoothDeviceBattery
import io.teipub.chargecue.model.DeviceMerger
import io.teipub.chargecue.provider.ProviderFactory
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.system.exitProcess
import kotlin.time.measureTimedValue

/**
 * M1 수집 PoC. 현재 OS의 Provider를 한 번 실행해 소스별 결과와 병합 결과를 출력한다.
 *
 * 옵션:
 *   --dump <dir>  소스별 원본 출력을 파일로 저장 (fixture 수집용, 커밋 전 익명화할 것)
 *   --watch       알림 엔진까지 붙여 주기적으로 수집하고 알림을 콘솔에 출력 (Ctrl+C로 종료).
 *                 설정·상태는 build/probe-state에 저장한다. 주기는 그 디렉터리의 settings.json으로 바꾼다.
 */
fun main(args: Array<String>) = runBlocking {
    val dumpDir = args.indexOf("--dump").takeIf { it >= 0 }?.let { args.getOrNull(it + 1) }?.let(::File)
    val os = ProviderFactory.currentOs()
    val provider = ProviderFactory.create(os)
    println("OS: ${System.getProperty("os.name")} ${System.getProperty("os.version")} ($os)")
    if (provider.sources.isEmpty()) {
        println("지원하지 않는 OS입니다.")
        exitProcess(1)
    }
    if ("--watch" in args) {
        watch(provider)
        return@runBlocking
    }

    val (outcomes, elapsed) = measureTimedValue { provider.fetchDetailed() }
    println("수집 시간(병렬): $elapsed\n")

    for (outcome in outcomes) {
        val name = outcome.source.name
        outcome.result.fold(
            onSuccess = { println("[$name] 성공 — ${it.size}개 기기"); it.forEach { d -> println("  " + format(d)) } },
            onFailure = { println("[$name] 실패 — ${it.message}") },
        )
        if (dumpDir != null && outcome.raw != null) {
            dumpDir.mkdirs()
            val file = File(dumpDir, "$name.${extension(name)}")
            file.writeText(outcome.raw)
            println("  원본 저장: ${file.absolutePath}")
        }
        println()
    }

    val merged = DeviceMerger.merge(outcomes.mapNotNull { it.result.getOrNull() })
    println("=== 병합 결과 (${merged.size}개) ===")
    merged.sortedWith(compareByDescending<BluetoothDeviceBattery> { it.isConnected }.thenBy { it.name })
        .forEach { println(format(it)) }
}

private suspend fun watch(provider: io.teipub.chargecue.model.BluetoothBatteryProvider) {
    val dir = java.nio.file.Paths.get("build", "probe-state").toAbsolutePath()
    val monitor = io.teipub.chargecue.monitor.BatteryMonitor(
        provider = provider,
        store = io.teipub.chargecue.platform.FileStateStore(dir),
        onNotification = { println(">>> 알림: ${it.title} — ${it.body}") },
        clock = System::currentTimeMillis,
    )
    val s = monitor.currentSettings
    println("상태 디렉터리: $dir")
    println("주기 ${s.pollIntervalSeconds}초, Low ${s.defaults.lowThreshold}% 이하, High ${s.defaults.highThreshold}% 이상\n")
    coroutineScope {
        launch {
            monitor.snapshot.collect { snap ->
                if (snap.lastPollAt == null) return@collect
                val time = java.time.LocalTime.now().withNano(0)
                snap.lastError?.let { println("[$time] 수집 실패: $it") }
                snap.devices.forEach { d ->
                    println("[$time] ${if (d.isConnected) "연결됨  " else "연결끊김"}  ${d.name.ifBlank { d.id }} — " +
                        d.readings.joinToString(" · ") { "${it.component} ${it.level}%" }.ifEmpty { "잔량 미지원" })
                }
            }
        }
        monitor.run()
    }
}

private fun format(d: BluetoothDeviceBattery): String {
    val state = if (d.isConnected) "연결됨  " else "연결끊김"
    val battery = if (d.readings.isEmpty()) "잔량 미지원" else d.readings.joinToString(" · ") {
        val label = when (it.component) {
            BatteryComponent.MAIN -> ""
            BatteryComponent.LEFT -> "L "
            BatteryComponent.RIGHT -> "R "
            BatteryComponent.CASE -> "케이스 "
        }
        "$label${it.level}%"
    }
    return "$state  ${d.id}  ${d.name.ifBlank { "(이름 없음)" }} — $battery  [${d.source}]"
}

private fun extension(source: String) = when (source) {
    "ioreg" -> "plist"
    "upower" -> "txt"
    else -> "json"
}
