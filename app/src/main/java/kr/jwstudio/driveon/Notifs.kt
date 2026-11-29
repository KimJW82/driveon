package kr.jwstudio.driveon

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

/** 알림 3종: 상시(조용히), 종료 대기(버튼 2개), 문제 생김 */
object Notifs {
    const val CH_RUN = "run"
    const val CH_CLOSE = "closing"
    const val CH_PROBLEM = "problem"
    const val ID_RUN = 1
    const val ID_CLOSE = 2
    const val ID_PROBLEM = 3

    private fun nm(c: Context) = c.getSystemService(NotificationManager::class.java)

    fun ensureChannels(c: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = nm(c)
        nm.createNotificationChannel(NotificationChannel(CH_RUN, "대기 중 표시", NotificationManager.IMPORTANCE_MIN).apply { setShowBadge(false) })
        nm.createNotificationChannel(NotificationChannel(CH_CLOSE, "앱 끄기 전 알림", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null); setShowBadge(false) })
        nm.createNotificationChannel(NotificationChannel(CH_PROBLEM, "자동 실행 문제", NotificationManager.IMPORTANCE_HIGH))
    }

    private fun builder(c: Context, ch: String) =
        (if (Build.VERSION.SDK_INT >= 26) Notification.Builder(c, ch) else Notification.Builder(c))
            .setSmallIcon(R.drawable.ic_notif)
            .setColor(0xFF0B8F5F.toInt())

    private fun openApp(c: Context, req: Int) = PendingIntent.getActivity(c, req,
        Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)

    private fun action(c: Context, act: String, req: Int) = PendingIntent.getBroadcast(c, req,
        Intent(c, ActionReceiver::class.java).setAction(act), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun appsText(c: Context): String {
        val names = Prefs.launchList(c).reversed().map { Engine.appLabel(c, it) }
        return when (names.size) { 0 -> "앱"; 1 -> names[0]; else -> names.joinToString(" · ") }
    }

    private fun waitName(c: Context): String = Prefs.navPkg(c)?.let { Engine.appLabel(c, it) } ?: appsText(c)

    fun runningText(c: Context): String = when {
        !Prefs.enabled(c) -> "자동 실행이 꺼져 있어요"
        Engine.state.value is DriveState.Driving -> "운행 중 · ${appsText(c)} 실행 중"
        Engine.state.value is DriveState.Parked -> "정차 중 · 다시 타면 하던 안내를 이어서 해요"
        Prefs.useCharge(c) -> "대기 중 · 충전하면 ${waitName(c).eul()} 켜요"
        else -> "대기 중 · 차에 연결되면 ${waitName(c).eul()} 켜요"
    }

    fun running(c: Context): Notification = builder(c, CH_RUN)
        .setContentTitle(runningText(c))
        .setContentIntent(openApp(c, 1))
        .setOngoing(true)
        .setShowWhen(false)
        .build()

    fun refreshRunning(c: Context) {
        if (DriveService.running) try { nm(c).notify(ID_RUN, running(c)) } catch (_: SecurityException) {}
    }

    fun showClosing(c: Context, sec: Int, reason: String) {
        val n = builder(c, CH_CLOSE)
            .setContentTitle("곧 앱을 꺼요")
            .setContentText("$reason · ${appsText(c)}")
            .setGroup("closing")
            .setContentIntent(openApp(c, 2))
            .setWhen(System.currentTimeMillis() + sec * 1000L)
            .setUsesChronometer(true)
            .setOnlyAlertOnce(true)
            .setTimeoutAfter(sec * 1000L + 1500)
            .addAction(Notification.Action.Builder(null, "계속 켜 두기", action(c, ActionReceiver.KEEP, 10)).build())
            .addAction(Notification.Action.Builder(null, "지금 끄기", action(c, ActionReceiver.CLOSE, 11)).build())
        if (Build.VERSION.SDK_INT >= 24) n.setChronometerCountDown(true)
        try { nm(c).notify(ID_CLOSE, n.build()) } catch (_: SecurityException) {}
    }

    fun cancelClosing(c: Context) = nm(c).cancel(ID_CLOSE)

    fun showProblem(c: Context) {
        val miss = Perms.missingRequired(c)
        if (miss.isEmpty()) { nm(c).cancel(ID_PROBLEM); return }
        val n = builder(c, CH_PROBLEM)
            .setContentTitle("자동 실행이 멈췄어요")
            .setContentText("'${miss.first().title}' 허용이 꺼져 있어요. 눌러서 다시 켜 주세요.")
            .setContentIntent(openApp(c, 3))
            .setAutoCancel(true)
            .build()
        try { nm(c).notify(ID_PROBLEM, n) } catch (_: SecurityException) {}
    }

    fun clearProblem(c: Context) = nm(c).cancel(ID_PROBLEM)

    const val CH_PLAN = "plan"
    const val ID_PLAN = 5
    const val ID_FAIL = 6

    private fun planChannel(c: Context) {
        if (Build.VERSION.SDK_INT >= 26) nm(c).createNotificationChannel(NotificationChannel(CH_PLAN, "이용 기간 · 동작 확인", NotificationManager.IMPORTANCE_DEFAULT))
    }

    private fun openScreen(c: Context, screen: String, req: Int) = PendingIntent.getActivity(c, req,
        Intent(c, MainActivity::class.java).putExtra("screen", screen).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** 이용 기간이 끝나 자동 실행을 쉬는 중 (충전기를 꽂았을 때) */
    fun showExpired(c: Context) {
        planChannel(c)
        val n = builder(c, CH_PLAN)
            .setContentTitle("이용 기간이 끝나 자동 실행을 쉬고 있어요")
            .setContentText("광고 1편 보면 ${License.AD_DAYS}일 더, 평생 이용권은 3,900원")
            .setContentIntent(openScreen(c, "main", 5))
            .setAutoCancel(true)
            .build()
        try { nm(c).notify(ID_PLAN, n) } catch (_: SecurityException) {}
    }

    /** 끝나기 하루 전 (내린 뒤에만) */
    fun showExpiring(c: Context) {
        planChannel(c)
        val trial = License.plan(c) is License.Plan.Trial
        val n = builder(c, CH_PLAN)
            .setContentTitle(if (trial) "무료 체험이 내일 끝나요" else "이용 기간이 내일 끝나요")
            .setContentText("광고 1편 보면 ${License.AD_DAYS}일 더 써요 · 평생 이용권 3,900원")
            .setContentIntent(openScreen(c, "main", 6))
            .setAutoCancel(true)
            .build()
        try { nm(c).notify(ID_PLAN, n) } catch (_: SecurityException) {}
    }

    fun showCloseFail(c: Context, names: String) {
        planChannel(c)
        val n = builder(c, CH_PLAN)
            .setContentTitle("이번엔 ${names.eul()} 끄지 못했어요")
            .setContentText("눌러서 확인해 주세요. 계속되면 문의해 주시면 고칠게요.")
            .setContentIntent(openScreen(c, "help", 7))
            .setAutoCancel(true)
            .build()
        try { nm(c).notify(ID_FAIL, n) } catch (_: SecurityException) {}
    }

    fun showLaunchFail(c: Context, nav: String) {
        planChannel(c)
        val open = c.packageManager.getLaunchIntentForPackage(nav)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val pi = if (open != null) PendingIntent.getActivity(c, 8, open, PendingIntent.FLAG_IMMUTABLE) else openApp(c, 8)
        val n = builder(c, CH_PLAN)
            .setContentTitle("${Engine.appLabel(c, nav).ig()} 앞에 안 떴어요")
            .setContentText("눌러서 열기")
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        try { nm(c).notify(ID_FAIL, n) } catch (_: SecurityException) {}
    }

    const val ID_PARKED = 4
    fun showParked(c: Context) {
        val p = Prefs.parking(c) ?: return
        val pi = PendingIntent.getActivity(c, 4, Parking.viewIntent(c, p.first, p.second), PendingIntent.FLAG_IMMUTABLE)
        val n = builder(c, CH_RUN)
            .setContentTitle("주차 위치를 저장했어요")
            .setContentText("눌러서 지도에서 보기")
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        try { nm(c).notify(ID_PARKED, n) } catch (_: SecurityException) {}
    }
}
