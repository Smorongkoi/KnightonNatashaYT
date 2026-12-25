package com.knightonnatasha.yt

import android.view.MotionEvent
import android.view.Surface

/** ภาพบนจอรถที่มือถือแสดงตามและสั่งงานได้ (มีทั้งรุ่น car และ parked) */
interface CarScreen {
    /** ขนาดภาพบนจอรถ หรือ null เมื่อยังไม่มีภาพ */
    val screenSize: Pair<Int, Int>?
    fun open(url: String)
    fun setEq(eq: EqSettings)
    fun showOnPhone(surface: Surface, w: Int, h: Int)
    fun hideFromPhone()
    fun touchFromPhone(e: MotionEvent)
    /** ปุ่มย้อนกลับของมือถือ คืน false เมื่อไม่มีอะไรให้ย้อนแล้ว */
    fun backFromPhone(): Boolean
}

/** จอรถที่เชื่อมต่ออยู่ ใช้บน main thread เท่านั้น */
object CarLink {
    val listeners = mutableSetOf<() -> Unit>()
    var current: CarScreen? = null
        set(value) { field = value; changed() }

    fun changed() = listeners.toList().forEach { it() }
}
