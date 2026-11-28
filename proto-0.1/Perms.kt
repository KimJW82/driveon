package com.jw.driveon

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

/** 필요한 허용 목록과 상태 */
enum class Perm(val title: String, val why: String, val required: Boolean) {
    OVERLAY("다른 앱 위에 표시", "화면이 꺼져 있어도 앱을 띄워요", true),
    BATTERY("배터리 사용 제한 없음", "폰이 드라이브온을 잠재우지 않게 해요", true),
    NOTIFY("알림", "대기 중임을 상단에 작게 표시해요", true),
    ACCESS("켰던 앱만 깔끔하게 끄기", "접근성 권한 · 화면 내용은 저장하지 않아요", false);
}

object Perms {
    fun applicable(): List<Perm> = Perm.entries.filter { it != Perm.NOTIFY || Build.VERSION.SDK_INT >= 33 }

    fun granted(c: Context, p: Perm): Boolean = when (p) {
        Perm.OVERLAY -> Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(c)
        Perm.BATTERY -> Build.VERSION.SDK_INT < 23 || c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)
        Perm.NOTIFY -> Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        Perm.ACCESS -> accessibilityOn(c)
    }

    fun missingRequired(c: Context): List<Perm> = applicable().filter { it.required && !granted(c, it) }

    fun accessibilityOn(c: Context): Boolean {
        val want = ComponentName(c, CloseAccessibilityService::class.java).flattenToString()
        val list = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        return list.split(':').any { it.equals(want, ignoreCase = true) }
    }

    /** 해당 허용을 켜는 설정 화면 (알림은 런타임 요청이라 null) */
    fun settingsIntent(c: Context, p: Perm): Intent? = when (p) {
        Perm.OVERLAY -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${c.packageName}"))
        Perm.BATTERY -> Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${c.packageName}"))
        Perm.NOTIFY -> null
        Perm.ACCESS -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
    }

    fun appDetails(c: Context) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${c.packageName}"))

    fun isSamsung() = Build.MANUFACTURER.equals("samsung", ignoreCase = true)
}
