package kr.jwstudio.driveon

import android.app.KeyguardManager
import android.content.Context
import android.os.Handler
import android.os.Looper

/**
 * 실패 감지: 앱 켜기·끄기가 실제로 됐는지 확인하고, 안 됐으면 사용자에게 알리고 기록한다.
 * (리뷰로 알게 되기 전에 우리가 먼저 알 수 있게)
 */
object Health {
    private fun sp(c: Context) = c.getSharedPreferences("driveon_health", Context.MODE_PRIVATE)

    /** 최근 연속 실패 횟수 (성공하면 0) */
    fun failStreak(c: Context) = sp(c).getInt("streak", 0)
    fun lastFail(c: Context): String = sp(c).getString("last", "") ?: ""

    private fun fail(c: Context, what: String) {
        sp(c).edit().putInt("streak", failStreak(c) + 1).putString("last", what).putInt("total", sp(c).getInt("total", 0) + 1).apply()
        Prefs.log(c, "⚠ 실패: $what")
        License.tick.value++
    }

    fun ok(c: Context) {
        if (failStreak(c) != 0) { sp(c).edit().putInt("streak", 0).apply(); License.tick.value++ }
    }

    fun closeFailed(c: Context, labels: List<String>, reason: String) {
        val names = labels.joinToString(" · ")
        fail(c, "$names 끄기 ($reason)")
        Notifs.showCloseFail(c, names)
    }

    /**
     * 네비를 켠 뒤 화면 맨 앞이 네비인지 확인 (접근성이 켜져 있고 잠금 화면이 아닐 때만).
     * 잠금 화면 뒤에서 기다리는 경우는 실패가 아니다.
     */
    fun checkLaunch(c: Context, nav: String, retried: Boolean = false) {
        val acc = CloseAccessibilityService.instance ?: return
        val km = c.getSystemService(KeyguardManager::class.java)
        if (km?.isKeyguardLocked == true) return
        val top = try { acc.rootInActiveWindow?.packageName?.toString() } catch (_: Exception) { null } ?: return
        if (top == nav || top == c.packageName) { ok(c); return }
        // 유선 충전 직후엔 충전 애니메이션(시스템 UI)·런처가 앞을 가로채는 일이 있어 한 번 더 앞으로 가져온다
        if (!retried) {
            Prefs.log(c, "→ ${Engine.appLabel(c, nav)}이(가) 앞에 안 떠서 다시 시도 (맨 앞: ${Engine.appLabel(c, top)})")
            Engine.bringToFront(c, nav)
            Handler(Looper.getMainLooper()).postDelayed({
                if (Engine.state.value is DriveState.Driving) checkLaunch(c, nav, retried = true)
            }, 3000)
            return
        }
        fail(c, "${Engine.appLabel(c, nav)} 켜기 (맨 앞: ${Engine.appLabel(c, top)})")
        Notifs.showLaunchFail(c, nav)
    }

    fun reset(c: Context) { sp(c).edit().clear().apply(); License.tick.value++ }
}
