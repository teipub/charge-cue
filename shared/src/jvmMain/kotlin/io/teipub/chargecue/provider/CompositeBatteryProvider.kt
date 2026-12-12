package io.teipub.chargecue.provider

import io.teipub.chargecue.i18n.I18n
import io.teipub.chargecue.model.BluetoothBatteryProvider
import io.teipub.chargecue.model.BluetoothDeviceBattery
import io.teipub.chargecue.model.DeviceMerger
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration

/**
 * 여러 [CommandSource]를 동시에 실행하고 결과를 병합한다. 앞에 있는 소스가 우선한다.
 * 일부 소스가 실패해도 나머지 결과를 돌려주고, 모두 실패했을 때만 실패로 처리한다.
 */
class CompositeBatteryProvider(
    val sources: List<CommandSource>,
    private val timeout: Duration = CommandRunner.DEFAULT_TIMEOUT,
) : BluetoothBatteryProvider {

    class SourceOutcome(val source: CommandSource, val raw: String?, val result: Result<List<BluetoothDeviceBattery>>)

    override suspend fun fetch(): Result<List<BluetoothDeviceBattery>> {
        val outcomes = fetchDetailed()
        val successes = outcomes.mapNotNull { it.result.getOrNull() }
        if (successes.isEmpty()) {
            val message = outcomes.joinToString("; ") { "${it.source.name}: ${it.result.exceptionOrNull()?.message}" }
            return Result.failure(CommandException(I18n.strings.allSourcesFailed(message)))
        }
        return Result.success(DeviceMerger.merge(successes))
    }

    /** 소스별 원본 출력과 파싱 결과. probe와 디버깅용. */
    suspend fun fetchDetailed(): List<SourceOutcome> = coroutineScope {
        sources.map { source ->
            async {
                var raw: String? = null
                val result = try {
                    raw = CommandRunner.run(source.command, timeout)
                    Result.success(source.parse(raw))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Result.failure(e)
                }
                SourceOutcome(source, raw, result)
            }
        }.awaitAll()
    }
}
