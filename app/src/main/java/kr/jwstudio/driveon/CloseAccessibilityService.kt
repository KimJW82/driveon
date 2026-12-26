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

    override fun onServiceConnected() {
        instance = this
        Prefs.log(this, "앱 끄기(접근성) 연결됨")
        // 부팅 알림보다 먼저 붙는다 → 폰이 막 켜졌으면 감시도 바로 시작
        if (DriveService.justBooted() && Prefs.enabled(this)) DriveService.start(this, boot = true)
    }
    override fun onUnbind(intent: android.content.Intent?): Boolean { instance = null; return super.onUnbind(intent) }
    override fun onDestroy() { instance = null; super.onDestroy() }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    /** 지금 화면 그대로 읽기: 시스템이 기억해 둔 옛 화면 정보를 지우고 가져온다 (안 지우면 닫힌 카드가 계속 보임) */
    private fun freshRoot(): AccessibilityNodeInfo? {
        if (Build.VERSION.SDK_INT >= 33) clearCache()
        return rootInActiveWindow?.also { it.refresh() }
    }

    fun goHome() { performGlobalAction(GLOBAL_ACTION_HOME) }

    fun lockScreen() {
        if (Build.VERSION.SDK_INT >= 28) h.postDelayed({ performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN); Prefs.log(this, "→ 화면 끔") }, 600)
    }

    // ---------- 켰던 앱만 끄기 ----------

    fun closeTasks(apps: List<Pair<String, String>>, done: () -> Unit) {
        val remaining = apps.toMutableList()
        performGlobalAction(GLOBAL_ACTION_RECENTS)
        h.postDelayed({ step(remaining, 0, done) }, if (Perms.isXiaomi()) 1400 else 900)
    }

    /** tries: 같은 카드를 민 횟수 (위로 밀어 안 없어지면 옆으로 — 샤오미 세로 배열) */
    private fun step(remaining: MutableList<Pair<String, String>>, scrolls: Int, done: () -> Unit, tries: Int = 0, last: String? = null) {
        if (remaining.isEmpty()) { Health.ok(this); finishRecents(done); return }
        val root = freshRoot()
        val labels = remaining.map { it.second }.toSet()
        val x = if (tries < 2) root?.let { findDismissButton(it, labels) } else null
        val card = if (x == null) root?.let { findCard(it, labels) } else null
        if (x != null) {
            // LG 등 안드로이드 9 이하: 카드마다 있는 ✕ 버튼을 누름
            val (btn, label) = x
            btn.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            h.postDelayed({
                if (freshRoot()?.let { findDismissButton(it, setOf(label)) } == null) {
                    remaining.removeAll { it.second == label }
                    Prefs.log(this, "→ $label 닫음")
                    step(remaining, scrolls, done)
                } else step(remaining, scrolls, done, tries + 1)
            }, 700)
        } else if (card == null && last != null) {
            // 방금 민 카드가 이제 안 보임 = 닫힘 (닫히는 애니메이션이 늦게 끝난 경우)
            remaining.removeAll { it.second == last }
            Prefs.log(this, "→ $last 닫음")
            step(remaining, scrolls, done)
        } else if (card != null) {
            val (node, label) = card
            val r = Rect(); node.getBoundsInScreen(r)
            val dm = resources.displayMetrics
            r.intersect(0, 0, dm.widthPixels, dm.heightPixels)
            val after = {
                h.postDelayed({
                    // 정말 없어졌는지 확인하고 나서 '닫음'으로 기록
                    if (freshRoot()?.let { findCard(it, setOf(label)) } == null) {
                        remaining.removeAll { it.second == label }
                        Prefs.log(this, "→ $label 닫음")
                        step(remaining, scrolls, done)
                    } else if (tries < 2) step(remaining, scrolls, done, tries + 1, label)
                    else giveUp(remaining, "카드가 밀리지 않음", done)
                }, 1000)
                Unit
            }
            // 카드가 화면 폭 절반보다 좁으면 두 줄 세로 배열(샤오미) → 옆으로 밀어야 닫힘, 위로 밀면 목록만 넘어감
            val sideFirst = r.width() < dm.widthPixels * 0.5f && Perms.isXiaomi()
            if ((tries % 2 == 0) != sideFirst) swipe(r.exactCenterX(), r.exactCenterY(), r.exactCenterX(), (r.top - r.height() * 0.2f).coerceAtLeast(10f), after = after)
            else swipe(r.exactCenterX(), r.exactCenterY(), if (r.exactCenterX() < dm.widthPixels / 2f) 5f else dm.widthPixels - 5f, r.exactCenterY(), after = after)
        } else if (scrolls < 3 && (Perms.isXiaomi() || Build.VERSION.SDK_INT <= 28)) {
            // 세로 배열(샤오미·LG)에서는 옆으로 밀면 다른 앱이 닫힐 수 있다 → 밀지 않고 화면이 뜨기를 기다리거나 목록만 넘김
            if (scrolls > 0) root?.let { findScrollable(it) }?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
            h.postDelayed({ step(remaining, scrolls + 1, done) }, 600)
        } else if (scrolls < 3) {
            // 오른쪽(최근 앱 쪽)으로 넘겨 보며 찾기
            val dm = resources.displayMetrics
            val y = dm.heightPixels * 0.45f
            swipe(dm.widthPixels * 0.8f, y, dm.widthPixels * 0.2f, y, 300) { h.postDelayed({ step(remaining, scrolls + 1, done) }, 500) }
        } else {
            giveUp(remaining, "최근 앱 화면에서 못 찾음", done)
        }
    }

    private fun giveUp(remaining: MutableList<Pair<String, String>>, why: String, done: () -> Unit) {
        Prefs.log(this, "→ $why → 백그라운드 종료로 대신함")
        remaining.forEach { (pkg, _) -> Engine.killBg(this, pkg) }
        Health.closeFailed(this, remaining.map { it.second }, why)
        remaining.clear()
        finishRecents(done)
    }

    /** 제목이 앱 이름인 카드의 ✕(dismiss_task) 버튼 */
    private fun findDismissButton(root: AccessibilityNodeInfo, labels: Set<String>): Pair<AccessibilityNodeInfo, String>? {
        for (l in labels) for (t in root.findAccessibilityNodeInfosByText(l)) {
            if (t.text?.toString()?.trim() != l || t.viewIdResourceName?.endsWith("/title") != true) continue
            var p = t.parent
            repeat(3) {
                val b = p?.let { firstById(it, "/dismiss_task") }
                if (b != null && b.refresh()) return b to l
                p = p?.parent
            }
        }
        return null
    }

    private fun firstById(root: AccessibilityNodeInfo, suffix: String): AccessibilityNodeInfo? {
        val q = ArrayDeque<AccessibilityNodeInfo>(); q.add(root)
        while (q.isNotEmpty()) { val n = q.removeFirst(); if (n.viewIdResourceName?.endsWith(suffix) == true) return n; for (i in 0 until n.childCount) n.getChild(i)?.let { q.add(it) } }
        return null
    }

    private fun findScrollable(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val q = ArrayDeque<AccessibilityNodeInfo>(); q.add(root)
        while (q.isNotEmpty()) { val n = q.removeFirst(); if (n.isScrollable) return n; for (i in 0 until n.childCount) n.getChild(i)?.let { q.add(it) } }
        return null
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
                // 샤오미 카드 이름은 "앱 이름,잠금 해제됨" / "앱 이름,잠김"
                val miui = labels.firstOrNull { l -> desc.startsWith("$l,") }
                val hit = miui ?: labels.firstOrNull { l -> desc == l || desc.startsWith("$l ") || desc.endsWith(" $l") }
                if (hit != null && n.refresh() && n.isVisibleToUser) {
                    val r = Rect(); n.getBoundsInScreen(r)
                    if (r.height() >= (if (miui != null) minH / 2 else minH) && r.width() > 40) return n to hit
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
        val root = freshRoot()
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
