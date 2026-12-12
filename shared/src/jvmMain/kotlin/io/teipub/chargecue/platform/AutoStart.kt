package io.teipub.chargecue.platform

import io.teipub.chargecue.i18n.I18n
import io.teipub.chargecue.provider.HostOs
import io.teipub.chargecue.provider.ProviderFactory
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.util.concurrent.TimeUnit

/** 로그인 시 자동 실행 (PRD §3.5). OS 상태가 기준이며 설정 파일에는 저장하지 않는다. */
interface AutoStart {
    /** 패키징된 앱으로 실행 중일 때만 true. Gradle 실행에서는 등록할 실행 파일이 없다. */
    val isSupported: Boolean
    fun isEnabled(): Boolean
    fun setEnabled(enabled: Boolean)

    companion object {
        /** jpackage 런처가 설정하는 실행 파일 경로. */
        fun appPath(): String? = System.getProperty("jpackage.app-path")?.takeIf { it.isNotBlank() }

        fun create(
            os: HostOs = ProviderFactory.currentOs(),
            appPath: String? = appPath(),
            home: Path = Paths.get(System.getProperty("user.home")),
            env: (String) -> String? = System::getenv,
        ): AutoStart = when {
            appPath == null -> Unsupported
            os == HostOs.MAC -> MacLaunchAgent(appPath, home)
            os == HostOs.LINUX -> LinuxXdgAutostart(
                appPath,
                env("XDG_CONFIG_HOME")?.takeIf { it.isNotBlank() }?.let { Paths.get(it) } ?: home.resolve(".config"),
            )
            os == HostOs.WINDOWS -> WindowsRunKey(appPath)
            else -> Unsupported
        }
    }

    object Unsupported : AutoStart {
        override val isSupported = false
        override fun isEnabled() = false
        override fun setEnabled(enabled: Boolean) = Unit
    }
}

/** ~/Library/LaunchAgents/io.teipub.chargecue.plist. 다음 로그인 때 launchd가 읽는다. */
class MacLaunchAgent(private val appPath: String, home: Path) : AutoStart {
    val file: Path = home.resolve("Library/LaunchAgents/$LABEL.plist")
    override val isSupported = true
    override fun isEnabled() = Files.exists(file)

    override fun setEnabled(enabled: Boolean) {
        if (!enabled) {
            Files.deleteIfExists(file)
            return
        }
        Files.createDirectories(file.parent)
        Files.writeString(file, plist())
    }

    fun plist() = """
        |<?xml version="1.0" encoding="UTF-8"?>
        |<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
        |<plist version="1.0">
        |<dict>
        |    <key>Label</key>
        |    <string>$LABEL</string>
        |    <key>ProgramArguments</key>
        |    <array>
        |        <string>${xmlEscape(appPath)}</string>
        |    </array>
        |    <key>RunAtLoad</key>
        |    <true/>
        |    <key>ProcessType</key>
        |    <string>Interactive</string>
        |</dict>
        |</plist>
        |""".trimMargin()

    companion object {
        const val LABEL = "io.teipub.chargecue"
        private fun xmlEscape(s: String) =
            s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
    }
}

/** $XDG_CONFIG_HOME/autostart/charge-cue.desktop (XDG Autostart). */
class LinuxXdgAutostart(private val appPath: String, configHome: Path) : AutoStart {
    val file: Path = configHome.resolve("autostart/charge-cue.desktop")
    override val isSupported = true
    override fun isEnabled() = Files.exists(file)

    override fun setEnabled(enabled: Boolean) {
        if (!enabled) {
            Files.deleteIfExists(file)
            return
        }
        Files.createDirectories(file.parent)
        Files.writeString(file, desktopEntry())
    }

    fun desktopEntry() = """
        |[Desktop Entry]
        |Type=Application
        |Name=ChargeCue
        |Comment=블루투스 기기 배터리 알림
        |Exec=${quoteExec(appPath)}
        |Terminal=false
        |X-GNOME-Autostart-enabled=true
        |""".trimMargin()

    private fun quoteExec(path: String) =
        if (path.any { it.isWhitespace() || it in "\"'\\\$`" }) "\"" + path.replace(Regex("""(["`$\\])"""), "\\\\$1") + "\"" else path
}

/** HKCU\Software\Microsoft\Windows\CurrentVersion\Run 의 ChargeCue 값. */
class WindowsRunKey(
    private val appPath: String,
    private val exec: (List<String>) -> Int = ::run,
) : AutoStart {
    override val isSupported = true

    override fun isEnabled() = exec(listOf("reg", "query", KEY, "/v", VALUE)) == 0

    override fun setEnabled(enabled: Boolean) {
        val command = if (enabled) {
            listOf("reg", "add", KEY, "/v", VALUE, "/t", "REG_SZ", "/d", "\"$appPath\"", "/f")
        } else {
            listOf("reg", "delete", KEY, "/v", VALUE, "/f")
        }
        val code = exec(command)
        check(code == 0 || !enabled) { I18n.strings.autoStartRegisterFailed(code) }
    }

    companion object {
        const val KEY = """HKCU\Software\Microsoft\Windows\CurrentVersion\Run"""
        const val VALUE = "ChargeCue"

        private fun run(command: List<String>): Int {
            val p = ProcessBuilder(command).redirectErrorStream(true).start()
            val _ = p.inputStream.readBytes()
            return if (p.waitFor(10, TimeUnit.SECONDS)) p.exitValue() else -1.also { p.destroyForcibly() }
        }
    }
}
