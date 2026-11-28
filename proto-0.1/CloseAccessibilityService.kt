package com.jw.driveon

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/** 네비 종료 전용 접근성 서비스: 홈 이동, 최근 앱 '모두 닫기' 누르기만 한다 */
class CloseAccessibilityService : AccessibilityService() {

    companion object {
        var instance: CloseAccessibilityService? = null
        /** 제조사·언어별 '모두 닫기' 버튼 문구 */
        val CLOSE_ALL_TEXTS = listOf("모두 닫기", "모두 지우기", "모두 삭제", "전체 삭제", "전체 닫기", "Close all", "Clear all")
    }

    private val h = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        instance = this
        Prefs.log(this, "접근성(자동 종료) 연결됨")
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() { instance = null; super.onDestroy() }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    fun closeApp(pkg: String, mode: Int) {
        performGlobalAction(GLOBAL_ACTION_HOME)
        h.postDelayed({
            Engine.killBg(this, pkg)
            if (mode == 1) clearRecents()
        }, 800)
    }

    private fun clearRecents() {
        performGlobalAction(GLOBAL_ACTION_RECENTS)
        h.postDelayed({ tryClick(0) }, 1200)
    }

    private fun tryClick(attempt: Int) {
        val root = rootInActiveWindow
        val node = root?.let { findCloseAll(it) }
        if (node != null) {
            var n: AccessibilityNodeInfo? = node
            while (n != null && !n.isClickable) n = n.parent
            val ok = n?.performAction(AccessibilityNodeInfo.ACTION_CLICK) ?: false
            Prefs.log(this, if (ok) "→ 최근 앱 '모두 닫기' 누름" else "→ '모두 닫기' 누르기 실패")
            h.postDelayed({ performGlobalAction(GLOBAL_ACTION_HOME) }, 600)
        } else if (attempt < 3) {
            h.postDelayed({ tryClick(attempt + 1) }, 500)
        } else {
            Prefs.log(this, "→ '모두 닫기' 버튼을 못 찾음 (최근 앱이 없거나 문구가 다름)")
            performGlobalAction(GLOBAL_ACTION_HOME)
        }
    }

    private fun findCloseAll(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        for (t in CLOSE_ALL_TEXTS) {
            val hit = root.findAccessibilityNodeInfosByText(t).firstOrNull()
            if (hit != null) return hit
        }
        return null
    }
}
