package com.knightonnatasha.yt

/**
 * ตัดสินว่าแสดงภาพบนจอรถได้หรือไม่ ค่าเริ่มต้นและทุกกรณีที่ไม่แน่ใจคือ "ล็อก"
 *
 * - ปลดล็อกได้ทางเดียว: ปุ่มที่ Android Auto ยอมให้กดเฉพาะตอนจอด
 *   (ไม่ปลดเองเมื่อความเร็วเป็นศูนย์ เพราะการติดไฟแดงก็ความเร็วเป็นศูนย์)
 * - ความเร็วถึง [MOVING_KMH] หรือตำแหน่งย้ายไปไกล ล็อกทันที
 * - ไม่มีข้อมูลยืนยันว่ารถนิ่งนาน [BLIND_MS] (เช่น ไม่มี GPS ในอาคาร) ล็อกและให้กดยืนยันใหม่
 */
class DriveGate(private val now: () -> Long) {
    var locked = true
        private set

    private var lastProof = 0L

    fun onSpeed(kmh: Float) {
        if (kmh >= MOVING_KMH) locked = true
        else if (kmh <= STOPPED_KMH) lastProof = now()
    }

    /** ตำแหน่งย้ายไปไกลจากจุดที่ปลดล็อก แม้ไม่มีค่าความเร็ว */
    fun onMovedAway() { locked = true }

    /** เรียกจาก ParkedOnlyOnClickListener เท่านั้น เพราะ Android Auto เป็นผู้ยืนยันว่าจอดอยู่ */
    fun onHostConfirmedParked() {
        locked = false
        lastProof = now()
    }

    /** เรียกเป็นระยะ */
    fun tick() {
        if (!locked && now() - lastProof > BLIND_MS) locked = true
    }

    companion object {
        const val MOVING_KMH = 7f
        const val STOPPED_KMH = 2f
        const val BLIND_MS = 180_000L
    }
}
