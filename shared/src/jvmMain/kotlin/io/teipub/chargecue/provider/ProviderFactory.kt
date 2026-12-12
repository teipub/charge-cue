package io.teipub.chargecue.provider

import io.teipub.chargecue.i18n.I18n
import io.teipub.chargecue.parser.BluezParser
import io.teipub.chargecue.parser.IoregParser
import io.teipub.chargecue.parser.PnpJsonParser
import io.teipub.chargecue.parser.SystemProfilerParser
import io.teipub.chargecue.parser.UpowerParser
import java.util.Base64

enum class HostOs { MAC, WINDOWS, LINUX, UNKNOWN }

object ProviderFactory {
    fun currentOs(osName: String = System.getProperty("os.name")): HostOs {
        val n = osName.lowercase()
        return when {
            n.startsWith("mac") || n.startsWith("darwin") -> HostOs.MAC
            n.startsWith("windows") -> HostOs.WINDOWS
            n.startsWith("linux") -> HostOs.LINUX
            else -> HostOs.UNKNOWN
        }
    }

    fun create(os: HostOs = currentOs()): CompositeBatteryProvider = when (os) {
        // system_profiler: 기기명·연결 상태·AirPods L/R/케이스. ioreg: Apple HID 기기 잔량(빠름).
        HostOs.MAC -> CompositeBatteryProvider(
            listOf(
                CommandSource("system_profiler", listOf("system_profiler", "SPBluetoothDataType", "-json"), SystemProfilerParser::parse),
                CommandSource("ioreg", listOf("ioreg", "-r", "-a", "-l", "-k", "BatteryPercent"), IoregParser::parse),
            ),
        )
        // 폴링 1회에 PowerShell 프로세스 1개.
        HostOs.WINDOWS -> CompositeBatteryProvider(
            listOf(
                CommandSource(
                    "pnp",
                    listOf("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-EncodedCommand", encodedWindowsScript()),
                    PnpJsonParser::parse,
                ),
            ),
        )
        // BlueZ가 1차(연결 상태·MAC·잔량), upower는 Battery1이 없는 기기 보완.
        HostOs.LINUX -> CompositeBatteryProvider(
            listOf(
                CommandSource(
                    "bluez",
                    listOf("busctl", "--system", "--json=short", "call", "org.bluez", "/", "org.freedesktop.DBus.ObjectManager", "GetManagedObjects"),
                    BluezParser::parse,
                ),
                CommandSource("upower", listOf("upower", "--dump"), UpowerParser::parse),
            ),
        )
        HostOs.UNKNOWN -> CompositeBatteryProvider(emptyList())
    }

    /** PowerShell -EncodedCommand는 UTF-16LE Base64를 받는다. 인용부호 이스케이프 문제를 피하려고 쓴다. */
    private fun encodedWindowsScript(): String {
        val script = checkNotNull(ProviderFactory::class.java.getResource("/scripts/windows-battery.ps1")) {
            I18n.strings.windowsScriptMissing
        }.readText()
        return Base64.getEncoder().encodeToString(script.toByteArray(Charsets.UTF_16LE))
    }
}
