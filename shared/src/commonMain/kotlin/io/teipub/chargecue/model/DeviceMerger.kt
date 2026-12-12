package io.teipub.chargecue.model

/**
 * 여러 소스의 결과를 기기 id 기준으로 병합한다.
 * 앞에 있는 소스가 우선한다: 이름과 같은 구성요소의 잔량은 먼저 나온 값을 쓴다.
 * 연결 상태는 어느 소스든 연결됐다고 하면 연결로 본다.
 */
object DeviceMerger {
    fun merge(sources: List<List<BluetoothDeviceBattery>>): List<BluetoothDeviceBattery> {
        val merged = LinkedHashMap<String, BluetoothDeviceBattery>()
        for (device in sources.flatten()) {
            val existing = merged[device.id]
            merged[device.id] = if (existing == null) device else combine(existing, device)
        }
        return merged.values.toList()
    }

    private fun combine(a: BluetoothDeviceBattery, b: BluetoothDeviceBattery): BluetoothDeviceBattery {
        val components = a.readings.map { it.component }.toSet()
        return a.copy(
            name = a.name.ifBlank { b.name },
            isConnected = a.isConnected || b.isConnected,
            readings = (a.readings + b.readings.filter { it.component !in components }).sortedBy { it.component },
            source = if (b.source in a.source.split("+")) a.source else "${a.source}+${b.source}",
        )
    }
}
