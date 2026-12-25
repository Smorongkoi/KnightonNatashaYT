package com.knightonnatasha.yt

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.car.app.CarContext
import androidx.car.app.hardware.CarHardwareManager
import androidx.car.app.hardware.common.CarValue
import androidx.car.app.hardware.common.OnCarDataAvailableListener
import androidx.car.app.hardware.info.Speed
import kotlin.math.abs

/** ป้อนความเร็วจากตัวรถ (ถ้ารถส่งให้) และ GPS มือถือ เข้า [DriveGate] ตำแหน่งไม่ถูกบันทึกหรือส่งออก */
class SpeedSource(private val car: CarContext, private val gate: DriveGate) : LocationListener {
    private val locations = car.getSystemService(LocationManager::class.java)
    private var anchor: Location? = null
    private var carListening = false
    private val carSpeed = OnCarDataAvailableListener<Speed> { data ->
        val raw = data.rawSpeedMetersPerSecond
        val v = raw.value
        if (raw.status == CarValue.STATUS_SUCCESS && v != null) gate.onSpeed(abs(v) * 3.6f)
    }

    @SuppressLint("MissingPermission")
    fun start() {
        if (granted(Manifest.permission.ACCESS_FINE_LOCATION)) {
            for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
                runCatching { locations.requestLocationUpdates(p, 1000L, 0f, this, Looper.getMainLooper()) }
            }
        }
        if (granted(CAR_SPEED)) {
            runCatching {
                car.getCarService(CarHardwareManager::class.java).carInfo.addSpeedListener(car.mainExecutor, carSpeed)
                carListening = true
            }
        }
    }

    fun stop() {
        locations.removeUpdates(this)
        if (carListening) runCatching {
            car.getCarService(CarHardwareManager::class.java).carInfo.removeSpeedListener(carSpeed)
        }
        carListening = false
    }

    override fun onLocationChanged(l: Location) {
        if (!l.hasAccuracy() || l.accuracy > 40f) return
        if (l.provider == LocationManager.GPS_PROVIDER && l.hasSpeed()) gate.onSpeed(l.speed * 3.6f)
        val from = anchor
        if (gate.locked || from == null) anchor = l
        else if (from.distanceTo(l) > 100f + l.accuracy) { gate.onMovedAway(); anchor = l }
    }

    // Android 9–10 เรียกเมธอดเหล่านี้จริง ถ้าไม่มีจะล่ม
    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    override fun onProviderEnabled(provider: String) = Unit
    override fun onProviderDisabled(provider: String) = Unit

    private fun granted(p: String) = car.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    companion object { const val CAR_SPEED = "com.google.android.gms.permission.CAR_SPEED" }
}
