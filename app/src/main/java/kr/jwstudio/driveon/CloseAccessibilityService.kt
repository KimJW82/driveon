package kr.jwstudio.driveon

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * 앱 끄기 전용 접근성 서비스.
 * - 켰던 앱만 끄기: 최근 앱 화면에서 해당 앱 카드를 위로 밀어 닫는다
 * - 모두 닫기: 최근 앱 '모두 닫기' 버튼을 누른다
 * - 화면 끄기: 잠금 화면으로 전환
 * 화면 내용은 카드 이름(앱 이름)을 찾는 데만 쓰고 저장·전송하지 않는다.
 */
class CloseAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile var instance: CloseAccessibilityService? = null
        val CLOSE_ALL_TEXTS = listOf("모두 닫기", "모두 지우기", "모두 삭제", "전체 삭제", "전체 닫기", "Close all", "Clear all")
    }

    private val h = Handler(Looper.getMainLooper())

    override fun onServiceConnected() { instance = this; Prefs.log(this, "앱 끄기(접근성) 연결됨") }
    override fun onUnbind(intent: android.content.Intent?): Boolean { instance = null; return super.onUnbind(intent) }
    override fun onDestroy() { instance = null; super.onDestroy() }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    fun goHome() { performGlobalAction(GLOBAL_ACTION_HOME) }

    fun lockScreen() {
        if (Build.VERSION.SDK_INT >= 28) h.postDelayed({ performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN); Prefs.log(this, "→ 화면 끔") }, 600)
    }

    // ---------- 켰던 앱만 끄기 ----------

    fun closeTasks(apps: List<Pair<String, String>>, done: () -> Unit) {
        val remaining = apps.toMutableList()
        performGlobalAction(GLOBAL_ACTION_RECENTS)
        h.postDelayed({ step(remaining, 0, done) }, 900)
    }

    private fun step(remaining: MutableList<Pair<String, String>>, scrolls: Int, done: () -> Unit) {
        if (remaining.isEmpty()) { Health.ok(this); finishRecents(done); return }
        val root = rootInActiveWindow
        val labels = remaining.map { it.second }.toSet()
        val card = root?.let { findCard(it, labels) }
        if (card != null) {
            val (node, label) = card
            val r = Rect(); node.getBoundsInScreen(r)
            val dm = resources.displayMetrics
            r.intersect(0, 0, dm.widthPixels, dm.heightPixels)
            swipe(r.exactCenterX(), r.exactCenterY(), r.exactCenterX(), (r.top - r.height() * 0.2f).coerceAtLeast(10f)) {
                remaining.removeAll { it.second == label }
                Prefs.log(this, "→ $label 닫음")
                h.postDelayed({ step(remaining, scrolls, done) }, 550)
            }
        } else if (scrolls < 3) {
            // 오른쪽(최근 앱 쪽)으로 넘겨 보며 찾기
            val dm = resources.displayMetrics
            val y = dm.heightPixels * 0.45f
            swipe(dm.widthPixels * 0.8f, y, dm.widthPixels * 0.2f, y, 300) { h.postDelayed({ step(remaining, scrolls + 1, done) }, 500) }
        } else {
            remaining.forEach { (pkg, label) -> Prefs.log(this, "→ $label 카드를 못 찾아 백그라운드 종료로 대신함"); Engine.killBg(this, pkg) }
            Health.closeFailed(this, remaining.map { it.second }, "최근 앱 화면에서 못 찾음")
            remaining.clear()
            finishRecents(done)
        }
    }

    private fun finishRecents(done: () -> Unit) {
        performGlobalAction(GLOBAL_ACTION_HOME)
        done()
    }

    /** 최근 앱 화면에서 앱 카드(화면 높이 30% 이상)를 이름으로 찾는다. 아래쪽 추천 앱 아이콘은 제외 */
    private fun findCard(root: AccessibilityNodeInfo, labels: Set<String>): Pair<AccessibilityNodeInfo, String>? {
        val minH = resources.displayMetrics.heightPixels * 0.3f
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.add(root)
        while (stack.isNotEmpty()) {
            val n = stack.removeFirst()
            val desc = n.contentDescription?.toString()?.trim()
            if (desc != null) {
                // 삼성 카드 이름은 "앱 이름" 또는 "앱 이름 + 화면 이름" (예: "YouTube Music YT Music")
                val hit = labels.firstOrNull { l -> desc == l || desc.startsWith("$l ") || desc.endsWith(" $l") }
                if (hit != null) {
                    val r = Rect(); n.getBoundsInScreen(r)
                    if (r.height() >= minH && r.width() > 40) return n to hit
                }
            }
            for (i in 0 until n.childCount) n.getChild(i)?.let { stack.add(it) }
        }
        return null
    }

    private fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, dur: Long = 250, after: () -> Unit) {
        val p = Path().apply { moveTo(x1, y1); lineTo(x2, y2) }
        val g = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, dur)).build()
        val ok = dispatchGesture(g, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) { after() }
            override fun onCancelled(gestureDescription: GestureDescription?) { after() }
        }, null)
        if (!ok) after()
    }

    // ---------- 최근 앱 모두 닫기 ----------

    fun clearAll(done: () -> Unit) {
        performGlobalAction(GLOBAL_ACTION_RECENTS)
        h.postDelayed({ tryClearAll(0, done) }, 1000)
    }

    private fun tryClearAll(attempt: Int, done: () -> Unit) {
        val root = rootInActiveWindow
        var node: AccessibilityNodeInfo? = null
        if (root != null) for (t in CLOSE_ALL_TEXTS) { node = root.findAccessibilityNodeInfosByText(t).firstOrNull(); if (node != null) break }
        if (node != null) {
            var n: AccessibilityNodeInfo? = node
            while (n != null && !n.isClickable) n = n.parent
            val ok = n?.performAction(AccessibilityNodeInfo.ACTION_CLICK) ?: false
            Prefs.log(this, if (ok) "→ 최근 앱 모두 닫음" else "→ '모두 닫기' 누르기 실패")
            h.postDelayed({ performGlobalAction(GLOBAL_ACTION_HOME); done() }, 600)
        } else if (attempt < 3) {
            h.postDelayed({ tryClearAll(attempt + 1, done) }, 500)
        } else {
            Prefs.log(this, "→ '모두 닫기' 버튼을 못 찾음")
            performGlobalAction(GLOBAL_ACTION_HOME); done()
        }
    }
}
