package com.knightonnatasha.yt

/** EQ 10 ย่าน หน่วย dB บวกความดังรวม */
data class EqSettings(val name: String, val gains: List<Int>, val boost: Int = 0) {
    val isFlat get() = boost == 0 && gains.all { it == 0 }

    fun encode() = "$name|${gains.joinToString(",")}|$boost"

    companion object {
        val BANDS = listOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)
        const val LIMIT = 12
        const val CUSTOM = "ปรับเอง"

        val PRESETS = listOf(
            EqSettings("ปกติ", List(10) { 0 }),
            EqSettings("ในรถ", listOf(4, 4, 3, 0, -2, 0, 2, 3, 3, 2), 2),
            EqSettings("เบสหนัก", listOf(7, 6, 5, 2, 0, 0, 0, 1, 1, 1)),
            EqSettings("เสียงพูดชัด", listOf(-6, -4, -2, 0, 2, 4, 5, 4, 1, 0), 3),
            EqSettings("ร็อก", listOf(5, 4, 2, 0, -1, 0, 2, 4, 5, 5)),
            EqSettings("แหลมใส", listOf(0, 0, 0, 0, 0, 1, 3, 5, 6, 6)),
            EqSettings("นุ่มนวล", listOf(2, 2, 2, 1, 0, 0, -1, -2, -3, -4)),
            EqSettings("ดังขึ้น", List(10) { 0 }, 8),
        )

        fun decode(raw: String?): EqSettings {
            val p = raw?.split('|') ?: return PRESETS[0]
            val gains = p.getOrNull(1)?.split(',')?.mapNotNull { it.toIntOrNull()?.coerceIn(-LIMIT, LIMIT) }
            if (p.size != 3 || gains?.size != BANDS.size) return PRESETS[0]
            return EqSettings(p[0], gains, (p[2].toIntOrNull() ?: 0).coerceIn(0, LIMIT))
        }
    }
}
