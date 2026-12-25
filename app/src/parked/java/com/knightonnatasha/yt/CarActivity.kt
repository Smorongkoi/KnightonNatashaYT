package com.knightonnatasha.yt

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText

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
        session.setVisible(true)
    }

    /** ไม่รอ onStop เพื่อให้ภาพบนมือถือหายทันทีที่ Android Auto เริ่มปิดหน้านี้ */
    override fun onPause() {
        session.setVisible(false)
        super.onPause()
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

    /** พิมพ์ในหน้าเว็บที่วาดผ่านจอเสมือนไม่ได้ จึงมีช่องค้นหาของแอพเอง */
    private fun search() {
        val input = EditText(this).apply {
            hint = "ชื่อเพลง คำค้น หรือลิงก์"
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEARCH
        }
        val dialog = AlertDialog.Builder(this).setTitle("ค้นหาใน YouTube").setView(input)
            .setNegativeButton("ยกเลิก", null)
            .setPositiveButton("ค้นหา") { _, _ -> Links.fromInput(input.text.toString())?.let(session::open) }
            .create()
        input.setOnEditorActionListener { _, _, _ -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick() }
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        dialog.show()
        input.requestFocus()
    }
}
