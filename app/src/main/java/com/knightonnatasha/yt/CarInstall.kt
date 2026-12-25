package com.knightonnatasha.yt

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File

/**
 * Android Auto แสดงแอพ Car App Library เฉพาะที่ระบบบันทึกผู้ติดตั้งเป็น Play Store
 * จึงเปิดตัวติดตั้งของมือถือให้ลง APK ชุดเดิมของเราทับ พร้อมขอให้บันทึกค่านั้น
 * ผู้ใช้เป็นคนกดยืนยันในหน้าของระบบเอง ข้อมูลในแอพไม่หาย
 */
object CarInstall {
    private const val PLAY_STORE = "com.android.vending"

    fun ready(context: Context): Boolean = runCatching {
        @Suppress("DEPRECATION") context.packageManager.getInstallerPackageName(context.packageName)
    }.getOrNull() == PLAY_STORE

    /** หน้าอนุญาตให้แอพนี้ติดตั้งแอพได้ */
    fun permissionIntent(context: Context) =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", context.packageName, null))

    /** คัดลอก APK ของตัวเอง เรียกนอก main thread */
    fun prepare(context: Context): Uri {
        val dir = File(context.cacheDir, "self").apply { mkdirs() }
        val apk = File(dir, "KnightonNatashaYT.apk")
        File(context.applicationInfo.sourceDir).copyTo(apk, overwrite = true)
        return FileProvider.getUriForFile(context, context.packageName + ".files", apk)
    }

    fun launch(activity: Activity, apk: Uri, requestCode: Int) {
        @Suppress("DEPRECATION")
        val intent = Intent(Intent.ACTION_INSTALL_PACKAGE)
            .setDataAndType(apk, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .putExtra(Intent.EXTRA_INSTALLER_PACKAGE_NAME, PLAY_STORE)
            .putExtra(Intent.EXTRA_RETURN_RESULT, true)
        activity.startActivityForResult(intent, requestCode)
    }
}
