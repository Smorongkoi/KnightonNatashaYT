package com.knightonnatasha.yt

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager
import com.knightonnatasha.yt.Ui.askSearch

/** หน้าบนจอรถ: แสดงภาพจาก [ParkedSession] และส่งนิ้วไปให้ */
class CarActivity : Activity(), SurfaceHolder.Callback {
    private lateinit var session: ParkedSession
    private lateinit var frame: StageFrame

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        session = ParkedSession.get(this)
        val view = SurfaceView(this)
        view.holder.addCallback(this)
        view.setOnTouchListener { _, e -> session.touchFromPhone(e); true }
        frame = StageFrame(this, view, { session.stage }, ::back, ::search)
        setContentView(frame)
        frame.refresh()
    }

    override fun onResume() {
        super.onResume()
        if (ParkedSession.current !== session) { recreate(); return } // ถูกปิดไประหว่างที่หน้านี้ซ่อนอยู่
        session.onModeChanged = frame::refresh
        session.onClosed = ::finish
        startForegroundService(Intent(this, PlayService::class.java))
    }

    override fun onDestroy() {
        session.onModeChanged = {}
        session.onClosed = {}
        super.onDestroy()
    }

    override fun surfaceCreated(holder: SurfaceHolder) = Unit
    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        if (ParkedSession.current === session) session.attach(holder.surface, width, height, resources.configuration.densityDpi)
    }
    override fun surfaceDestroyed(holder: SurfaceHolder) = session.detach(holder.surface)

    private fun back() {
        if (session.stage?.back() == true) return
        session.close()
        finish()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() = back()

    private fun search() = askSearch(session::open)
}
