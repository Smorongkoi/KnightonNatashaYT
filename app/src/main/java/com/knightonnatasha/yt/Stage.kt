package com.knightonnatasha.yt

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.Network
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import com.knightonnatasha.yt.Ui.addGap
import com.knightonnatasha.yt.Ui.button
import com.knightonnatasha.yt.Ui.column
import com.knightonnatasha.yt.Ui.dp
import com.knightonnatasha.yt.Ui.label
import org.json.JSONObject

data class Playback(
    val has: Boolean = false, val playing: Boolean = false, val pos: Double = 0.0, val dur: Double = 0.0,
    val title: String = "", val artist: String = "",
)

/**
 * พื้นที่แสดงผลทั้งหมด ใช้ร่วมกันทั้งจอรถ (วาดผ่าน VirtualDisplay) และ Activity
 * ชั้นจากล่างขึ้นบน: เว็บ → หน้าแรก → เต็มจอ → ข้อผิดพลาด → ม่านขณะขับ → หน้ามืด
 */
@SuppressLint("ViewConstructor", "SetJavaScriptEnabled")
class Stage(context: Context, private val store: Store) : FrameLayout(context) {
    var onPlayback: (Playback) -> Unit = {}
    /** หน้าแรก / โหมดเต็มจอเปลี่ยน */
    var onModeChanged: () -> Unit = {}

    var playback = Playback()
        private set
    var cinema = false
        private set
    val atHome get() = home.visibility == View.VISIBLE
    var covered = false
        private set

    private val main = Handler(Looper.getMainLooper())
    private var web: WebView = createWeb()
    private val home = HomeView(context, store, ::open)
    private val fullscreen = FrameLayout(context).apply { setBackgroundColor(Color.BLACK); visibility = GONE }
    private var fullscreenCallback: WebChromeClient.CustomViewCallback? = null
    private val progress = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply { visibility = GONE }
    private val error = context.column(24).apply {
        gravity = Gravity.CENTER
        setBackgroundColor(Ui.BG)
        isClickable = true
        visibility = GONE
        addGap(context.label("โหลดหน้านี้ไม่ได้", 22f, bold = true).apply { gravity = Gravity.CENTER })
        addGap(context.label("จะลองใหม่ให้เองเมื่ออินเทอร์เน็ตกลับมา", 16f, Ui.MUTED).apply { gravity = Gravity.CENTER }, 6)
        addGap(context.button("ลองใหม่", true) { retry() }, 16)
    }
    private val coverTitle = context.label("", 20f, bold = true).apply { gravity = Gravity.CENTER; maxLines = 2 }
    private val cover = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setBackgroundColor(Ui.BG)
        isClickable = true // กันการแตะทะลุ
        visibility = GONE
        addGap(context.label("ซ่อนภาพไว้ ฟังเสียงได้ตามปกติ", 16f, Ui.ACCENT).apply { gravity = Gravity.CENTER })
        addGap(coverTitle, 6)
        addGap(context.label(if (BuildConfig.FLAVOR == "car") "จอดรถให้สนิท แล้วกดปุ่ม “จอดแล้ว เปิดภาพ”" else "จอดรถให้สนิท แล้วเปิดแอพนี้บนจอรถอีกครั้ง", 14f, Ui.MUTED).apply { gravity = Gravity.CENTER }, 6)
    }

    private val darkPlay = darkButton(R.drawable.ic_play, "เล่นหรือพัก") { togglePlay() }

    /** หน้ามืด: จอดำสนิท เหลือปุ่มเล็กด้านล่าง ไม่มีภาพ จึงใช้ขณะรถวิ่งได้ */
    private val darkView = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        setBackgroundColor(Color.BLACK)
        isClickable = true
        visibility = GONE
        addView(darkButton(R.drawable.ic_back, "ออกจากหน้ามืด") { setDark(false) })
        addView(darkButton(R.drawable.ic_previous, "ก่อนหน้า") { track(false) })
        addView(darkPlay)
        addView(darkButton(R.drawable.ic_next, "ถัดไป") { track(true) })
    }
    val dark get() = darkView.visibility == VISIBLE

    private fun darkButton(icon: Int, name: String, onClick: () -> Unit) = ImageView(context).apply {
        setImageResource(icon)
        contentDescription = name
        imageAlpha = 150
        val p = context.dp(14)
        setPadding(p, p, p, p) // ไอคอน 24dp ในพื้นที่แตะ 52dp
        layoutParams = LinearLayout.LayoutParams(context.dp(52), context.dp(52)).apply {
            setMargins(context.dp(8), 0, context.dp(8), context.dp(8))
        }
        setOnClickListener { onClick() }
    }

    fun setDark(on: Boolean) {
        if (on == dark) return
        darkView.visibility = if (on) VISIBLE else GONE
        updateSkip(skippable)
        onModeChanged()
    }

    /** YouTube ให้ข้ามโฆษณาได้แล้ว และปุ่มของเว็บถูกขยายเต็มจออยู่ */
    var skippable = false
        private set

    /** ในหน้ามืดมองไม่เห็นปุ่มของเว็บ จึงบอกด้วยข้อความ แล้วส่งนิ้วของผู้ใช้ลงไปที่ปุ่มนั้นตรง ๆ */
    @SuppressLint("ClickableViewAccessibility")
    private val darkSkip = context.label("ข้ามโฆษณา\nแตะตรงไหนก็ได้", 30f, bold = true).apply {
        gravity = Gravity.CENTER
        visibility = GONE
        setOnTouchListener { _, e -> web.dispatchTouchEvent(e); true }
    }

    private fun updateSkip(value: Boolean) {
        skippable = value && !atHome
        darkSkip.visibility = if (skippable && dark) VISIBLE else GONE
    }

    private var destroyed = false
    private var lastSaved = 0L
    private var autoStarted: String? = null
    private val poll = object : Runnable {
        override fun run() {
            if (destroyed) return
            pollPage()
            main.postDelayed(this, 1000)
        }
    }

    private val network = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(n: Network) {
            main.post { if (!destroyed && error.visibility == VISIBLE) retry() }
        }
    }

    init {
        setBackgroundColor(Color.BLACK)
        val full = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        addView(web, full)
        for (v in listOf(home, fullscreen, error)) addView(v, LayoutParams(full))
        addView(progress, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(cover, LayoutParams(full))
        addView(darkView, LayoutParams(full))
        // เว้นแถวปุ่มเล็กด้านล่างไว้ให้กดได้ตามปกติ
        addView(darkSkip, LayoutParams(full).apply { bottomMargin = context.dp(68) })
        home.refresh()
        context.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(network)
        main.postDelayed(poll, 1000)
    }

    // ---- คำสั่ง ----

    fun open(url: String) {
        setDark(false)
        autoStarted = null
        exitFullscreen()
        setCinema(false)
        error.visibility = GONE
        home.visibility = GONE
        web.onResume()
        web.loadUrl(url)
        onModeChanged()
    }

    fun showHome() {
        exitFullscreen()
        setCinema(false)
        error.visibility = GONE
        pause()
        home.refresh()
        home.visibility = VISIBLE
        onModeChanged()
    }

    /** คืน false เมื่อไม่มีอะไรให้ย้อนแล้ว */
    fun back(): Boolean {
        when {
            dark -> setDark(false)
            atHome -> return false
            fullscreen.visibility == VISIBLE -> exitFullscreen()
            cinema -> setCinema(false)
            web.canGoBack() -> { error.visibility = GONE; web.goBack() }
            else -> showHome()
        }
        return true
    }

    internal fun debugVideo(result: (String) -> Unit) = web.evaluateJavascript(PageScripts.DIAGNOSE, result)
    internal fun runForTest(script: String) = js(script)
    fun play() = js(PageScripts.PLAY)
    fun pause() = js(PageScripts.PAUSE)
    fun togglePlay() = if (playback.playing) pause() else play()
    fun track(next: Boolean) = js(PageScripts.track(next))
    fun seekBy(seconds: Int) = js(PageScripts.seekBy(seconds))
    fun seekTo(seconds: Double) = js(PageScripts.seekTo(seconds))
    fun applyEq() = js(PageScripts.eq(store.eq))
    fun setHomeInsets(l: Int, t: Int, r: Int, b: Int) {
        home.setInsets(l, t, r, b)
        darkView.setPadding(l, t, r, b)
        (darkSkip.layoutParams as LayoutParams).bottomMargin = b + context.dp(68)
        darkSkip.requestLayout()
    }

    fun toggleCinema() = setCinema(!cinema)

    private fun setCinema(on: Boolean) {
        if (on == cinema) return
        cinema = on
        js(if (on) PageScripts.CINEMA_ON else PageScripts.CINEMA_OFF)
        onModeChanged()
    }

    fun setCovered(value: Boolean) {
        covered = value
        cover.visibility = if (value) VISIBLE else GONE
    }

    // ---- นิ้วจากจอรถ (Car App Library ส่งมาเป็นพิกัด/ระยะ ไม่ใช่ MotionEvent) ----

    /** เต็มจอ: แตะ = เล่น/พัก ยกเว้นตอนที่ปุ่มข้ามโฆษณาคลุมจออยู่ */
    private val playArea get() = cinema && !dark && !skippable && fullscreen.visibility != VISIBLE

    fun tap(x: Float, y: Float) {
        if (covered && !dark) return
        if (playArea) { togglePlay(); return }
        // ส่งกดและปล่อยติดกัน ถ้าหน่วงผ่านคิว ตอนเครื่องกระตุกการแตะจะกลายเป็นกดค้าง
        val up = SystemClock.uptimeMillis()
        touch(up - 50, up - 50, MotionEvent.ACTION_DOWN, x, y)
        touch(up - 50, up, MotionEvent.ACTION_UP, x, y)
    }

    /** นิ้วจริงจากมือถือ (จอคู่) ใช้กติกาเดียวกับจอรถ */
    fun touchFromPhone(e: MotionEvent) {
        when {
            covered && !dark -> Unit
            playArea -> if (e.actionMasked == MotionEvent.ACTION_UP) togglePlay()
            else -> dispatchTouchEvent(e)
        }
    }

    fun scroll(dx: Float, dy: Float, smooth: Boolean = false) {
        if (covered || dark) return
        when {
            atHome -> if (smooth) home.smoothScrollBy(0, dy.toInt()) else home.scrollBy(0, dy.toInt())
            cinema || fullscreen.visibility == VISIBLE -> Unit
            else -> js(PageScripts.scroll(dx, dy, smooth))
        }
    }

    private fun touch(down: Long, at: Long, action: Int, x: Float, y: Float) {
        val e = MotionEvent.obtain(down, at, action, x, y, 0)
        e.source = InputDevice.SOURCE_TOUCHSCREEN
        dispatchTouchEvent(e)
        e.recycle()
    }

    // ---- ภายใน ----

    private fun js(script: String) = web.evaluateJavascript(script, null)

    private fun retry() {
        error.visibility = GONE
        web.reload()
    }

    private fun pollPage() {
        val page = web
        page.evaluateJavascript(PageScripts.STATE) { raw ->
            if (destroyed || page !== web) return@evaluateJavascript
            val o = runCatching { JSONObject(raw) }.getOrNull()
            playback = if (o == null || !o.optBoolean("has")) Playback() else Playback(
                true, o.optBoolean("playing"), o.optDouble("pos", 0.0), o.optDouble("dur", 0.0),
                o.optString("title"), o.optString("artist"),
            )
            // เริ่มคลิปที่ YouTube เตรียมไว้ให้เอง ลิงก์ละครั้งเดียว จะได้ไม่ฝืนคนที่กดพัก
            if (o != null && o.optBoolean("cued") && !atHome && autoStarted != o.optString("url")) {
                autoStarted = o.optString("url")
                play()
            }
            updateSkip(o != null && o.optBoolean("skip"))
            coverTitle.text = playback.title
            darkPlay.setImageResource(if (playback.playing) R.drawable.ic_pause else R.drawable.ic_play)
            if (cinema) {
                // เว็บแบบหน้าเดียวเปลี่ยนวิดีโอโดยไม่โหลดหน้าใหม่ จึงใส่ซ้ำ และปิดเองเมื่อไม่มีวิดีโอ
                if (playback.has) js(PageScripts.CINEMA_ON) else setCinema(false)
            }
            if (playback.playing) {
                applyEq()
                remember(5000)
            }
            onPlayback(playback)
        }
    }

    private fun remember(everyMs: Long) {
        val t = SystemClock.elapsedRealtime()
        val url = web.url ?: return
        if (t - lastSaved < everyMs || !url.startsWith("https://") || playback.title.isBlank()) return
        lastSaved = t
        store.watched = Watched(playback.title.removeSuffix(" - YouTube"), url, playback.pos.toInt())
    }

    private fun exitFullscreen() {
        if (fullscreen.visibility != VISIBLE) return
        fullscreen.visibility = GONE
        fullscreen.removeAllViews()
        fullscreenCallback?.onCustomViewHidden()
        fullscreenCallback = null
    }

    private fun createWeb() = WebView(context).apply {
        setBackgroundColor(Color.BLACK)
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            useWideViewPort = true
            loadWithOverviewMode = true
            allowFileAccess = false
            allowContentAccess = false
            setGeolocationEnabled(false)
        }
        webViewClient = Client()
        webChromeClient = Chrome()
    }

    private inner class Client : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            // ไม่ให้เว็บเด้งไปเปิดแอพอื่น (intent:, vnd.youtube:, market:)
            val scheme = request.url.scheme?.lowercase()
            return scheme != "https" && scheme != "http"
        }

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            error.visibility = GONE
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, e: WebResourceError) {
            if (request.isForMainFrame && !atHome) error.visibility = VISIBLE
        }

        /** ตัวแสดงเว็บล่ม: สร้างใหม่ แทนที่จะปล่อยให้แอพดับทั้งตัว */
        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            if (destroyed) return true
            val url = view.url
            removeView(view)
            view.destroy()
            cinema = false
            exitFullscreen()
            web = createWeb()
            addView(web, 0, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            if (!atHome && url != null) web.loadUrl(url)
            onModeChanged()
            return true
        }
    }

    private inner class Chrome : WebChromeClient() {
        override fun onProgressChanged(view: WebView, value: Int) {
            progress.progress = value
            progress.visibility = if (value in 1..99 && !atHome) VISIBLE else GONE
        }

        override fun onShowCustomView(view: View, callback: CustomViewCallback) {
            exitFullscreen()
            fullscreenCallback = callback
            fullscreen.addView(view, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            fullscreen.visibility = VISIBLE
        }

        override fun onHideCustomView() = exitFullscreen()

        /** ให้เฉพาะการถอดรหัสวิดีโอลิขสิทธิ์ ไม่ให้กล้องหรือไมค์ */
        override fun onPermissionRequest(request: PermissionRequest) {
            val drm = PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID
            if (request.origin.scheme == "https" && drm in request.resources) request.grant(arrayOf(drm)) else request.deny()
        }
    }

    fun destroy() {
        if (destroyed) return
        remember(0)
        destroyed = true
        main.removeCallbacksAndMessages(null)
        runCatching { context.getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(network) }
        exitFullscreen()
        CookieManager.getInstance().flush()
        removeView(web)
        web.destroy()
    }
}
