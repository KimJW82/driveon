package kr.jwstudio.driveon.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import kr.jwstudio.driveon.DriveService
import kr.jwstudio.driveon.Notifs
import kr.jwstudio.driveon.Perms

/** 화면 이동: 간단한 스택 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App() {
    val c = LocalContext.current
    val store = remember { Store(c) }
    var stack by remember { mutableStateOf(listOf(if (store.onboarded) "main" else "welcome")) }
    var forward by remember { mutableStateOf(true) }
    var guide by remember { mutableStateOf(false) }
    val top = stack.last()

    fun go(s: String) { forward = true; stack = stack + s }
    fun back() { forward = false; if (stack.size > 1) stack = stack.dropLast(1) }
    fun reset(s: String) { forward = true; stack = listOf(s) }

    LifecycleResumeEffect(Unit) {
        store.permTick++
        if (store.onboarded && store.enabled) DriveService.start(c)
        if (Perms.missingRequired(c).isEmpty()) Notifs.clearProblem(c)
        onPauseOrDispose { }
    }
    BackHandler(enabled = stack.size > 1) { back() }
    // 알림에서 특정 화면으로
    val req by kr.jwstudio.driveon.MainActivity.openScreen.collectAsState()
    androidx.compose.runtime.LaunchedEffect(req) {
        val r = req ?: return@LaunchedEffect
        kr.jwstudio.driveon.MainActivity.openScreen.value = null
        if (store.onboarded) { if (r == "main") reset("main") else { reset("main"); go(r) } }
    }

    Box(Modifier.fillMaxSize().background(P.bg).safeDrawingPadding().imePadding()) {
        AnimatedContent(top, transitionSpec = {
            val dir = if (forward) 1 else -1
            (slideInHorizontally(tween(260)) { it / 6 * dir } + fadeIn(tween(220))) togetherWith
                (slideOutHorizontally(tween(220)) { -it / 8 * dir } + fadeOut(tween(160)))
        }, label = "nav") { screen ->
            when (screen) {
                "welcome" -> WelcomeScreen { go("s1") }
                "s1" -> SetupFrame(1, ::back, "무엇을 켤까요?", "이 폰에 설치된 네비를 찾았어요.",
                    bottom = { Cta("다음", enabled = store.appsReady()) { go("s2") } }) {
                    AppsContent(store, onPickNav = { go("pick-nav") }, onAddExtra = { go("pick-extra") })
                }
                "s2" -> SetupFrame(2, ::back, "언제 켤까요?", "둘 다 고르면 하나만 돼도 켜져요.",
                    bottom = { Cta("다음", enabled = condReady(store)) { go("s3") } }) { CondContent(store) }
                "s3" -> {
                    @Suppress("UNUSED_VARIABLE") val t = store.permTick
                    val req = Perms.applicable().filter { it.required }
                    val done = req.count { Perms.granted(c, it) }
                    SetupFrame(3, ::back, "허용이 ${req.size}가지 필요해요", "하나씩 눌러 켜고 돌아오면 자동으로 체크돼요.",
                        bottom = { Cta(if (done == req.size) "다음" else "$done / ${req.size} 완료", enabled = done == req.size) { go("test") } }) { PermContent(store) }
                }
                "test" -> TestScreen(store) { reset("main") }
                "main" -> MainScreen(store, ::go) { guide = true }
                "settings" -> SettingsScreen(store, ::back, ::go)
                "apps" -> EditScreen("켤 앱", ::back) {
                    rememberPlan()
                    AppsContent(store, onPickNav = { go("pick-nav") }, onAddExtra = {
                        if (!kr.jwstudio.driveon.License.pro(c) && store.extras.isNotEmpty()) go("paywall") else go("pick-extra")
                    })
                    if (!kr.jwstudio.driveon.License.pro(c) && store.extras.size > 1)
                        Text("무료로는 같이 켤 앱 1개(맨 위)만 켜요. 평생 이용권이면 모두 켜요.", style = T.small, color = P.wait, modifier = androidx.compose.ui.Modifier.padding(start = 4.dp, top = 10.dp))
                }
                "cond" -> EditScreen("켜는 조건", ::back) { CondContent(store) }
                "perms" -> EditScreen("허용 상태", ::back) { PermContent(store) }
                "pick-nav" -> AppPicker("네비 고르기", emptySet(), ::back) { store.setNav(it); back() }
                "pick-extra" -> AppPicker("같이 켤 앱 추가", (store.extras + listOfNotNull(store.nav)).toSet(), ::back, navFirst = false) { store.addExtra(it); back() }
                "routes" -> RouteScreen(store, ::back)
                "help" -> HelpScreen(::back, { guide = true }, ::go)
                "paywall" -> PaywallScreen(::back)
                "log" -> LogScreen(::back)
                else -> Text(screen)
            }
        }
    }

    if (guide) ModalBottomSheet(onDismissRequest = { guide = false }, containerColor = P.surface) {
        GuideSheetContent { guide = false; c.startActivity(Perms.appDetails(c)) }
    }
}
