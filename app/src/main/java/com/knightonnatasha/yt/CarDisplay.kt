package com.knightonnatasha.yt

import android.app.Presentation
import android.content.Context
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.os.Handler
import android.os.Looper
import android.view.Surface
import android.view.ViewGroup
import android.view.WindowManager

/**
 * วาด [Stage] ลงบน Surface ของจอรถผ่าน VirtualDisplay
 * เมื่อผู้ใช้สลับไปแผนที่ Surface จะหายไป จึงย้ายไปวาดลงที่พักภาพแทน เพื่อให้เสียงเล่นต่อไม่สะดุด
 */
class CarDisplay(private val context: Context, private val store: Store) {
    private var display: VirtualDisplay? = null
    private var presentation: Presentation? = null
    private var parking: ImageReader? = null

    var stage: Stage? = null
        private set

    /** คืน true เมื่อเพิ่งสร้าง Stage ใหม่ */
    fun attach(surface: Surface, width: Int, height: Int, dpi: Int): Boolean {
        display?.let {
            it.resize(width, height, dpi)
            it.surface = surface
            closeParking()
            return false
        }
        val vd = context.getSystemService(DisplayManager::class.java).createVirtualDisplay(
            "KnightonNatashaYT", width, height, dpi, surface, DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY,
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

    fun detach() {
        val vd = display ?: return
        if (parking != null) return
        val size = android.graphics.Point().also { @Suppress("DEPRECATION") vd.display.getRealSize(it) }
        val reader = ImageReader.newInstance(size.x.coerceAtLeast(1), size.y.coerceAtLeast(1), PixelFormat.RGBA_8888, 2)
        reader.setOnImageAvailableListener({ r -> runCatching { r.acquireLatestImage()?.close() } }, Handler(Looper.getMainLooper()))
        parking = reader
        vd.surface = reader.surface
    }

    private fun closeParking() {
        parking?.close()
        parking = null
    }

    fun release() {
        stage?.destroy()
        stage = null
        presentation?.dismiss()
        presentation = null
        display?.release()
        display = null
        closeParking()
    }
}
