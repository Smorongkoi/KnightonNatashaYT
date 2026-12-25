package com.knightonnatasha.yt

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.res.Configuration
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.car.app.AppManager
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.SessionInfo
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.car.app.validation.HostValidator
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner

class CarService : CarAppService() {
    override fun createHostValidator(): HostValidator =
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
        else HostValidator.Builder(this).addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample).build()

    override fun onCreateSession(sessionInfo: SessionInfo): Session = CarSession()
}

/** สิ่งที่หน้าจอในรถสั่งได้ แยกออกมาเพื่อทดสอบโดยไม่ต้องมี WebView */
interface CarController {
    val locked: Boolean
    val playing: Boolean
    val dark: Boolean
    fun home()
    fun back()
    fun togglePlay()
    fun toggleCinema()
    fun toggleDark()
    fun open(url: String)
    fun confirmParked()
    fun setEq(eq: EqSettings)
    val eq: EqSettings
}

class CarSession : Session(), CarController, CarScreen, DefaultLifecycleObserver {
    private val main = Handler(Looper.getMainLooper())
    private val gate = DriveGate(SystemClock::elapsedRealtime)
    private lateinit var store: Store
    private lateinit var display: CarDisplay
    private lateinit var media: MediaControls
    private lateinit var speed: SpeedSource
    private lateinit var screen: MainScreen
    private var pendingUrl: String? = null
    private var shownState: Triple<Boolean, Boolean, Boolean>? = null

    private val ticker = object : Runnable {
        override fun run() {
            gate.tick()
            sync()
            main.postDelayed(this, 500)
        }
    }

    init { lifecycle.addObserver(this) }

    override fun onCreateScreen(intent: Intent): Screen {
        store = Store(carContext)
        display = CarDisplay(carContext, store)
        media = MediaControls(carContext) { display.stage }
        speed = SpeedSource(carContext, gate)
        screen = MainScreen(carContext, this)
        carContext.getCarService(AppManager::class.java).setSurfaceCallback(surface)
        speed.start()
        main.post(ticker)
        CarLink.current = this
        return screen
    }

    private val surface = object : SurfaceCallback {
        override fun onSurfaceAvailable(c: SurfaceContainer) {
            val s = c.surface ?: return
            if (c.width <= 0 || c.height <= 0) return
            val created = display.attach(s, c.width, c.height, c.dpi)
            val stage = display.stage ?: return
            stage.setCovered(gate.locked)
            if (created) {
                stage.onModeChanged = { sync(); CarLink.changed() }
                stage.onPlayback = { media.update(it); sync() }
                pendingUrl?.let(stage::open)
                pendingUrl = null
                CarLink.changed()
            }
        }

        override fun onSurfaceDestroyed(c: SurfaceContainer) = display.detach()

        override fun onStableAreaChanged(area: Rect) {
            val st = display.stage ?: return
            st.setHomeInsets(area.left, area.top, (st.width - area.right).coerceAtLeast(0), (st.height - area.bottom).coerceAtLeast(0))
        }

        override fun onClick(x: Float, y: Float) { display.stage?.tap(x, y) }
        override fun onScroll(dx: Float, dy: Float) { display.stage?.scroll(dx, dy) }
        override fun onFling(vx: Float, vy: Float) { display.stage?.scroll(-vx * 0.25f, -vy * 0.25f, true) }
    }

    /** ม่านต้องตรงกับ gate เสมอ และวาดปุ่มใหม่เฉพาะเมื่อสถานะเปลี่ยนจริง */
    private fun sync() {
        val stage = display.stage
        if (stage != null && stage.covered != gate.locked) stage.setCovered(gate.locked)
        val state = Triple(locked, playing, dark)
        if (state != shownState) {
            shownState = state
            screen.invalidate()
        }
    }

    override val locked get() = gate.locked
    override val playing get() = display.stage?.playback?.playing == true
    override val dark get() = display.stage?.dark == true
    override val eq get() = store.eq

    override fun home() { display.stage?.showHome() }
    override fun back() { display.stage?.back() }
    override fun togglePlay() { display.stage?.togglePlay() }
    override fun toggleCinema() { display.stage?.toggleCinema() }
    override fun toggleDark() { display.stage?.let { it.setDark(!it.dark) } }
    override fun confirmParked() { gate.onHostConfirmedParked(); sync() }

    override fun open(url: String) {
        val stage = display.stage
        if (stage == null) pendingUrl = url else stage.open(url)
    }

    override fun setEq(eq: EqSettings) {
        store.eq = eq
        display.stage?.applyEq()
    }

    override val screenSize get() = display.size
    override val stage get() = if (::display.isInitialized) display.stage else null
    override fun showOnPhone(surface: android.view.Surface, w: Int, h: Int) = display.showOnPhone(surface, w, h)
    override fun hideFromPhone() = display.hideFromPhone()
    override fun touchFromPhone(e: android.view.MotionEvent) { display.stage?.touchFromPhone(e) }
    override fun backFromPhone() = display.stage?.back() == true

    override fun onCarConfigurationChanged(newConfiguration: Configuration) = Unit

    override fun onDestroy(owner: LifecycleOwner) {
        if (CarLink.current === this) CarLink.current = null // ให้มือถือเลิกใช้ภาพก่อนปิด GL
        main.removeCallbacksAndMessages(null)
        if (!::display.isInitialized) return
        speed.stop()
        media.release()
        display.release()
    }
}
