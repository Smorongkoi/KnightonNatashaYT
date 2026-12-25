package com.knightonnatasha.yt

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.media.ImageReader
import android.os.SystemClock
import android.util.Base64
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

/** จำลองจอรถด้วย Surface จริง แล้วตรวจภาพ การแตะ การเลื่อน และเสียงต่อเนื่องเมื่อสลับไปแผนที่ */
@RunWith(AndroidJUnit4::class)
class CarDisplayTest {
    private val ins = InstrumentationRegistry.getInstrumentation()
    private val ctx = ins.targetContext
    private lateinit var reader: ImageReader
    private lateinit var car: CarDisplay
    private var last: Bitmap? = null

    @Before fun setUp() {
        ctx.getSharedPreferences("store", 0).edit().clear().commit()
        reader = newReader()
        ins.runOnMainSync {
            car = CarDisplay(ctx, Store(ctx))
            assertTrue(car.attach(reader.surface, W, H, 160))
        }
        SystemClock.sleep(1500)
    }

    @After fun tearDown() {
        ins.runOnMainSync { car.release() }
        reader.close()
    }

    private fun newReader() = ImageReader.newInstance(W, H, PixelFormat.RGBA_8888, 3)

    private fun frame(): Bitmap {
        reader.acquireLatestImage()?.use { img ->
            val p = img.planes[0]
            val b = Bitmap.createBitmap(p.rowStride / p.pixelStride, H, Bitmap.Config.ARGB_8888)
            b.copyPixelsFromBuffer(p.buffer)
            last = b
        }
        return last ?: Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
    }

    private fun save(name: String) {
        val dir = File(ctx.getExternalFilesDir(null), "shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { frame().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun <T> onMain(block: () -> T): T {
        var r: Result<T>? = null
        ins.runOnMainSync { r = runCatching(block) }
        return r!!.getOrThrow()
    }

    private fun waitFor(what: String, ms: Long = 20_000, ok: () -> Boolean) {
        val end = SystemClock.uptimeMillis() + ms
        while (SystemClock.uptimeMillis() < end) { if (ok()) return; SystemClock.sleep(200) }
        save("fail"); fail("หมดเวลา: $what")
    }

    private fun near(c: Int, r: Int, g: Int, b: Int) =
        Math.abs(Color.red(c) - r) < 70 && Math.abs(Color.green(c) - g) < 70 && Math.abs(Color.blue(c) - b) < 70

    /** หน้าเว็บจากเซิร์ฟเวอร์ในเครื่องทดสอบ: แตะพื้นขาวเป็นเขียว มีวิดีโอสีแดง และเลื่อนได้ */
    private fun openTestPage() {
        val mp4 = Base64.encodeToString(ins.context.assets.open("red.mp4").readBytes(), Base64.NO_WRAP)
        val html = """<!doctype html><meta name=viewport content="width=device-width"><title>T</title>
            <body style="margin:0;height:3000px;background:#fff" onclick="document.body.style.background='#0f0'">
            <div style="transform:translateX(0)"><video id=v loop playsinline style="width:200px;height:100px"
              src="data:video/mp4;base64,$mp4"></video></div>
            <button id=s class="ytp-skip-ad-button" style="display:none;position:absolute;right:0;top:0"
              onclick="event.stopPropagation();if(event.isTrusted){this.style.display='none';window.n=(window.n||0)+1;document.title='SKIP'+n}">ข้าม</button>"""
        val body = html.toByteArray()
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
        onMain { car.stage!!.open("http://127.0.0.1:${server.localPort}/") }
        waitFor("หน้าเว็บขึ้นจอ") { near(frame().getPixel(600, 400), 255, 255, 255) }
    }

    @Test fun homeIsDrawn() {
        waitFor("หน้าแรกขึ้นจอ") {
            val b = frame()
            (0 until W step 8).map { b.getPixel(it, 120) }.toSet().size > 1
        }
        save("home")
    }

    @Test fun webTapScrollCinemaCoverAndBackground() {
        openTestPage()
        // เครื่องกระตุก 1.5 วินาทีทันทีหลังแตะ: ต้องยังเป็นการแตะ ไม่ใช่กดค้าง
        onMain { car.stage!!.tap(600f, 400f); SystemClock.sleep(1500) }
        waitFor("แตะแล้วหน้าเว็บตอบสนอง") { near(frame().getPixel(600, 400), 0, 255, 0) }

        onMain { car.stage!!.play() }
        waitFor("วิดีโอเล่น") { onMain { car.stage!!.playback.playing } }
        waitFor("วิดีโอสีแดง") { near(frame().getPixel(100, 50), 255, 0, 0) }
        save("page")

        onMain { car.stage!!.toggleCinema() }
        // วิดีโอ 2:1 บนจอ 800x480 เต็มความกว้าง จุดกลางล่างของจอต้องเป็นสีแดง
        waitFor("เต็มจอ") { near(frame().getPixel(700, 400), 255, 0, 0) }
        save("cinema")

        // โฆษณา: ปุ่มข้ามที่ยังไม่แสดงต้องไม่คลุมจอ พอแสดงแล้วแตะไกลจากตำแหน่งเดิมก็ต้องโดน และวิดีโอไม่พัก
        assertFalse(onMain { car.stage!!.skippable })
        showSkip()
        waitFor("ปุ่มข้ามคลุมจอ") { frame().getPixel(100, 400).let { Color.red(it) in 60..180 && Color.green(it) < 60 } }
        save("skip")
        onMain { car.stage!!.tap(100f, 400f) }
        waitFor("แตะแล้วข้าม") { onMain { car.stage!!.playback.title == "SKIP1" && !car.stage!!.skippable } }
        waitFor("ปุ่มหายไปหลังข้าม") { near(frame().getPixel(700, 400), 255, 0, 0) }
        assertPlayingOn("เล่นต่อหลังข้าม")

        // จอคู่: มือถือจอจัตุรัสต้องเห็นวิดีโอเดียวกันตรงกลาง มีขอบดำบนล่าง
        val phone = ImageReader.newInstance(480, 480, PixelFormat.RGBA_8888, 3)
        onMain { car.showOnPhone(phone.surface, 480, 480) }
        var shot: Bitmap? = null
        waitFor("ภาพเดียวกันบนมือถือ") {
            phone.acquireLatestImage()?.use { img ->
                val p = img.planes[0]
                shot = Bitmap.createBitmap(p.rowStride / p.pixelStride, 480, Bitmap.Config.ARGB_8888).apply { copyPixelsFromBuffer(p.buffer) }
            }
            shot?.let { near(it.getPixel(240, 240), 255, 0, 0) && near(it.getPixel(240, 20), 0, 0, 0) && near(it.getPixel(240, 460), 0, 0, 0) } == true
        }
        assertTrue("จอรถต้องยังแสดงอยู่", near(frame().getPixel(700, 400), 255, 0, 0))
        // แตะบนมือถือขณะเต็มจอ = พัก/เล่น
        fun phoneTap() = onMain {
            val t = SystemClock.uptimeMillis()
            for (a in listOf(android.view.MotionEvent.ACTION_DOWN, android.view.MotionEvent.ACTION_UP))
                android.view.MotionEvent.obtain(t, t, a, 400f, 240f, 0).let { car.stage!!.touchFromPhone(it); it.recycle() }
        }
        phoneTap()
        waitFor("แตะมือถือแล้วพัก") { onMain { !car.stage!!.playback.playing } }
        phoneTap()
        waitFor("แตะมือถือแล้วเล่น") { onMain { car.stage!!.playback.playing } }
        onMain { car.hideFromPhone() }
        phone.close()
        onMain { car.stage!!.toggleCinema() }
        waitFor("ออกจากเต็มจอ") { near(frame().getPixel(700, 400), 0, 255, 0) }

        onMain { car.stage!!.setCovered(true) }
        waitFor("ม่านบังภาพ") { near(frame().getPixel(100, 50), 11, 18, 32) }
        save("covered")
        assertPlayingOn("เสียงเล่นต่อหลังม่าน")

        // หน้ามืดขณะรถวิ่ง: จอดำ เสียงต่อ ปุ่มเล็กล่างจอทำงาน (ปุ่ม 52dp เว้นข้างละ 8dp รวม 4 ปุ่ม)
        onMain { car.stage!!.setDark(true) }
        waitFor("จอดำ") { frame().let { b ->
            // ดำสนิททั้งจอ ยกเว้นปุ่มแถวล่าง ซึ่งต้องมองเห็นครบ 4 ปุ่ม
            (0 until W step 10).all { x -> (0 until 400 step 10).all { y -> b.getPixel(x, y) == Color.BLACK } } &&
                listOf(298, 366, 434, 502).all { cx -> (cx - 12..cx + 12).any { x -> Color.red(b.getPixel(x, 446)) > 90 } }
        } }
        save("dark")
        assertPlayingOn("เสียงเล่นต่อในหน้ามืด")
        showSkip()
        SystemClock.sleep(500)
        save("dark-skip")
        onMain { car.stage!!.tap(100f, 100f) }
        waitFor("ข้ามจากหน้ามืด") { onMain { car.stage!!.playback.title == "SKIP2" && !car.stage!!.skippable } }
        assertPlayingOn("เล่นต่อหลังข้ามจากหน้ามืด")
        onMain { car.stage!!.tap(434f, 446f) }
        waitFor("ปุ่มพักในหน้ามืด") { onMain { !car.stage!!.playback.playing } }
        onMain { car.stage!!.tap(434f, 446f) }
        waitFor("ปุ่มเล่นในหน้ามืด") { onMain { car.stage!!.playback.playing } }
        onMain { car.stage!!.tap(298f, 446f) }
        waitFor("ปุ่มย้อนกลับออกจากหน้ามืด") { onMain { !car.stage!!.dark } }
        waitFor("ออกแล้วยังบังภาพขณะขับ") { near(frame().getPixel(100, 50), 11, 18, 32) }

        // ผู้ใช้สลับไปแผนที่: Surface หาย แต่เสียงต้องไม่หยุด
        onMain { car.detach() }
        SystemClock.sleep(3000)
        assertPlayingOn("เสียงเล่นต่อเมื่อไม่มี Surface")

        val old = reader
        reader = newReader()
        last = null
        onMain { assertFalse(car.attach(reader.surface, W, H, 160)); car.stage!!.setCovered(false) }
        old.close()
        waitFor("ภาพกลับมาบน Surface ใหม่") { near(frame().getPixel(100, 50), 255, 0, 0) }

        onMain { car.stage!!.scroll(0f, 300f) }
        waitFor("เลื่อนหน้า") { near(frame().getPixel(100, 50), 0, 255, 0) }
    }

    private fun showSkip() {
        onMain { car.stage!!.runForTest("document.getElementById('s').style.display='block'") }
        waitFor("รู้ว่าข้ามได้") { onMain { car.stage!!.skippable } }
    }

    private fun assertPlayingOn(what: String) {
        val a = onMain { car.stage!!.playback }
        waitFor(what, 6000) { onMain { car.stage!!.playback }.let { it.playing && it.pos != a.pos } }
    }

    /** ของจริงขึ้นกับอินเทอร์เน็ตและ YouTube จึงเก็บภาพและบันทึกผล ไม่ตัดสินผ่าน/ตก */
    @Test fun youtubeSnapshot() {
        onMain { car.stage!!.open(Links.YOUTUBE + "watch?v=aqz-KE-bpKQ") }
        SystemClock.sleep(25_000)
        save("youtube")
        Log.i("KNTEST", "youtube playback=" + onMain { car.stage!!.playback })
        onMain { car.stage!!.debugVideo { Log.i("KNTEST", "youtube video: $it") } }
        onMain { Store(ctx).eq = EqSettings.PRESETS[1]; car.stage!!.play() }
        SystemClock.sleep(5_000)
        val a = onMain { car.stage!!.playback }
        onMain { car.stage!!.toggleCinema() }
        SystemClock.sleep(4_000)
        save("youtube-cinema")
        onMain { car.stage!!.setDark(true) }
        val before = onMain { car.stage!!.playback.title }
        SystemClock.sleep(500)
        onMain { car.stage!!.tap(502f, 446f) }
        SystemClock.sleep(9_000)
        Log.i("KNTEST", "youtube next: $before -> " + onMain { car.stage!!.playback })
        Log.i("KNTEST", "youtube with eq $a -> " + onMain { car.stage!!.playback })
    }

    companion object { const val W = 800; const val H = 480 }
}
