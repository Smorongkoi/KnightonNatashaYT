package com.knightonnatasha.yt

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class Shortcut(val title: String, val url: String)
data class Watched(val title: String, val url: String, val seconds: Int)

/** ข้อมูลทั้งหมดอยู่ในเครื่อง ไม่ส่งออกไปไหน */
class Store(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("store", Context.MODE_PRIVATE)

    var shortcuts: List<Shortcut>
        get() {
            val raw = prefs.getString("shortcuts", null) ?: return DEFAULTS
            return runCatching {
                val a = JSONArray(raw)
                (0 until a.length()).map { a.getJSONObject(it) }.map { Shortcut(it.getString("t"), it.getString("u")) }
            }.getOrDefault(DEFAULTS)
        }
        set(value) {
            val a = JSONArray()
            value.take(MAX).forEach { a.put(JSONObject().put("t", it.title).put("u", it.url)) }
            prefs.edit().putString("shortcuts", a.toString()).apply()
        }

    fun add(s: Shortcut) {
        shortcuts = shortcuts.filter { it.url != s.url } + s
    }

    var watched: Watched?
        get() = prefs.getString("w_url", null)?.let {
            Watched(prefs.getString("w_title", null) ?: it, it, prefs.getInt("w_pos", 0))
        }
        set(v) {
            prefs.edit().putString("w_url", v?.url).putString("w_title", v?.title).putInt("w_pos", v?.seconds ?: 0).apply()
        }

    /** เคยกดติดตั้งซ้ำแล้ว ใช้บอกทางเลือกถัดไปเมื่อเครื่องไม่ยอมบันทึก */
    var carInstallTried: Boolean
        get() = prefs.getBoolean("car_install_tried", false)
        set(v) = prefs.edit().putBoolean("car_install_tried", v).apply()

    var eq: EqSettings
        get() = EqSettings.decode(prefs.getString("eq", null))
        set(v) = prefs.edit().putString("eq", v.encode()).apply()

    companion object {
        const val MAX = 100
        val DEFAULTS = listOf(
            Shortcut("YouTube", Links.YOUTUBE),
            Shortcut("YouTube Music", "https://music.youtube.com/"),
            Shortcut("ข่าวสด", Links.YOUTUBE + "results?search_query=%E0%B8%82%E0%B9%88%E0%B8%B2%E0%B8%A7+live"),
            Shortcut("เพลงฟังตอนขับรถ", Links.YOUTUBE + "results?search_query=%E0%B9%80%E0%B8%9E%E0%B8%A5%E0%B8%87%E0%B8%9F%E0%B8%B1%E0%B8%87%E0%B8%95%E0%B8%AD%E0%B8%99%E0%B8%82%E0%B8%B1%E0%B8%9A%E0%B8%A3%E0%B8%96"),
        )
    }
}
