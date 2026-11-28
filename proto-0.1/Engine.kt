package com.jw.driveon

import android.app.ActivityManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Notification
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings

/** 감지 결과에 따라 네비를 켜고 끄는 핵심 로직 */
object Engine {
    private val h = Handler(Looper.getMainLooper())
    private var pendingClose: Runnable? = null

    /** 지금 연결된 블루투스 기기 주소 */
    val btConnected = mutableSetOf<String>()

    /** 충전 연결 이벤트로 직접 기억하는 충전 상태.
     *  삼성은 '충전 해제' 직후에도 배터리 정보가 잠깐 '충전 중'으로 남아 있어서 이벤트 값을 우선한다 */
    var charging: Boolean? = null

    val KNOWN_NAVS = linkedMapOf(
        "com.nhn.android.nmap" to "네이버 지도",
        "com.skt.tmap.ku" to "티맵",
        "com.locnall.KimGiSa" to "카카오내비",
        "net.daum.android.map" to "카카오맵",
    )

    fun isCharging(c: Context): Boolean {
        val b = c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return false
        return b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
    }

    /** 실행 조건 중 하나라도 아직 살아 있는지 */
    fun anyActive(c: Context): Boolean {
        if (Prefs.useCharge(c) && (charging ?: isCharging(c))) return true
        if (Prefs.useBt(c) && btConnected.any { it in Prefs.btDevices(c) }) return true
        return false
    }

    fun onTrigger(c: Context, source: String, on: Boolean) {
        if (source == "충전") charging = on
        Prefs.log(c, "$source ${if (on) "연결" else "해제"} 감지")
        if (!Prefs.enabled(c)) { Prefs.log(c, "→ 자동 실행이 꺼져 있어 무시"); return }
        if (on) {
            pendingClose?.let { h.removeCallbacks(it); Prefs.log(c, "→ 예정된 종료 취소") }
            pendingClose = null
            launchNav(c)
        } else {
            if (anyActive(c)) { Prefs.log(c, "→ 다른 조건이 아직 연결돼 있어 유지"); return }
            if (!Prefs.autoClose(c)) return
            pendingClose?.let { h.removeCallbacks(it) }
            val delay = Prefs.closeDelay(c)
            val r = Runnable {
                pendingClose = null
                if (anyActive(c)) Prefs.log(c, "→ 그 사이 다시 연결돼 종료 안 함") else closeNav(c)
            }
            pendingClose = r
            h.postDelayed(r, delay * 1000L)
            Prefs.log(c, "→ ${delay}초 뒤 네비 종료 예정")
        }
    }

    fun appLabel(c: Context, pkg: String?): String {
        if (pkg == null) return "선택 안 함"
        return try {
            c.packageManager.getApplicationLabel(c.packageManager.getApplicationInfo(pkg, 0)).toString()
        } catch (e: Exception) { KNOWN_NAVS[pkg] ?: pkg }
    }

    fun launchNav(c: Context) {
        val pkg = Prefs.navPkg(c)
        if (pkg == null) { Prefs.log(c, "→ 네비 앱이 선택되지 않음"); return }
        val i = c.packageManager.getLaunchIntentForPackage(pkg)
        if (i == null) { Prefs.log(c, "→ ${appLabel(c, pkg)} 이(가) 설치돼 있지 않음"); return }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        // 안드로이드 10+ 에서 '다른 앱 위에 표시' 권한이 없으면 백그라운드 실행이 시스템에 막힘 → 알림으로 대신 안내
        val blocked = Build.VERSION.SDK_INT >= 29 && !Settings.canDrawOverlays(c)
        try {
            c.startActivity(i)
            Prefs.log(c, if (blocked) "→ ${appLabel(c, pkg)} 실행 시도 (화면이 꺼져 있거나 다른 앱 사용 중이면 막힐 수 있음)" else "→ ${appLabel(c, pkg)} 실행")
        } catch (e: Exception) {
            Prefs.log(c, "→ 실행 실패: ${e.javaClass.simpleName}")
        }
        if (blocked) {
            Prefs.log(c, "→ '다른 앱 위에 표시' 권한 없음: 알림으로 대신 안내")
            notifyOpen(c, i)
        }
    }

    private fun notifyOpen(c: Context, i: Intent) {
        val nm = c.getSystemService(NotificationManager::class.java)
        DriveService.ensureChannels(c)
        val pi = PendingIntent.getActivity(c, 2, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = (if (Build.VERSION.SDK_INT >= 26) Notification.Builder(c, DriveService.CH_ALERT) else Notification.Builder(c))
            .setSmallIcon(android.R.drawable.ic_dialog_map)
            .setContentTitle("네비 열기")
            .setContentText("탭하면 ${appLabel(c, Prefs.navPkg(c))} 이(가) 열립니다")
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        nm.notify(2, n)
    }

    fun closeNav(c: Context) {
        val pkg = Prefs.navPkg(c) ?: run { Prefs.log(c, "→ 네비 앱이 선택되지 않음"); return }
        val acc = CloseAccessibilityService.instance
        if (acc != null) {
            acc.closeApp(pkg, Prefs.closeMode(c))
            return
        }
        // 접근성 없이: 홈으로 보낸 뒤 백그라운드 프로세스 종료
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { c.startActivity(home) } catch (_: Exception) {}
        h.postDelayed({ killBg(c, pkg) }, 1500)
    }

    fun killBg(c: Context, pkg: String) {
        val am = c.getSystemService(ActivityManager::class.java)
        am.killBackgroundProcesses(pkg)
        Prefs.log(c, "→ ${appLabel(c, pkg)} 종료 (홈 이동 + 백그라운드 종료)")
    }
}
