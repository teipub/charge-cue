package io.teipub.chargecue.platform

import io.teipub.chargecue.provider.HostOs
import io.teipub.chargecue.alert.AlertDirection
import io.teipub.chargecue.alert.AlertKey
import io.teipub.chargecue.alert.AlertNotification
import io.teipub.chargecue.alert.AlertTarget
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

    private class FakeBackend(
        override val isAvailable: Boolean = true,
        val granted: Boolean = true,
        val addError: String? = null,
    ) : MacNotificationBackend {
        var permission = if (granted) NotificationPermission.GRANTED else NotificationPermission.DENIED
        val removed = mutableListOf<String>()
        var click: (() -> Unit)? = null
        var authRequests = 0
        val added = mutableListOf<Triple<String, String, String>>()
        override fun registerDelegate(onClick: () -> Unit) { click = onClick }
        override fun requestAuthorization(callback: (Boolean, String?) -> Unit) { authRequests++; callback(granted, null) }
        override fun queryPermission(callback: (NotificationPermission) -> Unit) = callback(permission)
        override fun removeDelivered(identifiers: List<String>) { removed += identifiers }
        override fun add(identifier: String, title: String, body: String, callback: (String?) -> Unit) {
            added += Triple(identifier, title, body); callback(addError)
        }
    }

    private fun notifier(os: HostOs, success: Boolean, backend: MacNotificationBackend = FakeBackend(isAvailable = false), onClick: () -> Unit = {}) =
        SystemNotifier({ t, b -> tray += t to b }, os, { commands += it; success }, backend, onClick)

    @Test
    fun macUsesNativeWhenAvailableAndAuthorized() {
        val backend = FakeBackend()
        val n = notifier(HostOs.MAC, success = true, backend = backend)
        n.start()
        n.send("a", "b"); n.send("c", "d")
        assertEquals(listOf("a" to "b", "c" to "d"), backend.added.map { it.second to it.third })
        assertTrue(backend.added[0].first != backend.added[1].first)
        assertEquals(1, backend.authRequests)
        assertTrue(commands.isEmpty() && tray.isEmpty())
    }

    @Test
    fun macFallsBackToOsascriptWhenDenied() {
        val backend = FakeBackend(granted = false)
        notifier(HostOs.MAC, success = true, backend = backend).send("a", "b")
        assertTrue(backend.added.isEmpty())
        assertEquals("osascript", commands.single().first())
    }

    @Test
    fun macFallsBackToOsascriptWhenNativeAddFails() {
        val backend = FakeBackend(addError = "boom")
        notifier(HostOs.MAC, success = true, backend = backend).send("a", "b")
        assertEquals(1, backend.added.size)
        assertEquals("osascript", commands.single().first())
    }

    @Test
    fun macUsesOsascriptWhenNativeUnavailable() {
        val backend = FakeBackend(isAvailable = false)
        val n = notifier(HostOs.MAC, success = true, backend = backend)
        n.start()
        n.send("a", "b")
        assertEquals(0, backend.authRequests)
        assertTrue(backend.added.isEmpty() && backend.click == null)
        assertEquals("osascript", commands.single().first())
    }

    @Test
    fun clickCallbackInvokesOnClick() {
        val backend = FakeBackend()
        var clicked = 0
        notifier(HostOs.MAC, success = true, backend = backend, onClick = { clicked++ }).start()
        backend.click!!.invoke()
        assertEquals(1, clicked)
    }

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

    private val lowNotification = AlertNotification("AA:BB", "Mouse", AlertTarget.MAIN, AlertDirection.LOW, 15, 20)

    @Test
    fun alertNotificationUsesFixedIdentifierPerTarget() {
        val backend = FakeBackend()
        val n = notifier(HostOs.MAC, success = true, backend = backend)
        n.start()
        n.send(lowNotification)
        n.send(lowNotification.copy(level = 10))
        assertEquals(listOf("chargecue/AA:BB/MAIN/LOW", "chargecue/AA:BB/MAIN/LOW"), backend.added.map { it.first })
        assertEquals(listOf("Mouse 20% 이하", "Mouse 20% 이하"), backend.added.map { it.second })
    }

    @Test
    fun resolveRemovesDeliveredByFixedIdentifier() {
        val backend = FakeBackend()
        val n = notifier(HostOs.MAC, success = true, backend = backend)
        n.start()
        n.resolve(listOf(AlertKey("AA:BB", AlertTarget.MAIN, AlertDirection.LOW), AlertKey("AA:BB", AlertTarget.LEFT, AlertDirection.HIGH)))
        assertEquals(listOf("chargecue/AA:BB/MAIN/LOW", "chargecue/AA:BB/LEFT/HIGH"), backend.removed)
    }

    @Test
    fun resolveIsNoOpWithoutNativeBackend() {
        val backend = FakeBackend(isAvailable = false)
        notifier(HostOs.MAC, success = true, backend = backend).resolve(listOf(AlertKey("AA:BB", AlertTarget.MAIN, AlertDirection.LOW)))
        notifier(HostOs.LINUX, success = true).resolve(listOf(AlertKey("AA:BB", AlertTarget.MAIN, AlertDirection.LOW)))
        assertTrue(backend.removed.isEmpty() && commands.isEmpty() && tray.isEmpty())
    }

    @Test
    fun permissionDeniedThenGrantedSwitchesBackToNative() {
        val backend = FakeBackend(granted = false)
        val n = notifier(HostOs.MAC, success = true, backend = backend)
        assertEquals(NotificationPermission.UNKNOWN, n.permission.value)
        n.start()
        assertEquals(NotificationPermission.DENIED, n.permission.value)
        n.send("a", "b")
        assertTrue(backend.added.isEmpty())
        assertEquals(1, commands.size) // osascript 폴백

        backend.permission = NotificationPermission.GRANTED // 사용자가 시스템 설정에서 허용
        n.refreshPermission()
        assertEquals(NotificationPermission.GRANTED, n.permission.value)
        n.send("c", "d")
        assertEquals(listOf("c"), backend.added.map { it.second })
        assertEquals(1, commands.size)
        assertEquals(1, backend.authRequests)
    }

    @Test
    fun permissionNotApplicableWithoutNative() {
        val n = notifier(HostOs.MAC, success = true, backend = FakeBackend(isAvailable = false))
        n.start()
        assertEquals(NotificationPermission.NOT_APPLICABLE, n.permission.value)
        assertEquals(NotificationPermission.NOT_APPLICABLE, notifier(HostOs.LINUX, success = true).permission.value)
    }

    @Test
    fun settingsLauncherFallsBackToGeneralPane() {
        val calls = mutableListOf<List<String>>()
        NotificationSettingsLauncher.open { calls += it; calls.size > 1 }
        assertEquals(listOf("open", NotificationSettingsLauncher.APP_URL), calls[0])
        assertEquals(listOf("open", NotificationSettingsLauncher.GENERAL_URL), calls[1])
        calls.clear()
        NotificationSettingsLauncher.open { calls += it; true }
        assertEquals(1, calls.size)
    }
}
