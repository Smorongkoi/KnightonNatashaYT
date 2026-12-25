package com.knightonnatasha.yt

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.media.app.NotificationCompat.MediaStyle

/** ให้ระบบไม่หยุดเสียงเมื่อหน้าบนจอรถถูกปิด และมีปุ่มปิดในการแจ้งเตือน */
class PlayService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "กำลังเล่น", NotificationManager.IMPORTANCE_LOW))
        val session = ParkedSession.current
        val b = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_play)
            .setContentTitle(getString(R.string.app_name))
            .setContentText("เปิดอยู่บนจอรถ")
            .addAction(R.drawable.ic_pause, "เล่น/พัก", action(TOGGLE))
            .addAction(R.drawable.ic_back, "ปิด", action(CLOSE))
        if (session != null) b.setStyle(MediaStyle().setMediaSession(session.media.token).setShowActionsInCompactView(0, 1))
        // ต้องเรียกทุกครั้งหลัง startForegroundService แม้กำลังจะปิด
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, b.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(1, b.build())
        when {
            session == null -> stopSelf()
            intent?.action == TOGGLE -> session.stage?.togglePlay()
            intent?.action == CLOSE -> session.close()
        }
        return START_NOT_STICKY
    }

    private fun action(name: String) = PendingIntent.getService(
        this, name.hashCode(), Intent(this, PlayService::class.java).setAction(name), PendingIntent.FLAG_IMMUTABLE)

    private companion object {
        const val CHANNEL = "play"
        const val TOGGLE = "toggle"
        const val CLOSE = "close"
    }
}
