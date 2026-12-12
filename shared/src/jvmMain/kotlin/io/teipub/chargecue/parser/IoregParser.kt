package io.teipub.chargecue.parser

import io.teipub.chargecue.model.BatteryComponent
import io.teipub.chargecue.model.BatteryReading
import io.teipub.chargecue.model.BluetoothDeviceBattery
import io.teipub.chargecue.model.MacAddress
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory

/**
 * `ioreg -r -a -l -k BatteryPercent` (plist XML) 파서.
 * 최상위 배열의 각 dict에서 직속 키만 읽는다 (자식 엔트리의 같은 이름 키는 무시).
 */
object IoregParser {
    const val SOURCE = "ioreg"

    fun parse(raw: String): List<BluetoothDeviceBattery> {
        if (raw.isBlank()) return emptyList()
        val factory = DocumentBuilderFactory.newInstance().apply {
            isValidating = false
            isNamespaceAware = false
            // plist의 DOCTYPE이 apple.com DTD를 가리키므로 외부 DTD를 받지 않게 막는다.
            setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
            setFeature("http://xml.org/sax/features/external-general-entities", false)
            setFeature("http://xml.org/sax/features/external-parameter-entities", false)
        }
        val doc = factory.newDocumentBuilder().parse(InputSource(StringReader(raw)))
        val rootArray = doc.documentElement.childElements().firstOrNull { it.tagName == "array" } ?: return emptyList()

        return rootArray.childElements().filter { it.tagName == "dict" }.mapNotNull { dict ->
            val props = dict.directEntries()
            val percent = props["BatteryPercent"]?.takeIf { it.tagName == "integer" }?.textContent?.trim()?.toIntOrNull()
                ?.takeIf { it in 0..100 } ?: return@mapNotNull null
            val address = (props["DeviceAddress"] ?: props["SerialNumber"])?.textContent?.let(MacAddress::normalize)
                ?: return@mapNotNull null
            BluetoothDeviceBattery(
                id = address,
                name = props["Product"]?.textContent?.trim().orEmpty(),
                isConnected = true, // ioreg에 서비스가 있으면 현재 연결된 상태다.
                readings = listOf(BatteryReading(BatteryComponent.MAIN, percent)),
                source = SOURCE,
            )
        }.distinctBy { it.id }
    }

    private fun Element.childElements(): List<Element> =
        (0 until childNodes.length).map { childNodes.item(it) }.filterIsInstance<Element>()

    /** plist dict의 `<key>`와 바로 뒤 값 요소를 짝지은 맵. */
    private fun Element.directEntries(): Map<String, Element> {
        val children = childElements()
        return buildMap {
            children.forEachIndexed { i, el ->
                if (el.tagName == "key" && i + 1 < children.size) put(el.textContent, children[i + 1])
            }
        }
    }
}
