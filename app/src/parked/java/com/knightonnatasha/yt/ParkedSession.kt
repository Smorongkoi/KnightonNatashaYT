package com.knightonnatasha.yt

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.view.MotionEvent
import android.view.Surface
import androidx.car.app.connection.CarConnection
import androidx.lifecycle.Observer

/**
 * ตัวเล่นของรุ่น parked อยู่นอก Activity จึงเล่นเสียงต่อได้เมื่อ Android Auto ปิดหน้าจอตอนรถวิ่ง
 * Android Auto เปิด [CarActivity] ให้เฉพาะตอนจอด: หน้านั้นไม่อยู่ข้างหน้าเมื่อไหร่ ม่านจะบังภาพทั้งสองจอทันที
 */
class ParkedSession private constructor(private val context: Context) : CarScreen {
    private val store = Store(context)
    private val display = CarDisplay(context, store)
    val media = MediaControls(context) { display.stage }
    val stage get() = display.stage
    var onModeChanged: () -> Unit = {}
    var onClosed: () -> Unit = {}
    private var visible = false
    private var wasConnected = false

    private val connection = CarConnection(context).type
    private val onConnection = Observer<Int> { type ->
        if (type != CarConnection.CONNECTION_TYPE_NOT_CONNECTED) wasConnected = true
        else if (wasConnected) close() // ถอดสายแล้ว อย่าให้เสียงไปดังที่มือถือ
    }
    private val noisy = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { stage?.pause() }
    }

    init {
        connection.observeForever(onConnection)
        context.registerReceiver(noisy, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
    }

    fun attach(surface: Surface, w: Int, h: Int, dpi: Int) {
        if (display.attach(surface, w, h, dpi)) {
            stage?.let { s ->
                s.setCovered(!visible)
                s.onModeChanged = { onModeChanged() }
                s.onPlayback = { media.update(it) }
            }
            CarLink.changed()
        }
    }

    fun detach(surface: Surface) = display.detach(surface)

    fun setVisible(value: Boolean) {
        visible = value
        stage?.setCovered(!value)
    }

    override val screenSize get() = display.size
    override fun open(url: String) { stage?.open(url) }
    override fun setEq(eq: EqSettings) {
        store.eq = eq
        stage?.applyEq()
    }
    override fun showOnPhone(surface: Surface, w: Int, h: Int) = display.showOnPhone(surface, w, h)
    override fun hideFromPhone() = display.hideFromPhone()
    override fun touchFromPhone(e: MotionEvent) { stage?.touchFromPhone(e) }

    fun close() {
        if (current !== this) return
        current = null
        CarLink.current = null // ให้มือถือเลิกใช้ภาพก่อนปิด GL
        connection.removeObserver(onConnection)
        context.unregisterReceiver(noisy)
        media.release()
        display.release()
        context.stopService(Intent(context, PlayService::class.java))
        onClosed()
    }

    companion object {
        var current: ParkedSession? = null
            private set

        fun get(context: Context): ParkedSession = current ?: ParkedSession(context.applicationContext).also {
            current = it
            CarLink.current = it
        }
    }
}
