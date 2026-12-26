package kr.jwstudio.driveon

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** 폰을 켜거나 앱을 업데이트하면 감시 서비스를 다시 시작 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Prefs.log(c, if (i.action == Intent.ACTION_BOOT_COMPLETED) "폰 부팅 감지" else "앱 업데이트 감지")
        if (Prefs.enabled(c)) DriveService.start(c, boot = i.action == Intent.ACTION_BOOT_COMPLETED && DriveService.justBooted())
    }
}
