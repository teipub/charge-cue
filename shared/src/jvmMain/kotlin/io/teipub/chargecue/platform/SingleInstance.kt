package io.teipub.chargecue.platform

import java.io.Closeable
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.util.concurrent.atomic.AtomicReference

/**
 * 앱 중복 실행 방지.
 *
 * - 첫 인스턴스는 `instance.lock`에 파일 잠금을 잡는다. 잠금은 프로세스가 죽으면 OS가 풀어 주므로 비정상 종료 뒤에도 stale 문제가 없다.
 * - 첫 인스턴스는 루프백 소켓을 열고 포트를 `instance.port`에 적는다. 두 번째 인스턴스는 그 포트로 "SHOW"를 보내고 종료한다.
 * - 보안: 루프백에만 바인드한다. 명령은 SHOW 하나뿐이라 다른 로컬 프로세스가 보내도 설정 창이 열리는 정도다.
 */
object SingleInstance {
    private const val LOCK_FILE = "instance.lock"
    private const val PORT_FILE = "instance.port"
    private const val COMMAND_SHOW = "SHOW"
    private const val IO_TIMEOUT_MS = 2000

    /** 이미 실행 중이면 null. 아니면 잠금을 쥔 [Primary]. */
    fun acquire(dir: Path): Primary? {
        Files.createDirectories(dir)
        val channel = FileChannel.open(dir.resolve(LOCK_FILE), StandardOpenOption.WRITE, StandardOpenOption.CREATE)
        val lock: FileLock? = try {
            channel.tryLock()
        } catch (e: OverlappingFileLockException) {
            null // 같은 JVM 안에서 이미 잡힌 경우
        } catch (e: Exception) {
            channel.close()
            throw e
        }
        if (lock == null) {
            channel.close()
            return null
        }
        return try {
            Primary(dir, channel, lock)
        } catch (e: Exception) {
            val _ = runCatching { lock.release() }
            val _ = runCatching { channel.close() }
            throw e
        }
    }

    /** 실행 중인 인스턴스에 설정 창을 열도록 요청한다. 실패해도 예외를 던지지 않는다. */
    fun signalRunning(dir: Path): Boolean = try {
        val port = Files.readString(dir.resolve(PORT_FILE)).trim().toInt()
        Socket().use { socket ->
            socket.connect(InetSocketAddress(InetAddress.getLoopbackAddress(), port), IO_TIMEOUT_MS)
            socket.soTimeout = IO_TIMEOUT_MS
            socket.getOutputStream().apply {
                write("$COMMAND_SHOW\n".toByteArray(Charsets.UTF_8))
                flush()
            }
        }
        true
    } catch (e: Exception) {
        false
    }

    class Primary internal constructor(
        private val dir: Path,
        private val channel: FileChannel,
        private val lock: FileLock,
    ) : Closeable {
        private val listener = AtomicReference<(() -> Unit)?>(null)
        private val server = ServerSocket(0, 50, InetAddress.getLoopbackAddress())

        @Volatile
        private var closed = false

        init {
            try {
                writePort(server.localPort)
            } catch (e: Exception) {
                server.close()
                throw e
            }
            Thread(::acceptLoop, "chargecue-single-instance").apply { isDaemon = true }.start()
        }

        /** SHOW 요청이 오면 호출된다. 호출 스레드는 임의의 백그라운드 스레드다. */
        fun onShowRequest(listener: () -> Unit) {
            this.listener.set(listener)
        }

        private fun writePort(port: Int) {
            val tmp = dir.resolve("$PORT_FILE.tmp")
            Files.writeString(tmp, port.toString())
            Files.move(tmp, dir.resolve(PORT_FILE), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        }

        private fun acceptLoop() {
            while (!closed) {
                val socket = try {
                    server.accept()
                } catch (e: Exception) {
                    return
                }
                try {
                    socket.use {
                        it.soTimeout = IO_TIMEOUT_MS
                        val line = readLine(it)
                        if (line == COMMAND_SHOW) listener.get()?.invoke()
                    }
                } catch (e: Exception) {
                    // 잘못된 입력·타임아웃은 무시한다.
                }
            }
        }

        /** 개행까지 최대 64바이트만 읽는다. */
        private fun readLine(socket: Socket): String? {
            val input = socket.getInputStream()
            val sb = StringBuilder()
            while (sb.length < 64) {
                val b = input.read()
                if (b < 0 || b == '\n'.code) break
                sb.append(b.toChar())
            }
            return sb.toString().trim()
        }

        override fun close() {
            if (closed) return
            closed = true
            val _ = runCatching { server.close() }
            val _ = runCatching { Files.deleteIfExists(dir.resolve(PORT_FILE)) }
            val _ = runCatching { lock.release() }
            val _ = runCatching { channel.close() }
        }
    }
}
