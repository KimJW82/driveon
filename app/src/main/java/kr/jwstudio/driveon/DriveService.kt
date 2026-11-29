package kr.jwstudio.driveon

import android.app.Service
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder

/** 충전·블루투스 연결을 계속 감시하는 상주 서비스 */
class DriveService : Service() {

    companion object {
        @Volatile var running = false

        fun start(c: Context) {
            val i = Intent(c, DriveService::class.java)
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
                Intent.ACTION_POWER_DISCONNECTED -> { Engine.charging = false; if (Prefs.useCharge(c)) Engine.onTrigger(c, "충전", false) }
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
        }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, f, RECEIVER_EXPORTED) else registerReceiver(receiver, f)
        running = true
        Engine.charging = Engine.isCharging(this)
        Prefs.log(this, "감시 시작 (충전 중: ${if (Engine.charging == true) "예" else "아니오"})")
        if (Perms.missingRequired(this).isNotEmpty()) Notifs.showProblem(this) else Notifs.clearProblem(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Notifs.refreshRunning(this)
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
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
