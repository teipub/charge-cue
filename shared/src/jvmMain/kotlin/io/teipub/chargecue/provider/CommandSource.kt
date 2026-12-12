package io.teipub.chargecue.provider

import io.teipub.chargecue.model.BluetoothDeviceBattery

/** 외부 명령 하나와 그 출력 파서의 묶음. */
class CommandSource(
    val name: String,
    val command: List<String>,
    val parse: (String) -> List<BluetoothDeviceBattery>,
)
