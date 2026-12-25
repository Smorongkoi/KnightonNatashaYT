package com.knightonnatasha.yt

import android.annotation.SuppressLint
import android.app.Activity
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import com.knightonnatasha.yt.Ui.card
import com.knightonnatasha.yt.Ui.dp

/** แถบปุ่มด้านซ้ายกับพื้นที่แสดงผล ใช้ทั้งบนมือถือและจอรถของรุ่น parked */
@SuppressLint("ViewConstructor")
class StageFrame(
    private val activity: Activity,
    content: View,
    private val stage: () -> Stage?,
    private val onBack: () -> Unit,
    onSearch: (() -> Unit)? = null,
    /** ซ่อนแถบระบบไว้ตลอด ใช้กับจอคู่บนมือถือที่ต้องการพื้นที่ภาพมากที่สุด */
    private val immersive: Boolean = false,
) : FrameLayout(activity) {
    private val rail = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
    }
    // แถบปุ่มหลบให้ตอนเต็มจอ เหลือปุ่มลอยเพื่อออก
    private val exit = icon(R.drawable.ic_back, "ออกจากเต็มจอ") { onBack() }.apply { alpha = 0.6f; visibility = View.GONE }

    init {
        add(R.drawable.ic_home, "หน้าแรก") { stage()?.showHome() }
        add(R.drawable.ic_back, "ย้อนกลับ") { onBack() }
        add(R.drawable.ic_play, "เล่นหรือพัก") { stage()?.togglePlay() }
        if (onSearch != null) add(R.drawable.ic_search, "ค้นหา", onSearch)
        add(R.drawable.ic_fullscreen, "เต็มจอ") { stage()?.toggleCinema() }
        add(R.drawable.ic_tune, "ปรับเสียง") {
            val store = Store(activity)
            val i = EqSettings.PRESETS.indexOfFirst { it.name == store.eq.name }
            val next = EqSettings.PRESETS[(i + 1) % EqSettings.PRESETS.size]
            store.eq = next
            stage()?.applyEq()
            Toast.makeText(activity, "เสียง: ${next.name}", Toast.LENGTH_SHORT).show()
        }
        add(R.drawable.ic_dark, "หน้ามืด") { stage()?.setDark(true) }
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Ui.BG)
            fitsSystemWindows = true
            addView(rail, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT))
            addView(content, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        }
        addView(root)
        addView(exit, LayoutParams(dp(48), dp(48), Gravity.TOP or Gravity.START).apply { setMargins(dp(12), dp(12), 0, 0) })
    }

    /** เรียกเมื่อโหมดของ Stage เปลี่ยน */
    fun refresh() {
        val cinema = stage()?.cinema == true
        val dark = stage()?.dark == true
        rail.visibility = if (cinema || dark) View.GONE else View.VISIBLE
        exit.visibility = if (cinema && !dark) View.VISIBLE else View.GONE
        @Suppress("DEPRECATION")
        activity.window.decorView.systemUiVisibility = if (!dark && !immersive) 0 else
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
    }

    // แบ่งความสูงเท่ากัน ปุ่มจึงไม่ตกขอบบนจอรถที่เตี้ย
    private fun add(icon: Int, name: String, action: () -> Unit) = rail.addView(icon(icon, name, action),
        LinearLayout.LayoutParams(dp(52), 0, 1f).apply { setMargins(dp(6), dp(3), dp(6), dp(3)) })

    private fun icon(icon: Int, name: String, action: () -> Unit) = ImageView(activity).apply {
        setImageResource(icon)
        contentDescription = name
        background = activity.card()
        setPadding(dp(12), dp(12), dp(12), dp(12))
        setOnClickListener { action() }
    }

    private fun dp(v: Int) = activity.dp(v)
}
