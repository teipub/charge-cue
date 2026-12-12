package io.teipub.chargecue.platform

import io.teipub.chargecue.provider.HostOs
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class AutoStartTest {
    private val home = Files.createTempDirectory("chargecue-home")

    @Test
    fun unsupportedWithoutPackagedAppPath() {
        assertIs<AutoStart.Unsupported>(AutoStart.create(HostOs.MAC, appPath = null, home = home))
    }

    @Test
    fun macLaunchAgentToggle() {
        val agent = AutoStart.create(HostOs.MAC, "/Applications/ChargeCue.app/Contents/MacOS/ChargeCue", home) as MacLaunchAgent
        assertFalse(agent.isEnabled())
        agent.setEnabled(true)
        assertTrue(agent.isEnabled())
        val plist = Files.readString(agent.file)
        assertTrue("<string>/Applications/ChargeCue.app/Contents/MacOS/ChargeCue</string>" in plist)
        assertTrue("<key>RunAtLoad</key>" in plist)
        assertEquals(home.resolve("Library/LaunchAgents/io.teipub.chargecue.plist"), agent.file)
        agent.setEnabled(false)
        assertFalse(agent.isEnabled())
        agent.setEnabled(false) // 이미 꺼져 있어도 오류 없음
    }

    @Test
    fun linuxDesktopEntryRespectsXdgAndQuotesPath() {
        val xdg = home.resolve("xdg")
        val auto = AutoStart.create(HostOs.LINUX, "/opt/charge cue/bin/charge-cue", home, env = { if (it == "XDG_CONFIG_HOME") xdg.toString() else null }) as LinuxXdgAutostart
        auto.setEnabled(true)
        assertEquals(xdg.resolve("autostart/charge-cue.desktop"), auto.file)
        assertTrue("Exec=\"/opt/charge cue/bin/charge-cue\"" in Files.readString(auto.file))

        val plain = AutoStart.create(HostOs.LINUX, "/opt/charge-cue/bin/charge-cue", home, env = { null }) as LinuxXdgAutostart
        assertTrue("Exec=/opt/charge-cue/bin/charge-cue\n" in plain.desktopEntry())
    }

    @Test
    fun windowsRunKeyCommands() {
        val calls = mutableListOf<List<String>>()
        val key = WindowsRunKey("C:\\Program Files\\ChargeCue\\ChargeCue.exe") { calls += it; 0 }
        key.setEnabled(true)
        key.setEnabled(false)
        assertTrue(key.isEnabled())
        assertEquals(
            listOf("reg", "add", WindowsRunKey.KEY, "/v", "ChargeCue", "/t", "REG_SZ", "/d", "\"C:\\Program Files\\ChargeCue\\ChargeCue.exe\"", "/f"),
            calls[0],
        )
        assertEquals(listOf("reg", "delete", WindowsRunKey.KEY, "/v", "ChargeCue", "/f"), calls[1])
    }
}

class SystemNotifierTest {
    private val tray = mutableListOf<Pair<String, String>>()
    private val commands = mutableListOf<List<String>>()

    private fun notifier(os: HostOs, success: Boolean) =
        SystemNotifier({ t, b -> tray += t to b }, os) { commands += it; success }

    @Test
    fun macUsesOsascriptWithArgv() {
        notifier(HostOs.MAC, success = true).send("Mouse \"배터리\" 낮음", "현재 9%")
        assertEquals(listOf("Mouse \"배터리\" 낮음", "현재 9%"), commands.single().takeLast(2))
        assertEquals("osascript", commands.single().first())
        assertTrue(tray.isEmpty())
    }

    @Test
    fun linuxFallsBackToTrayWhenNotifySendFails() {
        notifier(HostOs.LINUX, success = false).send("t", "b")
        assertEquals("notify-send", commands.single().first())
        assertEquals(listOf("t" to "b"), tray)
    }

    @Test
    fun windowsUsesTray() {
        notifier(HostOs.WINDOWS, success = true).send("t", "b")
        assertTrue(commands.isEmpty())
        assertEquals(listOf("t" to "b"), tray)
    }
}
