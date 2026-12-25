package com.knightonnatasha.yt

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Toast
import com.knightonnatasha.yt.Ui.addGap
import com.knightonnatasha.yt.Ui.button
import com.knightonnatasha.yt.Ui.card
import com.knightonnatasha.yt.Ui.column
import com.knightonnatasha.yt.Ui.dp
import com.knightonnatasha.yt.Ui.label
import com.knightonnatasha.yt.Ui.row

/** หน้าจัดการบนมือถือ */
class MainActivity : Activity() {
    private lateinit var store: Store
    private lateinit var content: LinearLayout
    private val isCar = BuildConfig.FLAVOR == "car"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        content = column(20)
        setContentView(ScrollView(this).apply {
            setBackgroundColor(Ui.BG)
            fitsSystemWindows = true
            addView(content)
        })
        if (savedInstanceState == null) handleShare(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    /** เสียบสายแล้วเปิดบนจอรถขณะหน้านี้อยู่: เปิดจอคู่ให้เอง ครั้งเดียวต่อการเชื่อมต่อ */
    private val onSession: () -> Unit = {
        render()
        val car = CarSession.current
        if (car?.screenSize != null && mirrored !== car) mirror()
    }

    override fun onResume() {
        super.onResume()
        CarSession.listeners += onSession
        onSession()
    }

    override fun onPause() {
        CarSession.listeners -= onSession
        super.onPause()
    }

    private fun mirror() {
        mirrored = CarSession.current
        startActivity(Intent(this, MirrorActivity::class.java))
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        render()
        if (!locationReady() && !shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        }
    }

    private fun locationReady() =
        checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun render() {
        content.removeAllViews()
        content.addGap(label("KnightonNatashaYT", 26f, bold = true))
        content.addGap(label("เวอร์ชัน ${BuildConfig.VERSION_NAME}", 14f, Ui.MUTED), 2)

        if (isCar) {
            section("สถานะ")
            info(if (CarSession.current != null) "● เชื่อมต่อจอรถอยู่" else "○ ยังไม่ได้เปิดบนจอรถ")
            if (CarSession.current?.screenSize != null) {
                content.addGap(button("แสดงภาพเดียวกับจอรถ", true) { mirror() }, 8)
            }
            info(if (installedForCar()) "● การติดตั้งพร้อมสำหรับ Android Auto" else
                "▲ Android Auto อาจไม่แสดงแอพนี้ เพราะไม่ได้ติดตั้งด้วยสคริปต์ install.ps1 (ดูคู่มือใน GitHub)")
            if (locationReady()) info("● ตรวจการจอดด้วย GPS ได้") else {
                info("▲ ต้องอนุญาตตำแหน่งแบบ “แน่นอน” เพื่อรู้ว่ารถจอดหรือวิ่ง ตำแหน่งไม่ถูกบันทึกหรือส่งออก")
                content.addGap(button("อนุญาตตำแหน่ง", true) {
                    requestPermissions(arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION, SpeedSource.CAR_SPEED,
                    ), 1)
                }, 8)
            }
        }

        section("ทางลัดบนจอรถ")
        store.shortcuts.forEachIndexed { i, s ->
            content.addGap(column(14).apply {
                background = card()
                isClickable = true
                addView(label(s.title, 17f, bold = true))
                addView(label(Links.hostLabel(s.url), 13f, Ui.MUTED))
                setOnClickListener { shortcutMenu(i, s) }
            }, 8)
        }
        content.addGap(button("+ เพิ่มทางลัด") { edit(null, Shortcut("", "")) }, 8)

        section("เสียง")
        content.addGap(button("ปรับเสียง (EQ): ${store.eq.name}") { choosePreset() }, 4)

        section("เว็บไซต์")
        content.addGap(button("เปิดบนมือถือ") { browse(null) }, 4)
        content.addGap(button("กดข้ามโฆษณาให้อัตโนมัติ: ${if (store.autoSkipAds) "เปิด" else "ปิด"}") {
            store.autoSkipAds = !store.autoSkipAds
            render()
        }, 8)
    }

    private fun section(title: String) = content.addGap(label(title, 14f, Ui.ACCENT, true), 24)
    private fun info(text: String) = content.addGap(label(text, 15f), 6)

    private fun installedForCar() = runCatching {
        @Suppress("DEPRECATION") packageManager.getInstallerPackageName(packageName)
    }.getOrNull() == "com.android.vending"

    private fun browse(url: String?) =
        startActivity(Intent(this, BrowserActivity::class.java).putExtra(BrowserActivity.EXTRA_URL, url))

    private fun openInCar(url: String) {
        CarSession.current?.open(url)
        toast("ส่งไปจอรถแล้ว")
    }

    private fun shortcutMenu(index: Int, s: Shortcut) {
        val items = buildList<Pair<String, () -> Unit>> {
            if (CarSession.current != null) add("เปิดบนจอรถ" to { openInCar(s.url) })
            add("เปิดบนมือถือ" to { browse(s.url) })
            if (index > 0) add("ย้ายขึ้นบนสุด" to { store.shortcuts = listOf(s) + store.shortcuts.filter { it != s }; render() })
            add("แก้ไข" to { edit(index, s) })
            add("ลบ" to { store.shortcuts = store.shortcuts.filter { it != s }; render() })
        }
        AlertDialog.Builder(this).setTitle(s.title)
            .setItems(items.map { it.first }.toTypedArray()) { _, i -> items[i].second() }.show()
    }

    private fun edit(index: Int?, s: Shortcut) {
        val title = EditText(this).apply { hint = "ชื่อ"; setText(s.title); isSingleLine = true }
        val url = EditText(this).apply {
            hint = "ลิงก์ หรือคำค้นใน YouTube"
            setText(s.url)
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        }
        AlertDialog.Builder(this).setTitle(if (index == null) "เพิ่มทางลัด" else "แก้ไขทางลัด")
            .setView(column(20).apply { addView(title); addView(url) })
            .setNegativeButton("ยกเลิก", null)
            .setPositiveButton("บันทึก") { _, _ ->
                val link = Links.fromInput(url.text.toString())
                if (link == null) toast("ลิงก์ไม่ถูกต้อง") else {
                    val item = Shortcut(title.text.toString().trim().ifEmpty { Links.hostLabel(link) }, link)
                    if (index == null) store.add(item)
                    else store.shortcuts = store.shortcuts.mapIndexed { i, old -> if (i == index) item else old }
                    render()
                }
            }.show()
    }

    private fun handleShare(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val url = Links.fromShared(intent.getStringExtra(Intent.EXTRA_TEXT)) ?: return toast("ไม่พบลิงก์ในสิ่งที่แชร์มา")
        val name = intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty()
        val items = buildList<Pair<String, () -> Unit>> {
            if (CarSession.current != null) add("เปิดบนจอรถเลย" to { openInCar(url) })
            add("เก็บเป็นทางลัด" to { edit(null, Shortcut(name, url)) })
            add("เปิดบนมือถือ" to { browse(url) })
        }
        AlertDialog.Builder(this).setTitle(name.ifEmpty { Links.hostLabel(url) })
            .setItems(items.map { it.first }.toTypedArray()) { _, i -> items[i].second() }.show()
    }

    private fun choosePreset() {
        val names = EqSettings.PRESETS.map { it.name } + "ปรับเอง 10 ย่าน…"
        AlertDialog.Builder(this).setTitle("ปรับเสียง")
            .setItems(names.toTypedArray()) { _, i ->
                EqSettings.PRESETS.getOrNull(i)?.let(::saveEq) ?: customEq()
            }.show()
    }

    private fun customEq() {
        val start = store.eq
        val gains = start.gains.toMutableList()
        var boost = start.boost
        val box = column(20)
        fun slider(name: String, min: Int, value: Int, set: (Int) -> Unit) {
            val r = row()
            val text = label("$name  $value dB", 14f)
            r.addView(text, LinearLayout.LayoutParams(dp(120), LinearLayout.LayoutParams.WRAP_CONTENT))
            r.addGap(SeekBar(this).apply {
                max = EqSettings.LIMIT - min
                progress = value - min
                minimumHeight = dp(48)
                contentDescription = name
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(b: SeekBar, p: Int, user: Boolean) {
                        text.text = "$name  ${p + min} dB"
                        set(p + min)
                    }
                    override fun onStartTrackingTouch(b: SeekBar) = Unit
                    override fun onStopTrackingTouch(b: SeekBar) = Unit
                })
            }, 0, 1f)
            box.addGap(r)
        }
        EqSettings.BANDS.forEachIndexed { i, hz ->
            slider(if (hz >= 1000) "${hz / 1000} kHz" else "$hz Hz", -EqSettings.LIMIT, gains[i]) { gains[i] = it }
        }
        slider("ความดัง", 0, boost) { boost = it }
        AlertDialog.Builder(this).setTitle("ปรับเอง").setView(ScrollView(this).apply { addView(box) })
            .setNegativeButton("ยกเลิก", null)
            .setPositiveButton("บันทึก") { _, _ -> saveEq(EqSettings(EqSettings.CUSTOM, gains.toList(), boost)) }.show()
    }

    private fun saveEq(eq: EqSettings) {
        CarSession.current?.setEq(eq) ?: run { store.eq = eq }
        render()
    }

    private companion object {
        /** กันไม่ให้เด้งเข้าจอคู่ซ้ำหลังผู้ใช้กดออกมาเอง */
        var mirrored: CarSession? = null
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
}
