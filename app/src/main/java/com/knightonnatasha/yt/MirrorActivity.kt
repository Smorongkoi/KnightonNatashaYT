package com.knightonnatasha.yt

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Bundle
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.WindowManager

/**
 * จอคู่: มือถือแสดงภาพเดียวกับจอรถ และแตะควบคุมจากมือถือได้
 * ม่านขณะรถวิ่งอยู่ในภาพต้นทาง จึงซ่อนทั้งสองจอพร้อมกัน
 */
class MirrorActivity : Activity(), SurfaceHolder.Callback {
    private val onSession: () -> Unit = { if (CarSession.current == null) finish() }

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (CarSession.current == null) { finish(); return }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val view = SurfaceView(this)
        view.holder.addCallback(this)
        view.setOnTouchListener { v, e -> forward(v, e); true }
        setContentView(view)
        @Suppress("DEPRECATION")
        view.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
        CarSession.listeners += onSession
    }

    private fun forward(v: View, e: MotionEvent) {
        val car = CarSession.current ?: return
        val (w, h) = car.screenSize ?: return
        val fit = Fit.of(w, h, v.width, v.height)
        val copy = MotionEvent.obtain(e.downTime, e.eventTime, e.action, fit.toSourceX(e.x), fit.toSourceY(e.y), e.metaState)
        copy.source = e.source
        car.touchFromPhone(copy)
        copy.recycle()
    }

    override fun surfaceCreated(holder: SurfaceHolder) = Unit
    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        CarSession.current?.showOnPhone(holder.surface, width, height)
    }
    override fun surfaceDestroyed(holder: SurfaceHolder) { CarSession.current?.hideFromPhone() }

    override fun onDestroy() {
        CarSession.listeners -= onSession
        super.onDestroy()
    }
}
