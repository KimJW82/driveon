package kr.jwstudio.driveon

import android.app.Service
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock

/** 충전·블루투스 연결을 계속 감시하는 상주 서비스 */
class DriveService : Service() {

    companion object {
        @Volatile var running = false

        /** 폰이 켜진 직후 한 번만 처리 */
        private var bootHandled = false

        /** 폰이 켜진 지 10분 안이면 true (느린 폰은 부팅 알림이 3분 넘게 늦게 옴) */
        fun justBooted() = SystemClock.elapsedRealtime() < 10 * 60_000L

        fun start(c: Context, boot: Boolean = false) {
            val i = Intent(c, DriveService::class.java).putExtra("boot", boot)
            try {
                if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i) else c.startService(i)
            } catch (e: Exception) {
                Prefs.log(c, "감시 서비스 시작 실패: ${e.javaClass.simpleName}")
            }
        }

        fun stop(c: Context) = c.stopService(Intent(c, DriveService::class.java))
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_POWER_CONNECTED -> { Engine.charging = true; if (Prefs.useCharge(c)) Engine.onTrigger(c, "충전", true) }
                Intent.ACTION_POWER_DISCONNECTED -> { Engine.charging = false; unpluggedAt = SystemClock.elapsedRealtime(); if (Prefs.useCharge(c)) Engine.onTrigger(c, "충전", false) }
                Intent.ACTION_BATTERY_CHANGED, Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    reconcile(c)
                    if (i.action == Intent.ACTION_USER_PRESENT) Engine.flushPendingClose(c)
                    return
                }
                BluetoothDevice.ACTION_ACL_CONNECTED, BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    val on = i.action == BluetoothDevice.ACTION_ACL_CONNECTED
                    val dev: BluetoothDevice? = if (Build.VERSION.SDK_INT >= 33)
                        i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    else @Suppress("DEPRECATION") i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    val addr = dev?.address ?: return
                    if (on) Engine.btConnected.add(addr) else Engine.btConnected.remove(addr)
                    val name = Prefs.btName(c, addr)
                    if (Prefs.useBt(c) && addr in Prefs.btDevices(c)) Engine.onTrigger(c, "블루투스($name)", on)
                    else Prefs.log(c, "블루투스($name) ${if (on) "연결" else "해제"} — 대상 기기 아님")
                }
            }
            Notifs.refreshRunning(c)
        }
    }

    private val h = Handler(Looper.getMainLooper())
    private var unpluggedAt = 0L

    /**
     * 충전 신호를 놓쳤을 때 바로잡기.
     * 샤오미 HyperOS 등은 앱을 잠시 얼려 두어 충전 연결·해제 방송이 늦거나 빠진다
     * → 실제 충전 상태와 기억한 상태가 다르면 그때 처리한다.
     */
    private fun reconcile(c: Context) {
        if (!Prefs.useCharge(c)) return
        val known = Engine.charging ?: return
        val real = Engine.isCharging(c)
        if (real && known && Engine.state.value is DriveState.Driving) Prefs.setLastPlugged(c, System.currentTimeMillis())
        if (real == known) return
        // 삼성: 뺀 직후 잠깐 '충전 중'으로 남음 → 뺀 지 15초 안의 '충전 중'은 믿지 않음
        if (real && SystemClock.elapsedRealtime() - unpluggedAt < 15_000L) return
        Engine.charging = real
        if (!real) { unpluggedAt = SystemClock.elapsedRealtime(); Engine.missedOffAt = Prefs.lastPlugged(c) }
        Prefs.log(c, "충전 ${if (real) "연결" else "해제"} 신호를 놓쳐 다시 확인함")
        Engine.onTrigger(c, "충전", real)
        Notifs.refreshRunning(c)
    }

    /** 운행 중에는 30초마다 한 번 더 확인 (신호가 빠져도 30초 안에 처리) */
    private val tick = object : Runnable {
        override fun run() {
            if (Engine.state.value !is DriveState.Idle) reconcile(this@DriveService)
            h.postDelayed(this, 30_000L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        Notifs.ensureChannels(this)
        Engine.restore(this)
        val n = Notifs.running(this)
        if (Build.VERSION.SDK_INT >= 29) startForeground(Notifs.ID_RUN, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        else startForeground(Notifs.ID_RUN, n)
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, f, RECEIVER_EXPORTED) else registerReceiver(receiver, f)
        running = true
        Engine.charging = Engine.isCharging(this)
        Prefs.log(this, "감시 시작 (충전 중: ${if (Engine.charging == true) "예" else "아니오"})")
        h.postDelayed(tick, 30_000L)
        // 앱이 꺼져 있던 사이 충전기를 뺐으면 해제 신호가 다시 오지 않는다 → 여기서 정차 처리 (안 하면 계속 '운행 중')
        val s = Engine.state.value
        if (Engine.charging == false && Prefs.useCharge(this) && s is DriveState.Driving && s.source == "충전") {
            Prefs.log(this, "앱이 꺼져 있던 사이 충전이 해제됨")
            Engine.missedOffAt = Prefs.lastPlugged(this)
            Engine.onTrigger(this, "충전", false)
        }
        if (Perms.missingRequired(this).isNotEmpty()) Notifs.showProblem(this) else Notifs.clearProblem(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // 차에서 충전기를 꽂은 채 폰이 켜지면 '충전 연결' 신호가 따로 오지 않는다 → 지금 꽂은 것으로 처리
        if (intent?.getBooleanExtra("boot", false) == true && !bootHandled) {
            bootHandled = true
            if (Prefs.useCharge(this) && Engine.charging == true && Engine.state.value == DriveState.Idle) {
                Prefs.log(this, "충전 중에 폰이 켜짐")
                Engine.onTrigger(this, "충전", true)
            }
        }
        Notifs.refreshRunning(this)
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        h.removeCallbacks(tick)
        try { unregisterReceiver(receiver) } catch (_: Exception) {}
        Prefs.log(this, "감시 중지")
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

/** 알림 버튼: 계속 켜 두기 / 지금 끄기 */
class ActionReceiver : BroadcastReceiver() {
    companion object {
        const val KEEP = "kr.jwstudio.driveon.KEEP"
        const val CLOSE = "kr.jwstudio.driveon.CLOSE"
        const val PARK_END = "kr.jwstudio.driveon.PARK_END"
    }
    override fun onReceive(c: Context, i: Intent) {
        when (i.action) {
            KEEP -> Engine.keepOpen(c)
            CLOSE -> Engine.closeNow(c)
            PARK_END -> Engine.onKillAlarm(c)
        }
    }
}
