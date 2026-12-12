package io.teipub.chargecue.probe

import io.teipub.chargecue.model.BatteryComponent
import io.teipub.chargecue.model.BluetoothDeviceBattery
import io.teipub.chargecue.model.DeviceMerger
import io.teipub.chargecue.provider.ProviderFactory
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.system.exitProcess
import kotlin.time.measureTimedValue

/**
 * M1 수집 PoC. 현재 OS의 Provider를 한 번 실행해 소스별 결과와 병합 결과를 출력한다.
 *
 * 옵션:
 *   --dump <dir>  소스별 원본 출력을 파일로 저장 (fixture 수집용, 커밋 전 익명화할 것)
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
