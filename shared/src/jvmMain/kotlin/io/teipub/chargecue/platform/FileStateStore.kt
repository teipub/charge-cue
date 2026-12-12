package io.teipub.chargecue.platform

import io.teipub.chargecue.monitor.PersistedState
import io.teipub.chargecue.monitor.StateStore
import io.teipub.chargecue.provider.HostOs
import io.teipub.chargecue.provider.ProviderFactory
import io.teipub.chargecue.settings.AppSettings
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardCopyOption
import java.util.logging.Level
import java.util.logging.Logger

/**
 * OS별 설정 디렉터리에 settings.json / state.json을 저장한다 (PRD §6.3).
 * 파일이 없거나 깨졌으면 기본값으로 시작하고, 깨진 파일은 `.corrupt`로 남긴다.
 */
class FileStateStore(private val dir: Path = defaultDirectory()) : StateStore {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override fun loadSettings(): AppSettings = read(SETTINGS, AppSettings.serializer()) ?: AppSettings()
    override fun saveSettings(settings: AppSettings) = write(SETTINGS, AppSettings.serializer(), settings)
    override fun loadState(): PersistedState = read(STATE, PersistedState.serializer()) ?: PersistedState()
    override fun saveState(state: PersistedState) = write(STATE, PersistedState.serializer(), state)

    private fun <T> read(name: String, serializer: KSerializer<T>): T? {
        val file = dir.resolve(name)
        if (!Files.exists(file)) return null
        return try {
            json.decodeFromString(serializer, Files.readString(file))
        } catch (e: Exception) {
            log.log(Level.WARNING, "$file 읽기 실패, 기본값으로 시작합니다", e)
            val _ = runCatching { Files.move(file, file.resolveSibling("$name.corrupt"), StandardCopyOption.REPLACE_EXISTING) }
            null
        }
    }

    /** 임시 파일에 쓴 뒤 교체해서, 쓰는 도중 종료돼도 기존 파일이 깨지지 않게 한다. */
    private fun <T> write(name: String, serializer: KSerializer<T>, value: T) {
        Files.createDirectories(dir)
        val target = dir.resolve(name)
        val tmp = dir.resolve("$name.tmp")
        Files.writeString(tmp, json.encodeToString(serializer, value))
        try {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    companion object {
        const val SETTINGS = "settings.json"
        const val STATE = "state.json"
        private val log = Logger.getLogger(FileStateStore::class.java.name)

        fun defaultDirectory(
            os: HostOs = ProviderFactory.currentOs(),
            env: (String) -> String? = System::getenv,
            home: String = System.getProperty("user.home"),
        ): Path = when (os) {
            HostOs.MAC -> Paths.get(home, "Library", "Application Support", "ChargeCue")
            HostOs.WINDOWS -> Paths.get(env("APPDATA") ?: Paths.get(home, "AppData", "Roaming").toString(), "ChargeCue")
            HostOs.LINUX, HostOs.UNKNOWN ->
                Paths.get(env("XDG_CONFIG_HOME")?.takeIf { it.isNotBlank() } ?: Paths.get(home, ".config").toString(), "charge-cue")
        }
    }
}
