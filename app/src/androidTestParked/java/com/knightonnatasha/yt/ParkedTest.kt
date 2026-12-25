package com.knightonnatasha.yt

import android.accessibilityservice.AccessibilityService
import android.app.ActivityManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.media.ImageReader
import android.os.Bundle
import android.os.SystemClock
import android.util.Base64
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

/** จำลองลำดับจริงบนรถ: จอดดูสองจอ → รถวิ่ง Android Auto ปิดหน้าบนจอรถ มือถือดูต่อ → จอดแล้วเปิดใหม่ → รถวิ่งอีกครั้ง สั่งงานจากหน้าจริงบนมือถือ → ปิดแอพ */
@RunWith(AndroidJUnit4::class)
class ParkedTest {
    private val ins = InstrumentationRegistry.getInstrumentation()
    private val ctx = ins.targetContext
    private val phone = ImageReader.newInstance(W, H, PixelFormat.RGBA_8888, 3)
    private var last: Bitmap? = null

    private fun <T> onMain(block: () -> T): T {
        var r: Result<T>? = null
        ins.runOnMainSync { r = runCatching(block) }
        return r!!.getOrThrow()
    }

    private fun save(name: String, b: Bitmap?) {
        val dir = File(ctx.getExternalFilesDir(null), "shots").apply { mkdirs() }
        b?.let { File(dir, "$name.png").outputStream().use { o -> it.compress(Bitmap.CompressFormat.PNG, 100, o) } }
    }

    private fun waitFor(what: String, ms: Long = 20_000, ok: () -> Boolean) {
        val end = SystemClock.uptimeMillis() + ms
        while (SystemClock.uptimeMillis() < end) { if (ok()) return; SystemClock.sleep(200) }
        save("parked-fail-screen", ins.uiAutomation.takeScreenshot()); save("parked-fail-phone", last)
        fail("หมดเวลา: $what")
    }

    private fun phoneRed(): Boolean {
        phone.acquireLatestImage()?.use { img ->
            val p = img.planes[0]
            last = Bitmap.createBitmap(p.rowStride / p.pixelStride, H, Bitmap.Config.ARGB_8888).apply { copyPixelsFromBuffer(p.buffer) }
        }
        return last?.getPixel(W / 2, H / 2)?.let(::red) == true
    }

    private fun red(c: Int) = Color.red(c) > 185 && Color.green(c) < 70 && Color.blue(c) < 70
    private fun carRed(): Boolean = ins.uiAutomation.takeScreenshot()?.let { b ->
        red(b.copy(Bitmap.Config.ARGB_8888, false).getPixel(b.width / 2, b.height / 2))
    } == true

    /** ใช้ am start เพราะครั้งที่สองเป็นการเรียกหน้าเดิมกลับมา ซึ่ง startActivitySync รอไม่เจอ */
    private fun openCar() = ins.uiAutomation
        .executeShellCommand("am start -W -n ${ctx.packageName}/${CarActivity::class.java.name}").use { fd ->
            java.io.FileInputStream(fd.fileDescriptor).use { it.readBytes() }
        }

    private fun assertPlayingOn(what: String) {
        val a = onMain { ParkedSession.current!!.stage!!.playback }
        waitFor(what, 6000) { onMain { ParkedSession.current!!.stage!!.playback }.let { it.playing && it.pos != a.pos } }
    }

    /** หาปุ่มจากชื่อ รวมปุ่มที่ซ่อนอยู่ด้วย */
    private fun find(v: View, name: String): View? {
        if (v.contentDescription?.toString() == name) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i), name)?.let { return it }
        return null
    }

    /** หาในหน้าต่างหน้าสุดของแอพเรา ใช้กับกล่องค้นหา ซึ่งเป็นคนละหน้าต่างกับหน้าแอพ */
    private fun node(what: String, match: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo {
        fun walk(n: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
            if (n == null) return null
            if (n.packageName?.toString() == ctx.packageName && match(n)) return n
            for (i in 0 until n.childCount) walk(n.getChild(i))?.let { return it }
            return null
        }
        var found: AccessibilityNodeInfo? = null
        waitFor(what) {
            found = runCatching { walk(ins.uiAutomation.rootInActiveWindow) }.getOrNull()
            found != null
        }
        return found!!
    }

    @Suppress("DEPRECATION")
    private fun foreground() = ctx.getSystemService(ActivityManager::class.java).getRunningServices(50)
        .any { it.service.className.endsWith("PlayService") && it.foreground }

    @Test fun twoScreensThenDriveThenParkThenClose() {
        val url = serve()
        openCar()
        waitFor("ตัวเล่นพร้อม") { onMain { CarLink.current?.screenSize != null } }
        onMain { CarLink.current!!.open(url) }
        SystemClock.sleep(3000)
        onMain { ParkedSession.current!!.stage!!.play() }
        waitFor("วิดีโอเล่น") { onMain { ParkedSession.current!!.stage!!.playback.playing } }
        onMain { ParkedSession.current!!.stage!!.toggleCinema() }
        waitFor("ภาพบนจอรถ") { carRed() }
        onMain { CarLink.current!!.showOnPhone(phone.surface, W, H) }
        waitFor("ภาพบนมือถือ") { phoneRed() }
        save("parked-car", ins.uiAutomation.takeScreenshot()); save("parked-phone", last)
        assertTrue("บริการเล่นเสียงต้องทำงานอยู่", foreground())

        // รถวิ่ง: หน้าบนจอรถถูกปิด จอรถต้องไม่มีภาพของเรา เสียงเล่นต่อ และมือถือของผู้โดยสารยังได้ภาพสด
        ins.uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
        waitFor("จอรถไม่มีภาพของเราแล้ว", 10_000) { onMain { !ParkedSession.current!!.onCar } }
        SystemClock.sleep(15_000)
        assertPlayingOn("เสียงเล่นต่อหลังปิดหน้า")
        assertFalse(onMain { ParkedSession.current!!.onCar })
        onMain { ParkedSession.current!!.stage!!.setDark(true) }
        waitFor("มือถือได้ภาพสด: หน้ามืด") { !phoneRed() }
        onMain { ParkedSession.current!!.stage!!.setDark(false) }
        waitFor("มือถือได้ภาพสด: วิดีโอ") { phoneRed() }
        save("parked-driving", last)
        // ปุ่มย้อนกลับของมือถือออกจากเต็มจอได้
        assertTrue(onMain { CarLink.current!!.backFromPhone() })
        waitFor("ออกจากเต็มจอจากมือถือ") { onMain { !ParkedSession.current!!.stage!!.cinema } }
        onMain { ParkedSession.current!!.stage!!.toggleCinema() }

        // จอดแล้วเปิดใหม่: เล่นต่อจากเดิม ไม่โหลดใหม่
        openCar()
        waitFor("ภาพกลับมาบนจอรถ") { carRed() }
        waitFor("มือถือยังมีภาพ") { phoneRed() }
        assertPlayingOn("ยังเล่นอยู่")

        // รถวิ่งอีกครั้ง คราวนี้เปิดหน้าจริงบนมือถือ: ต้องเห็นภาพ และสั่งงานได้ครบโดยไม่มีจอรถ
        ins.uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
        waitFor("จอรถปิดอีกครั้ง", 10_000) { onMain { !ParkedSession.current!!.onCar } }
        val mirror = ins.startActivitySync(Intent(ctx, MirrorActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        fun shown(name: String) = onMain { find(mirror.window.decorView, name)!!.isShown }
        fun press(name: String) = onMain { find(mirror.window.decorView, name)!!.performClick() }
        fun stage() = ParkedSession.current!!.stage!!
        waitFor("ภาพบนหน้าจอมือถือจริง") { carRed() }
        save("parked-mirror", ins.uiAutomation.takeScreenshot())
        assertFalse("ตอนเต็มจอ แถบปุ่มต้องหลบ", shown("เล่นหรือพัก"))
        press("ออกจากเต็มจอ")
        waitFor("ออกจากเต็มจอด้วยปุ่มบนมือถือ") { onMain { !stage().cinema } && shown("เล่นหรือพัก") }
        SystemClock.sleep(1500)
        save("parked-mirror-rail", ins.uiAutomation.takeScreenshot())
        press("เล่นหรือพัก")
        waitFor("พักจากมือถือ") { onMain { !stage().playback.playing } }
        press("เล่นหรือพัก")
        waitFor("เล่นต่อจากมือถือ") { onMain { stage().playback.playing } }

        // ค้นหาจากมือถือ: พิมพ์ในกล่องของแอพ แล้วคำค้นต้องไปถึงตัวเล่น (ดักไว้ที่ปลายทาง หน้าทดสอบจึงไม่ถูกเปลี่ยน)
        val real = onMain { CarLink.current!! }
        val asked = AtomicReference<String?>()
        onMain { CarLink.current = object : CarScreen by real { override fun open(url: String) = asked.set(url) } }
        press("ค้นหา")
        assertTrue(node("ช่องค้นหา") { it.className?.toString() == "android.widget.EditText" }.performAction(
            AccessibilityNodeInfo.ACTION_SET_TEXT,
            Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "เพลงเด็ก") },
        ))
        assertTrue(node("ปุ่มค้นหา") { it.className?.toString() == "android.widget.Button" && it.text?.toString() == "ค้นหา" }
            .performAction(AccessibilityNodeInfo.ACTION_CLICK))
        waitFor("คำค้นจากมือถือไปถึงตัวเล่น") { asked.get() == Links.fromInput("เพลงเด็ก") }
        onMain { CarLink.current = real }

        press("เต็มจอ")
        waitFor("เต็มจอจากมือถือ") { onMain { stage().cinema } && carRed() }

        // ปิดแอพ: บริการเล่นเสียงหยุด และหน้าบนมือถือปิดตาม
        onMain { ParkedSession.current!!.close() }
        waitFor("ปิดแล้วไม่เหลือบริการ") { !foreground() && onMain { CarLink.current == null } }
        waitFor("หน้าบนมือถือปิดตาม") { mirror.isFinishing }
        phone.close()
    }

    private fun serve(): String {
        val mp4 = Base64.encodeToString(ins.context.assets.open("red.mp4").readBytes(), Base64.NO_WRAP)
        val body = """<!doctype html><meta name=viewport content="width=device-width"><title>T</title>
            <body style="margin:0;background:#fff"><video id=v loop playsinline style="width:200px;height:100px"
            src="data:video/mp4;base64,$mp4"></video>""".toByteArray()
        val server = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) {
            while (true) server.accept().use { s ->
                val input = s.getInputStream().bufferedReader()
                while (!input.readLine().isNullOrEmpty()) Unit
                s.getOutputStream().apply {
                    write("HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
                    write(body); flush()
                }
            }
        }
        return "http://127.0.0.1:${server.localPort}/"
    }

    private companion object { const val W = 640; const val H = 480 }
}
