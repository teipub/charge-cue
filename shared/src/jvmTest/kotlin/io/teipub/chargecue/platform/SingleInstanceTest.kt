package io.teipub.chargecue.platform

import java.net.InetAddress
import java.net.Socket
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SingleInstanceTest {
    private val dir = Files.createTempDirectory("chargecue-single")

    @Test
    fun secondAcquireFails() {
        val first = SingleInstance.acquire(dir)
        assertNotNull(first)
        assertNull(SingleInstance.acquire(dir))
        first.close()
    }

    @Test
    fun signalInvokesCallback() {
        val primary = SingleInstance.acquire(dir)!!
        val latch = CountDownLatch(1)
        primary.onShowRequest { latch.countDown() }
        assertTrue(SingleInstance.signalRunning(dir))
        assertTrue(latch.await(3, TimeUnit.SECONDS))
        primary.close()
    }

    @Test
    fun signalFailsWithoutPortFile() {
        assertFalse(SingleInstance.signalRunning(dir))
    }

    @Test
    fun signalFailsWithBadPort() {
        Files.writeString(dir.resolve("instance.port"), "abc")
        assertFalse(SingleInstance.signalRunning(dir))
        Files.writeString(dir.resolve("instance.port"), "1")
        assertFalse(SingleInstance.signalRunning(dir))
    }

    @Test
    fun signalFailsAfterClose() {
        val primary = SingleInstance.acquire(dir)!!
        primary.close()
        assertFalse(SingleInstance.signalRunning(dir))
    }

    @Test
    fun reacquireAfterClose() {
        SingleInstance.acquire(dir)!!.close()
        val again = SingleInstance.acquire(dir)
        assertNotNull(again)
        again.close()
    }

    @Test
    fun unknownCommandIgnored() {
        val primary = SingleInstance.acquire(dir)!!
        val latch = CountDownLatch(1)
        primary.onShowRequest { latch.countDown() }
        val port = Files.readString(dir.resolve("instance.port")).trim().toInt()
        Socket(InetAddress.getLoopbackAddress(), port).use { it.getOutputStream().apply { write("HELLO\n".toByteArray()); flush() } }
        assertFalse(latch.await(500, TimeUnit.MILLISECONDS))
        primary.close()
    }
}
