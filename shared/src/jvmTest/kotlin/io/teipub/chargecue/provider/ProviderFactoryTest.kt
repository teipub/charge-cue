package io.teipub.chargecue.provider

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ProviderFactoryTest {
    @Test
    fun detectsOs() {
        assertEquals(HostOs.MAC, ProviderFactory.currentOs("Mac OS X"))
        assertEquals(HostOs.WINDOWS, ProviderFactory.currentOs("Windows 11"))
        assertEquals(HostOs.LINUX, ProviderFactory.currentOs("Linux"))
        assertEquals(HostOs.UNKNOWN, ProviderFactory.currentOs("FreeBSD"))
    }

    @Test
    fun windowsScriptIsBundled() {
        val command = ProviderFactory.create(HostOs.WINDOWS).sources.single().command
        assertTrue(command.last().isNotBlank())
    }
}
