package io.teipub.chargecue.model

object MacAddress {
    private val HEX12 = Regex("^[0-9A-F]{12}$")

    /**
     * 다양한 MAC 표기("aa-bb-…", "AABBCC…", "dev_AA_BB_…", "aa:bb:…")를 "AA:BB:CC:DD:EE:FF"로 정규화한다.
     * MAC으로 해석할 수 없으면 null.
     */
    fun normalize(raw: String): String? {
        val hex = raw.trim().uppercase().removePrefix("DEV_").filter { it.isLetterOrDigit() }
        if (!HEX12.matches(hex)) return null
        return hex.chunked(2).joinToString(":")
    }
}
