package com.knightonnatasha.yt

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarIcon
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.OnClickListener
import androidx.car.app.model.ParkedOnlyOnClickListener
import androidx.car.app.model.Row
import androidx.car.app.model.SearchTemplate
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.core.graphics.drawable.IconCompat

private fun CarContext.icon(res: Int) = CarIcon.Builder(IconCompat.createWithResource(this, res)).build()

private fun CarContext.action(res: Int, onClick: () -> Unit) =
    Action.Builder().setIcon(icon(res)).setOnClickListener(OnClickListener { onClick() }).build()

class MainScreen(carContext: CarContext, private val car: CarController) : Screen(carContext) {
    override fun onGetTemplate(): Template {
        val play = carContext.action(if (car.playing) R.drawable.ic_pause else R.drawable.ic_play) { car.togglePlay() }
        val dark = carContext.action(R.drawable.ic_dark) { car.toggleDark() }
        val strip = ActionStrip.Builder()
        if (car.dark) {
            // หน้ามืด: เหลือปุ่มของระบบให้น้อยที่สุด ปุ่มควบคุมอยู่บนจอดำแล้ว
            return NavigationTemplate.Builder().setActionStrip(strip.addAction(dark).build())
                .setMapActionStrip(ActionStrip.Builder().addAction(Action.PAN).build()).build()
        }
        if (car.locked) {
            // Android Auto เป็นผู้ตรวจว่ารถจอดอยู่ ถ้ารถวิ่ง ปุ่มนี้กดไม่ติด
            strip.addAction(
                Action.Builder().setTitle("จอดแล้ว เปิดภาพ").setIcon(carContext.icon(R.drawable.ic_parking))
                    .setOnClickListener(ParkedOnlyOnClickListener.create { car.confirmParked() }).build(),
            )
            strip.addAction(play)
            val map = ActionStrip.Builder().addAction(Action.PAN).addAction(dark).build()
            return NavigationTemplate.Builder().setActionStrip(strip.build()).setMapActionStrip(map).build()
        }
        strip.addAction(carContext.action(R.drawable.ic_home) { car.home() })
        strip.addAction(carContext.action(R.drawable.ic_search) { screenManager.push(SearchScreen(carContext, car)) })
        strip.addAction(carContext.action(R.drawable.ic_fullscreen) { car.toggleCinema() })
        strip.addAction(carContext.action(R.drawable.ic_tune) { screenManager.push(EqScreen(carContext, car)) })
        // ต้องมี PAN ไม่เช่นนั้น Android Auto จะไม่ส่งการแตะและเลื่อนมาให้
        val map = ActionStrip.Builder()
            .addAction(Action.PAN)
            .addAction(carContext.action(R.drawable.ic_back) { car.back() })
            .addAction(play)
            .addAction(dark)
            .build()
        return NavigationTemplate.Builder().setActionStrip(strip.build()).setMapActionStrip(map).build()
    }
}

class SearchScreen(carContext: CarContext, private val car: CarController) : Screen(carContext) {
    override fun onGetTemplate(): Template = SearchTemplate.Builder(object : SearchTemplate.SearchCallback {
        override fun onSearchSubmitted(searchText: String) {
            val url = Links.fromInput(searchText) ?: return
            car.open(url)
            screenManager.popToRoot()
        }
    }).setSearchHint("ค้นหาใน YouTube หรือใส่ที่อยู่เว็บ").setHeaderAction(Action.BACK).setShowKeyboardByDefault(true).build()
}

class EqScreen(carContext: CarContext, private val car: CarController) : Screen(carContext) {
    override fun onGetTemplate(): Template {
        val now = car.eq
        val list = ItemList.Builder()
        // จอรถบางรุ่นแสดงได้ 6 แถว
        EqSettings.PRESETS.take(6).forEach { p ->
            list.addItem(
                Row.Builder().setTitle(if (p == now) "✓ ${p.name}" else p.name)
                    .setOnClickListener { car.setEq(p); screenManager.pop() }.build(),
            )
        }
        return ListTemplate.Builder().setTitle("ปรับเสียง · ตอนนี้: ${now.name}").setHeaderAction(Action.BACK)
            .setSingleList(list.build()).build()
    }
}
