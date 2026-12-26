package kr.jwstudio.driveon

import android.app.ActivityManager
import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.PendingIntent
import android.os.PowerManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** 지금 상태 (메인 화면·알림이 이것을 보고 그린다) */
sealed interface DriveState {
    data object Idle : DriveState
    data class Driving(val since: Long, val source: String) : DriveState
    /** 연결이 끊겨 잠시 뒤 정차 처리 예정 (카운트다운) */
    data class Closing(val deadline: Long, val totalSec: Int, val reason: String) : DriveState
    /** 정차 중: 앱은 뒤에 남겨 두고, killAt 전에 다시 타면 하던 안내를 이어서 */
    data class Parked(val since: Long, val killAt: Long) : DriveState
}

/** 감지 결과에 따라 앱을 켜고 끄는 핵심 로직 */
object Engine {
    private val h = Handler(Looper.getMainLooper())
    private const val STALE_MS = 10 * 60_000L
    private var pendingClose: Runnable? = null
    private var pendingKill: Runnable? = null

    private val _state = MutableStateFlow<DriveState>(DriveState.Idle)
    val state: StateFlow<DriveState> = _state

    /** 지금 연결된 블루투스 기기 주소 */
    val btConnected = mutableSetOf<String>()

    /** 이벤트로 기억하는 충전 상태 (삼성은 해제 직후 배터리 정보가 잠깐 '충전 중'으로 남음) */
    var charging: Boolean? = null

    /** 해제 신호를 놓쳤을 때: 마지막으로 충전 중이던 시각 (0이면 신호를 제때 받음) */
    var missedOffAt = 0L

    val KNOWN_NAVS = linkedMapOf(
        "com.nhn.android.nmap" to "네이버 지도",
        "com.skt.tmap.ku" to "TMAP",
        "com.locnall.KimGiSa" to "카카오내비",
        "net.daum.android.map" to "카카오맵",
        "com.google.android.apps.maps" to "Google 지도",
    )

    /** 프로세스가 다시 살아났을 때 저장된 운행 상태 복구 */
    fun restore(c: Context) {
        if (_state.value != DriveState.Idle) return
        val s = Prefs.drivingSince(c)
        if (s <= 0) return
        val paused = Prefs.pausedAt(c)
        if (paused > 0) {
            // 정차 중에 프로세스가 다시 시작됨 → 남은 시간만큼 다시 예약
            val killAt = paused + Prefs.resumeMin(c) * 60_000L
            val left = killAt - System.currentTimeMillis()
            if (left <= 0) { closeApps(c, lock = false); finishTrip(c); return }
            val r = Runnable { pendingKill = null; closeApps(c, lock = false); finishTrip(c) }
            pendingKill = r
            h.postDelayed(r, left)
            setKillAlarm(c, killAt)
            _state.value = DriveState.Parked(paused, killAt)
        } else {
            // 앱·폰이 오래 꺼져 있었으면(10분↑) 지난 운행은 마지막으로 충전을 확인한 때에 마감 → 며칠짜리 운행이 남지 않게
            val src = Prefs.drivingSource(c)
            val last = Prefs.lastPlugged(c)
            if (src == "충전" && last >= s && System.currentTimeMillis() - last > STALE_MS) {
                Prefs.setPausedAt(c, maxOf(last, s + 1))
                Prefs.endTrip(c)
                Prefs.log(c, "지난 운행을 마지막 확인 시각에 마감 (${(System.currentTimeMillis() - last) / 60_000}분 동안 꺼져 있었음)")
                if (!(Prefs.useCharge(c) && isCharging(c))) return
                Prefs.startTrip(c, src)
            }
            _state.value = DriveState.Driving(Prefs.drivingSince(c), src)
        }
    }

    fun isCharging(c: Context): Boolean {
        val b = c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return false
        return b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
    }

    fun anyActive(c: Context): Boolean {
        if (Prefs.useCharge(c) && (charging ?: isCharging(c))) return true
        if (Prefs.useBt(c) && btConnected.any { it in Prefs.btDevices(c) }) return true
        return false
    }

    fun onTrigger(c: Context, source: String, on: Boolean) {
        Prefs.log(c, "$source ${if (on) "연결" else "해제"} 감지")
        if (!Prefs.enabled(c) || !Prefs.onboarded(c)) { Prefs.log(c, "→ 자동 실행이 꺼져 있어 무시"); return }
        if (on) {
            when (val s = _state.value) {
                is DriveState.Closing -> {
                    cancelClose(c)
                    missedOffAt = 0L
                    Prefs.log(c, "→ 다시 연결돼 그대로 유지")
                    _state.value = DriveState.Driving(Prefs.drivingSince(c), Prefs.drivingSource(c))
                }
                is DriveState.Parked -> resume(c, s)
                is DriveState.Driving -> Prefs.log(c, "→ 이미 운행 중")
                DriveState.Idle -> {
                    if (!License.canRun(c)) {
                        Prefs.log(c, "→ 이용 기간이 끝나 자동 실행 쉬는 중")
                        Notifs.showExpired(c)
                        return
                    }
                    Prefs.startTrip(c, source)
                    _state.value = DriveState.Driving(Prefs.drivingSince(c), source)
                    launchApps(c)
                }
            }
        } else {
            if (anyActive(c)) { Prefs.log(c, "→ 다른 조건이 아직 연결돼 있어 유지"); return }
            if (_state.value !is DriveState.Driving) return
            if (!Prefs.autoClose(c)) { finishTrip(c); return }
            scheduleClose(c, source)
        }
    }

    private fun scheduleClose(c: Context, source: String) {
        QuickPick.hide(c)
        val delay = Prefs.closeDelay(c)
        val reason = when {
            source == "충전" -> "충전기가 빠졌어요"
            source.startsWith("블루투스") -> "차 블루투스가 끊겼어요"
            else -> "연결이 끊겼어요"
        }
        if (delay <= 0) { park(c); return }
        // 화면이 꺼지면 CPU가 잠들어 타이머가 멈춘다 → 기다리는 동안만 깨워 둠
        wake(c, delay * 1000L + 5_000L)
        val r = Runnable { pendingClose = null; if (anyActive(c)) Prefs.log(c, "→ 그 사이 다시 연결됨") else park(c) }
        pendingClose = r
        h.postDelayed(r, delay * 1000L)
        _state.value = DriveState.Closing(System.currentTimeMillis() + delay * 1000L, delay, reason)
        Notifs.showClosing(c, delay, reason)
        Prefs.log(c, "→ ${delay}초 뒤 정차 처리 예정")
    }

    private fun cancelClose(c: Context) {
        pendingClose?.let { h.removeCallbacks(it) }
        pendingClose = null
        Notifs.cancelClosing(c)
    }

    /**
     * 정차 처리: 주차 위치 저장 후
     * - 정차 허용 시간이 있으면 앱은 뒤에 남기고 홈으로 (다시 타면 이어서), 시간이 지나면 완전히 끔
     * - 없으면 바로 완전히 끔
     */
    private fun park(c: Context) {
        cancelClose(c)
        // 신호를 놓쳤으면 늦게 알아챈 시간까지 운행으로 치지 않는다
        Prefs.setPausedAt(c, missedOffAt.takeIf { it > Prefs.drivingSince(c) } ?: System.currentTimeMillis())
        missedOffAt = 0L
        captureParking(c)
        val min = Prefs.resumeMin(c)
        if (min <= 0) { closeApps(c); finishTrip(c); return }
        goHome(c)
        val killAt = System.currentTimeMillis() + min * 60_000L
        val r = Runnable { pendingKill = null; Prefs.log(c, "→ 정차 ${min}분이 지나 앱을 완전히 끔"); closeApps(c, lock = false); finishTrip(c) }
        pendingKill = r
        h.postDelayed(r, min * 60_000L)
        // 폰이 잠들면 Handler 타이머가 멈춤 → 알람으로 한 번 더 (먼저 오는 쪽이 처리)
        setKillAlarm(c, killAt)
        _state.value = DriveState.Parked(System.currentTimeMillis(), killAt)
        Prefs.log(c, "→ 정차 중: ${min}분 안에 다시 타면 이어서")
        Notifs.refreshRunning(c)
    }

    /** 정차 중 다시 탐: 끄지 않고 남겨 둔 네비를 앞으로 → 하던 안내 그대로 */
    private fun resume(c: Context, s: DriveState.Parked) {
        pendingKill?.let { h.removeCallbacks(it) }
        pendingKill = null
        cancelKillAlarm(c)
        // 정차 시간이 이미 지났는데 타이머가 못 돌았으면(폰이 잠듦) → 끄고 새로 출발
        if (System.currentTimeMillis() > s.killAt) {
            Prefs.log(c, "→ 정차 시간이 지나 있었음: 정리 후 새로 출발")
            closeApps(c, lock = false); finishTrip(c)
            Prefs.startTrip(c, Prefs.drivingSource(c).ifEmpty { "충전" })
            _state.value = DriveState.Driving(Prefs.drivingSince(c), Prefs.drivingSource(c))
            h.postDelayed({ launchApps(c) }, 1500)
            return
        }
        // 정차 전까지를 한 번의 운행으로 마감하고 새로 시작 → 정차한 시간은 주행시간에 안 들어감
        val src = Prefs.drivingSource(c).ifEmpty { "충전" }
        Prefs.endTrip(c)
        Prefs.startTrip(c, src)
        _state.value = DriveState.Driving(Prefs.drivingSince(c), src)
        Prefs.log(c, "→ 다시 탐: 하던 안내를 이어서 (${(System.currentTimeMillis() - s.since) / 60_000}분 정차)")
        (Prefs.navPkg(c) ?: Prefs.launched(c).lastOrNull())?.let { bringToFront(c, it) }
        Notifs.refreshRunning(c)
    }

    /** 정차 알람이 울림 (Handler 타이머가 멈췄을 때 대비) */
    fun onKillAlarm(c: Context) {
        val s = _state.value
        if (s is DriveState.Parked) {
            if (System.currentTimeMillis() + 30_000L < s.killAt) return
            pendingKill?.let { h.removeCallbacks(it) }; pendingKill = null
            Prefs.log(c, "→ 정차 시간이 지나 앱을 완전히 끔")
            closeApps(c, lock = false); finishTrip(c)
        } else if (s == DriveState.Idle && Prefs.drivingSince(c) > 0 && Prefs.pausedAt(c) > 0) {
            restore(c)   // 프로세스가 새로 떴을 때: 남은 시간 계산해 처리
        }
    }

    private fun killAlarmPi(c: Context) = PendingIntent.getBroadcast(c, 7,
        Intent(c, ActionReceiver::class.java).setAction(ActionReceiver.PARK_END),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun setKillAlarm(c: Context, at: Long) {
        val am = c.getSystemService(AlarmManager::class.java) ?: return
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, killAlarmPi(c))
            else am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, killAlarmPi(c))
        } catch (_: Exception) { am.set(AlarmManager.RTC_WAKEUP, at, killAlarmPi(c)) }
    }

    private fun cancelKillAlarm(c: Context) { c.getSystemService(AlarmManager::class.java)?.cancel(killAlarmPi(c)) }

    private fun wake(c: Context, ms: Long) {
        try {
            c.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "driveon:closing").acquire(ms)
        } catch (_: Exception) {}
    }

    /** "계속 켜 두기": 이번에는 끄지 않고 운행 기록만 마감 */
    fun keepOpen(c: Context) {
        cancelClose(c)
        Prefs.log(c, "→ 계속 켜 두기 선택")
        finishTrip(c)
    }

    /** 지금 끄기 (화면·알림 버튼): 정차 대기 없이 바로 완전히 끔 */
    fun closeNow(c: Context) {
        cancelClose(c)
        pendingKill?.let { h.removeCallbacks(it) }; pendingKill = null
        cancelKillAlarm(c)
        if (_state.value !is DriveState.Parked) { Prefs.setPausedAt(c, System.currentTimeMillis()); captureParking(c) }
        closeApps(c)
        finishTrip(c)
    }

    private fun finishTrip(c: Context) {
        Prefs.endTrip(c)
        _state.value = DriveState.Idle
        Notifs.refreshRunning(c)
        // 내린 뒤에만: 이용 기간 끝나기 전 안내, 원격 설정 확인
        if (License.shouldRemind(c)) Notifs.showExpiring(c)
        Remote.refresh(c)
    }

    private fun captureParking(c: Context) {
        if (!License.pro(c)) return
        if (Remote.parkingOff(c)) { Prefs.log(c, "→ 주차 위치 저장은 잠시 쉬는 중(원격)"); return }
        Parking.capture(c)
    }

    /** 무료(광고) 사용자는 같이 켤 앱 1개까지 */
    fun effectiveLaunchList(c: Context): List<String> {
        val all = Prefs.launchList(c)
        if (License.pro(c)) return all
        val nav = Prefs.navPkg(c)
        return (all.filter { it != nav }.take(1) + listOfNotNull(nav)).filter { it in all }
    }

    fun appLabel(c: Context, pkg: String?): String {
        if (pkg == null) return "선택 안 함"
        return try {
            c.packageManager.getApplicationLabel(c.packageManager.getApplicationInfo(pkg, 0)).toString()
        } catch (e: Exception) { KNOWN_NAVS[pkg] ?: pkg }
    }

    fun installed(c: Context, pkg: String) = c.packageManager.getLaunchIntentForPackage(pkg) != null

    /** 같이 켤 앱 → 네비 순서로 0.7초 간격 실행 (네비가 맨 앞에 남게). 출퇴근 시간이면 네비는 목적지 안내로 */
    fun launchApps(c: Context) {
        val list = effectiveLaunchList(c).filter { installed(c, it) }
        if (list.isEmpty()) { Prefs.log(c, "→ 켤 앱이 없음"); return }
        if (Build.VERSION.SDK_INT >= 29 && !Settings.canDrawOverlays(c)) {
            Prefs.log(c, "→ '다른 앱 위에 표시' 허용이 꺼져 있어 실행이 막힐 수 있음")
            Notifs.showProblem(c)
        }
        if (Perms.isXiaomi() && Perms.miuiOp(c, Perms.MIUI_BG_START) == false) {
            Prefs.log(c, "→ 샤오미 '백그라운드에서 새 창 표시'가 꺼져 있어 실행이 막힐 수 있음")
            Notifs.showProblem(c)
        }
        Prefs.setLaunched(c, list)
        Prefs.setPendingClose(c, false)
        val nav = Prefs.navPkg(c)
        val dest = if (License.pro(c)) Routes.destinationNow(c) else null
        list.forEachIndexed { i, pkg ->
            h.postDelayed({
                if (pkg == nav && dest != null) startRoute(c, pkg, dest.second.first, dest.second.second, dest.second.third, dest.first)
                else startApp(c, pkg)
            }, i * 700L)
        }
        // 자동 출발이 아니면, 네비가 뜬 뒤 목적지 빠른 선택 카드
        if (dest == null && nav in list) h.postDelayed({ if (_state.value is DriveState.Driving) QuickPick.show(c) }, list.size * 700L + 1500L)
        // 실패 감지: 맨 마지막에 켠 앱(네비가 있으면 네비)이 실제로 맨 앞에 떴는지
        val front = if (nav != null && nav in list) nav else list.last()
        h.postDelayed({ if (_state.value is DriveState.Driving) Health.checkLaunch(c, front) }, list.size * 700L + 4000L)
    }

    fun startRoute(c: Context, pkg: String, name: String, lat: Double, lng: Double, kind: String = "") {
        val i = Routes.intent(pkg, name, lat, lng, c)
        // 네비 업데이트로 링크를 더 이상 받지 않으면 그냥 실행 (안 켜지는 일은 없게)
        if (i == null || i.resolveActivity(c.packageManager) == null) {
            if (i != null) Prefs.log(c, "→ ${appLabel(c, pkg)}이(가) 길안내 링크를 받지 않아 그냥 실행")
            startApp(c, pkg); return
        }
        val where = when (kind) { "work" -> "회사"; "home" -> "집"; else -> name }
        try { launcher(c).startActivity(i); Prefs.log(c, "→ ${appLabel(c, pkg)}: $where 길안내 시작") }
        catch (e: Exception) { Prefs.log(c, "→ 길안내 실패(${e.javaClass.simpleName}), 그냥 실행"); startApp(c, pkg) }
    }

    /** 처음 화면으로 되돌리지 않고, 하던 화면 그대로 앞으로 가져온다 */
    fun bringToFront(c: Context, pkg: String) {
        val i = c.packageManager.getLaunchIntentForPackage(pkg) ?: return
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        i.removeFlags(Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        try { launcher(c).startActivity(i); Prefs.log(c, "→ ${appLabel(c, pkg)} 이어서 표시") } catch (_: Exception) {}
    }

    /**
     * 앱 실행은 가능하면 접근성 서비스 쪽에서 띄운다.
     * Android 15+(샤오미 HyperOS 등)는 '다른 앱 위에 표시' 허용만으로는 뒤에서 화면을 못 띄우는 경우가 있는데,
     * 시스템이 붙잡고 있는 접근성 서비스는 예외로 허용된다.
     */
    private fun launcher(c: Context): Context = CloseAccessibilityService.instance ?: c

    fun startApp(c: Context, pkg: String) {
        val i = c.packageManager.getLaunchIntentForPackage(pkg) ?: return
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { launcher(c).startActivity(i); Prefs.log(c, "→ ${appLabel(c, pkg)} 실행") }
        catch (e: Exception) { Prefs.log(c, "→ ${appLabel(c, pkg)} 실행 실패: ${e.javaClass.simpleName}") }
    }

    private fun goHome(c: Context) {
        val acc = CloseAccessibilityService.instance
        if (acc != null) { acc.goHome(); if (Prefs.screenOff(c) && License.pro(c)) acc.lockScreen(); return }
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { c.startActivity(home) } catch (_: Exception) {}
    }

    fun closeApps(c: Context, lock: Boolean = true) {
        val pkgs = Prefs.launched(c).ifEmpty { Prefs.launchList(c) }
        val acc = CloseAccessibilityService.instance
        val cardsOff = Prefs.closeMode(c) == 0 && Remote.closeCardsOff(c)
        if (cardsOff) Prefs.log(c, "→ '켰던 앱만 끄기'는 잠시 쉬는 중(원격) → 홈 + 백그라운드 종료")
        if (acc == null && Prefs.closeMode(c) == 0 && pkgs.isNotEmpty())
            Health.closeFailed(c, pkgs.map { appLabel(c, it) }, "접근성 허용 꺼짐")
        if (acc != null && !cardsOff) {
            // 잠금 화면에서는 최근 앱 화면을 열 수 없다 → 잠금을 풀 때 끔
            if (c.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true) {
                Prefs.setPendingClose(c, true)
                Prefs.log(c, "→ 폰이 잠겨 있어 잠금을 풀 때 끔")
                return
            }
            val after = { if (lock && Prefs.screenOff(c) && License.pro(c)) acc.lockScreen() }
            if (Prefs.closeMode(c) == 1) acc.clearAll(after)
            else acc.closeTasks(pkgs.map { it to appLabel(c, it) }, after)
            return
        }
        // 접근성 없이: 홈으로 보낸 뒤 백그라운드 종료 (길안내 중인 네비는 남을 수 있음)
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { c.startActivity(home) } catch (_: Exception) {}
        h.postDelayed({ pkgs.forEach { killBg(c, it) } }, 1500)
    }

    /** 잠금을 풀었을 때: 미뤄 둔 끄기 처리 (그 사이 다시 탔으면 취소됨) */
    fun flushPendingClose(c: Context) {
        if (!Prefs.pendingClose(c)) return
        Prefs.setPendingClose(c, false)
        if (_state.value != DriveState.Idle) return
        h.postDelayed({ if (_state.value == DriveState.Idle) closeApps(c, lock = false) }, 700)
    }

    fun killBg(c: Context, pkg: String) {
        c.getSystemService(ActivityManager::class.java).killBackgroundProcesses(pkg)
        Prefs.log(c, "→ ${appLabel(c, pkg)} 백그라운드 종료")
    }
}
