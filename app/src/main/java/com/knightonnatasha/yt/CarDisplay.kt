package com.knightonnatasha.yt

import android.app.Presentation
import android.content.Context
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.view.Surface
import android.view.ViewGroup
import android.view.WindowManager

/**
 * วาด [Stage] ครั้งเดียวผ่าน VirtualDisplay แล้วให้ [Splitter] ส่งภาพออกจอรถและมือถือ
 * เมื่อผู้ใช้สลับไปแผนที่ จอรถหายไปแต่ Stage ยังทำงาน เสียงจึงเล่นต่อไม่สะดุด
 */
class CarDisplay(private val context: Context, private val store: Store) {
    private class Phone(val surface: Surface, val w: Int, val h: Int)

    private var display: VirtualDisplay? = null
    private var presentation: Presentation? = null
    private var splitter: Splitter? = null
    private var phone: Phone? = null
    private var car: Surface? = null

    var width = 0
        private set
    var height = 0
        private set
    var stage: Stage? = null
        private set

    /** คืน true เมื่อเพิ่งสร้าง Stage ใหม่ */
    fun attach(surface: Surface, width: Int, height: Int, dpi: Int): Boolean {
        this.width = width
        this.height = height
        car = surface
        display?.let {
            splitter?.resize(width, height)
            it.resize(width, height, dpi)
            splitter?.add(CAR, surface, width, height)
            return false
        }
        val split = Splitter(width, height)
        splitter = split
        split.add(CAR, surface, width, height)
        phone?.let { split.add(PHONE, it.surface, it.w, it.h) }
        val vd = context.getSystemService(DisplayManager::class.java).createVirtualDisplay(
            "KnightonNatashaYT", width, height, dpi, split.input, DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY,
        )
        display = vd
        val p = Presentation(context, vd.display, R.style.AppTheme)
        p.window?.addFlags(
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or
                // ไม่แย่งโฟกัสหรือเรียกแป้นพิมพ์จากมือถือ
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
        )
        val s = Stage(p.context, store)
        p.setContentView(s, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        p.setCancelable(false)
        p.show()
        presentation = p
        stage = s
        return true
    }

    val size get() = if (stage == null) null else width to height
    val hasCar get() = car != null

    fun detach() {
        car = null
        splitter?.remove(CAR)
    }

    /** หน้าเก่าที่เพิ่งปิดต้องไม่ถอดจอของหน้าใหม่ */
    fun detach(surface: Surface) { if (surface === car) detach() }

    fun showOnPhone(surface: Surface, w: Int, h: Int) {
        phone = Phone(surface, w, h)
        splitter?.add(PHONE, surface, w, h)
    }

    fun hideFromPhone() {
        phone = null
        splitter?.remove(PHONE)
    }

    fun release() {
        stage?.destroy()
        stage = null
        presentation?.dismiss()
        presentation = null
        display?.release()
        display = null
        splitter?.release()
        splitter = null
        phone = null
    }

    private companion object {
        const val CAR = "car"
        const val PHONE = "phone"
    }
}
