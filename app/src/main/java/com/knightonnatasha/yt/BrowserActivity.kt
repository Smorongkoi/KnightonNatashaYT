package com.knightonnatasha.yt

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import com.knightonnatasha.yt.Ui.card
import com.knightonnatasha.yt.Ui.dp

/**
 * หน้าเต็มจอ: ใช้บนมือถือ และเป็นหน้าหลักบนจอรถของรุ่น "parked"
 * (Android Auto ซ่อน Activity นี้เองเมื่อรถเริ่มวิ่ง)
 */
class BrowserActivity : Activity() {
    private lateinit var stage: Stage

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        stage = Stage(this, Store(this))
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Ui.BG)
            fitsSystemWindows = true
        }
        val rail = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        fun add(icon: Int, name: String, action: () -> Unit) = rail.addView(ImageView(this).apply {
            setImageResource(icon)
            contentDescription = name
            background = card()
            setPadding(dp(12), dp(12), dp(12), dp(12))
            setOnClickListener { action() }
        }, // แบ่งความสูงเท่ากัน ปุ่มจึงไม่ตกขอบบนจอรถที่เตี้ย
        LinearLayout.LayoutParams(dp(52), 0, 1f).apply { setMargins(dp(6), dp(3), dp(6), dp(3)) })
        add(R.drawable.ic_home, "หน้าแรก") { stage.showHome() }
        add(R.drawable.ic_back, "ย้อนกลับ") { if (!stage.back()) finish() }
        add(R.drawable.ic_play, "เล่นหรือพัก") { stage.togglePlay() }
        add(R.drawable.ic_fullscreen, "เต็มจอ") { stage.toggleCinema() }
        add(R.drawable.ic_tune, "ปรับเสียง") {
            val i = EqSettings.PRESETS.indexOfFirst { it.name == Store(this).eq.name }
            val next = EqSettings.PRESETS[(i + 1) % EqSettings.PRESETS.size]
            Store(this).eq = next
            stage.applyEq()
            android.widget.Toast.makeText(this, "เสียง: ${next.name}", android.widget.Toast.LENGTH_SHORT).show()
        }
        add(R.drawable.ic_dark, "หน้ามืด") { stage.setDark(true) }
        root.addView(rail, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT))
        root.addView(stage, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        // แถบปุ่มหลบให้ตอนเต็มจอ แตะวิดีโอด้วยปุ่มย้อนกลับของเครื่อง หรือปุ่มลอยเพื่อออก
        val exit = ImageView(this).apply {
            setImageResource(R.drawable.ic_back)
            contentDescription = "ออกจากเต็มจอ"
            background = card()
            alpha = 0.6f
            setPadding(dp(12), dp(12), dp(12), dp(12))
            visibility = View.GONE
            setOnClickListener { stage.back() }
        }
        stage.onModeChanged = {
            rail.visibility = if (stage.cinema || stage.dark) View.GONE else View.VISIBLE
            exit.visibility = if (stage.cinema && !stage.dark) View.VISIBLE else View.GONE
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = if (!stage.dark) 0 else
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
        }
        val frame = FrameLayout(this)
        frame.addView(root)
        frame.addView(exit, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.TOP or Gravity.START).apply { setMargins(dp(12), dp(12), 0, 0) })
        setContentView(frame)
        intent.getStringExtra(EXTRA_URL)?.let(Links::normalize)?.let(stage::open)
    }

    override fun onStop() {
        stage.pause()
        super.onStop()
    }

    override fun onDestroy() {
        stage.destroy()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (!stage.back()) finish()
    }

    companion object { const val EXTRA_URL = "url" }
}
