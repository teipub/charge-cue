package io.teipub.chargecue.provider

import io.teipub.chargecue.i18n.I18n
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class CommandException(message: String, cause: Throwable? = null) : IOException(message, cause)

/** 외부 명령을 실행하고 표준출력을 UTF-8 문자열로 돌려준다. */
object CommandRunner {
    val DEFAULT_TIMEOUT: Duration = 10.seconds

    suspend fun run(command: List<String>, timeout: Duration = DEFAULT_TIMEOUT): String = withContext(Dispatchers.IO) {
        val process = try {
            ProcessBuilder(command).redirectInput(ProcessBuilder.Redirect.from(nullDevice())).start()
        } catch (e: IOException) {
            throw CommandException(I18n.strings.commandNotRunnable(command.first(), e.message ?: ""), e)
        }
        try {
            coroutineScope {
                // 버퍼가 차서 멈추지 않도록 stdout/stderr를 동시에 읽는다.
                val stdout = async { process.inputStream.readBytes().toString(Charsets.UTF_8) }
                val stderr = async { process.errorStream.readBytes().toString(Charsets.UTF_8) }
                if (!process.waitFor(timeout.inWholeMilliseconds, TimeUnit.MILLISECONDS)) {
                    process.destroyForcibly()
                    throw CommandException(I18n.strings.commandTimedOut(timeout.toString(), command.first()))
                }
                val out = stdout.await()
                val err = stderr.await()
                if (process.exitValue() != 0) {
                    throw CommandException(I18n.strings.commandExitCode(process.exitValue(), command.first(), err.trim().take(500)))
                }
                out
            }
        } finally {
            if (process.isAlive) process.destroyForcibly()
        }
    }

    private fun nullDevice() =
        java.io.File(if (System.getProperty("os.name").startsWith("Windows")) "NUL" else "/dev/null")
}
