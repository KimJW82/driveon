package com.jw.driveon

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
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
        const val CH_RUN = "run"
        const val CH_ALERT = "alert"

        fun start(c: Context) {
            val i = Intent(c, DriveService::class.java)
            try {
                if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i) else c.startService(i)
            } catch (e: Exception) {
                Prefs.log(c, "감시 서비스 시작 실패: ${e.javaClass.simpleName}")
            }
        }

        fun stop(c: Context) = c.stopService(Intent(c, DriveService::class.java))

        fun ensureChannels(c: Context) {
            if (Build.VERSION.SDK_INT < 26) return
            val nm = c.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CH_RUN, "자동 실행 대기", NotificationManager.IMPORTANCE_MIN))
            nm.createNotificationChannel(NotificationChannel(CH_ALERT, "네비 열기 안내", NotificationManager.IMPORTANCE_HIGH))
        }

        var running = false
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
                    val name = try { dev.name } catch (_: SecurityException) { null } ?: addr
                    if (Prefs.useBt(c) && addr in Prefs.btDevices(c)) {
                        Engine.onTrigger(c, "블루투스($name)", on)
                    } else {
                        Prefs.log(c, "블루투스($name) ${if (on) "연결" else "해제"} — 대상 기기 아님")
                    }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        ensureChannels(this)
        val open = PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = (if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CH_RUN) else Notification.Builder(this))
            .setSmallIcon(android.R.drawable.ic_dialog_map)
            .setContentTitle("드라이브온 대기 중")
            .setContentText("차량 연결을 기다리고 있습니다")
            .setContentIntent(open)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        else startForeground(1, n)

        val f = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, f, RECEIVER_EXPORTED) else registerReceiver(receiver, f)
        running = true
        Engine.charging = Engine.isCharging(this)
        Prefs.log(this, "감시 서비스 시작 (충전 중: ${if (Engine.charging == true) "예" else "아니오"})")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY

    override fun onDestroy() {
        running = false
        try { unregisterReceiver(receiver) } catch (_: Exception) {}
        Prefs.log(this, "감시 서비스 중지")
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
