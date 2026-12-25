package com.knightonnatasha.yt

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

/** จัดการลิงก์และคำค้น ไม่พึ่ง Android จึงทดสอบได้ตรง ๆ */
object Links {
    const val YOUTUBE = "https://m.youtube.com/"

    private val hostLike = Regex("""^[\w-]+(\.[\w-]+)+([:/?#].*)?$""")
    private val urlInText = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)

    /** ลิงก์ → เปิดตรง, ข้อความ → ค้นใน YouTube */
    fun fromInput(raw: String): String? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        if (text.startsWith("http://", true) || text.startsWith("https://", true)) return normalize(text)
        if (!text.contains(' ') && hostLike.matches(text)) return normalize("https://$text")
        return YOUTUBE + "results?search_query=" + URLEncoder.encode(text, "UTF-8")
    }

    /** ดึงลิงก์จากข้อความที่แชร์มาจากแอพอื่น */
    fun fromShared(text: String?): String? =
        text?.let { urlInText.find(it)?.value }?.let(::normalize)

    fun normalize(url: String): String? {
        val https = url.trim().replaceFirst(Regex("^http://", RegexOption.IGNORE_CASE), "https://")
        val uri = runCatching { URI(https) }.getOrNull() ?: return null
        val host = uri.host?.lowercase() ?: return null
        if (!uri.scheme.equals("https", true)) return null
        val id = when {
            host == "youtu.be" -> uri.path?.trim('/')
            isYouTube(host) && uri.path == "/watch" -> query(uri, "v")
            isYouTube(host) && uri.path.orEmpty().startsWith("/live/") -> uri.path.removePrefix("/live/").trim('/')
            else -> null
        }
        if (id.isNullOrEmpty() || host == "music.youtube.com") return https
        val extra = listOf("list", "t").mapNotNull { k -> query(uri, k)?.let { "&$k=" + enc(it) } }
        return YOUTUBE + "watch?v=" + enc(id) + extra.joinToString("")
    }

    /** ลิงก์สำหรับดูต่อจากวินาทีที่ค้างไว้ */
    fun resume(url: String, seconds: Int): String {
        val uri = runCatching { URI(url) }.getOrNull() ?: return url
        if (seconds < 5 || !isYouTube(uri.host.orEmpty()) || uri.path != "/watch") return url
        val kept = uri.rawQuery.orEmpty().split('&').filter { it.isNotEmpty() && !it.startsWith("t=") }
        return "https://${uri.host}/watch?" + (kept + "t=${seconds}s").joinToString("&")
    }

    fun isYouTube(host: String) = host == "youtube.com" || host.endsWith(".youtube.com")

    fun hostLabel(url: String): String =
        runCatching { URI(url).host }.getOrNull()?.removePrefix("www.")?.removePrefix("m.") ?: url

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun query(uri: URI, key: String): String? = uri.rawQuery?.split('&')
        ?.firstOrNull { it.startsWith("$key=") }
        ?.let { runCatching { URLDecoder.decode(it.substringAfter('='), "UTF-8") }.getOrNull() }
}
