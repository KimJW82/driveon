package kr.jwstudio.driveon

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
    BATTERY("배터리 사용 제한 없음", "폰이 DriveSwitch를 잠재우지 않게 해요", true),
    NOTIFY("알림", "대기 중임을 상단에 작게 표시해요", true),
    /** 샤오미·레드미·POCO 전용: 없으면 화면 밖에서 네비를 못 띄움 */
    MIUI_BG("백그라운드에서 새 창 표시", "샤오미폰 · 화면이 꺼져 있어도 네비를 띄워요", true),
    /** 샤오미 전용: 없으면 폰이 DriveSwitch를 멈춰 끄기가 안 됨 */
    MIUI_AUTO("자동 시작", "샤오미폰 · 폰이 DriveSwitch를 멈추지 않게 해요", true),
    ACCESS("켰던 앱만 깔끔하게 끄기", "접근성 권한 · 화면 내용은 저장하지 않아요", false);
}

object Perms {
    fun applicable(): List<Perm> = Perm.entries.filter {
        when (it) {
            Perm.NOTIFY -> Build.VERSION.SDK_INT >= 33
            Perm.MIUI_BG, Perm.MIUI_AUTO -> isXiaomi()
            else -> true
        }
    }

    fun granted(c: Context, p: Perm): Boolean = when (p) {
        Perm.OVERLAY -> Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(c)
        Perm.BATTERY -> Build.VERSION.SDK_INT < 23 || c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)
        Perm.NOTIFY -> Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        Perm.ACCESS -> accessibilityOn(c)
        Perm.MIUI_BG -> miuiOp(c, MIUI_BG_START) ?: Prefs.miuiOpened(c, p.name)
        Perm.MIUI_AUTO -> miuiOp(c, MIUI_AUTO_START) ?: Prefs.miuiOpened(c, p.name)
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
        Perm.MIUI_BG -> firstResolvable(c,
            Intent("miui.intent.action.APP_PERM_EDITOR")
                .setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
                .putExtra("extra_pkgname", c.packageName),
            Intent("miui.intent.action.APP_PERM_EDITOR").putExtra("extra_pkgname", c.packageName))
        // 자동 시작 목록 화면 (없으면 앱 정보)
        Perm.MIUI_AUTO -> firstResolvable(c,
            Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")))
    }

    private fun firstResolvable(c: Context, vararg list: Intent): Intent =
        list.firstOrNull { it.resolveActivity(c.packageManager) != null } ?: appDetails(c)

    const val MIUI_AUTO_START = 10008
    const val MIUI_BG_START = 10021

    fun isXiaomi(): Boolean = Build.MANUFACTURER.lowercase() in setOf("xiaomi", "redmi", "poco")

    /** 샤오미 전용 권한 상태: true 허용 / false 막힘 / null 알 수 없음 */
    fun miuiOp(c: Context, op: Int): Boolean? {
        if (!isXiaomi()) return true
        return try {
            val ops = c.getSystemService(android.app.AppOpsManager::class.java)
            val m = android.app.AppOpsManager::class.java.getMethod("checkOpNoThrow", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, String::class.java)
            (m.invoke(ops, op, android.os.Process.myUid(), c.packageName) as Int) == android.app.AppOpsManager.MODE_ALLOWED
        } catch (_: Throwable) { null }
    }

    fun appDetails(c: Context) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${c.packageName}"))

    fun isSamsung() = Build.MANUFACTURER.equals("samsung", ignoreCase = true)
}
