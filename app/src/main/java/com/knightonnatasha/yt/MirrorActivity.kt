package com.knightonnatasha.yt

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Bundle
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.WindowManager
import com.knightonnatasha.yt.Ui.askSearch

/**
 * จอคู่: มือถือแสดงภาพเดียวกับจอรถ แตะภาพได้ และมีแถบปุ่มชุดเดียวกับจอรถ
 * รุ่น car: ม่านขณะรถวิ่งอยู่ในภาพต้นทาง จึงซ่อนทั้งสองจอ
 * รุ่น parked: จอรถถูก Android Auto ปิดตอนรถวิ่ง มือถือของผู้โดยสารยังได้ภาพ และต้องสั่งงานจากมือถือได้ครบ
 */
class MirrorActivity : Activity(), SurfaceHolder.Callback {
    private var frame: StageFrame? = null
    private val onSession: () -> Unit = { if (CarLink.current == null) finish() else frame?.refresh() }

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (CarLink.current == null) { finish(); return }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val view = SurfaceView(this)
        view.holder.addCallback(this)
        view.setOnTouchListener { v, e -> forward(v, e); true }
        frame = StageFrame(this, view, { CarLink.current?.stage }, ::back, ::search, immersive = true).also {
            setContentView(it)
            it.refresh()
        }
        CarLink.listeners += onSession
    }

    private fun forward(v: View, e: MotionEvent) {
        val car = CarLink.current ?: return
        val (w, h) = car.screenSize ?: return
        val fit = Fit.of(w, h, v.width, v.height)
        val copy = MotionEvent.obtain(e.downTime, e.eventTime, e.action, fit.toSourceX(e.x), fit.toSourceY(e.y), e.metaState)
        copy.source = e.source
        car.touchFromPhone(copy)
        copy.recycle()
    }

    override fun surfaceCreated(holder: SurfaceHolder) = Unit
    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        CarLink.current?.showOnPhone(holder.surface, width, height)
    }
    override fun surfaceDestroyed(holder: SurfaceHolder) { CarLink.current?.hideFromPhone() }

    /** ย้อนในหน้าที่ดูอยู่ก่อน (ออกจากเต็มจอ ย้อนหน้าเว็บ) ถึงหน้าแรกแล้วจึงปิดจอคู่ */
    private fun back() { if (CarLink.current?.backFromPhone() != true) finish() }

    private fun search() = askSearch { CarLink.current?.open(it) }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() = back()

    /** กล่องค้นหาและแป้นพิมพ์ทำให้แถบระบบกลับมา จึงซ่อนใหม่เมื่อกลับมาที่หน้านี้ */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) frame?.refresh()
    }

    override fun onDestroy() {
        CarLink.listeners -= onSession
        super.onDestroy()
    }
}
