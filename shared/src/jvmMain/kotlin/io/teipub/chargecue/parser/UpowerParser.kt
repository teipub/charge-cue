package io.teipub.chargecue.parser

import io.teipub.chargecue.model.BatteryComponent
import io.teipub.chargecue.model.BatteryReading
import io.teipub.chargecue.model.BluetoothDeviceBattery
import io.teipub.chargecue.model.MacAddress

/**
 * `upower --dump` 텍스트 파서.
 * `native-path`가 BlueZ 경로(`.../dev_AA_BB_...`)이거나 `serial`이 MAC인 장치만 블루투스 기기로 본다.
 * 노트북 배터리(BAT0), 전원 어댑터, DisplayDevice는 제외된다.
 */
object UpowerParser {
    const val SOURCE = "upower"

    private val bluezPath = Regex("""dev_([0-9A-Fa-f]{2}(?:_[0-9A-Fa-f]{2}){5})""")

    fun parse(raw: String): List<BluetoothDeviceBattery> =
        splitBlocks(raw).mapNotNull(::parseBlock).distinctBy { it.id }

    private fun splitBlocks(raw: String): List<List<String>> {
        val blocks = mutableListOf<MutableList<String>>()
        for (line in raw.lineSequence()) {
            when {
                line.startsWith("Device:") -> blocks += mutableListOf(line)
                line.isNotBlank() && !line.first().isWhitespace() -> blocks += mutableListOf<String>() // Daemon: 등 다른 섹션
                else -> blocks.lastOrNull()?.add(line)
            }
        }
        return blocks.filter { it.firstOrNull()?.startsWith("Device:") == true }
    }

    private fun parseBlock(lines: List<String>): BluetoothDeviceBattery? {
        val props = lines.drop(1).mapNotNull { line ->
            val idx = line.indexOf(':')
            if (idx < 0) null else line.substring(0, idx).trim() to line.substring(idx + 1).trim()
        }.toMap()

        val id = props["native-path"]?.let { path -> bluezPath.find(path)?.groupValues?.get(1)?.let(MacAddress::normalize) }
            ?: props["serial"]?.let(MacAddress::normalize)
            ?: return null
        val percent = props["percentage"]?.let { parsePercent(it.substringBefore(' ')) }
        return BluetoothDeviceBattery(
            id = id,
            name = props["model"].orEmpty(),
            isConnected = props["present"]?.let { it == "yes" } ?: true,
            readings = listOfNotNull(percent?.let { BatteryReading(BatteryComponent.MAIN, it) }),
            source = SOURCE,
        )
    }
}
