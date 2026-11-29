package kr.jwstudio.driveon.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kr.jwstudio.driveon.DriveService
import kr.jwstudio.driveon.DriveState
import kr.jwstudio.driveon.Engine
import kr.jwstudio.driveon.ig

/** 첫 설정 화면 공통 틀: 위 단계 표시, 가운데 스크롤 내용, 아래 고정 버튼 */
@Composable
fun SetupFrame(
    step: Int, onBack: (() -> Unit)?, title: String, sub: String,
    bottom: @Composable ColumnScope.() -> Unit, content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        if (step > 0) TopBar(onBack = onBack, center = { Steps(step) }) else VSpace(52.dp)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text(title, style = T.title, color = P.ink, modifier = Modifier.padding(top = 12.dp, bottom = 8.dp))
            Text(sub, style = T.body, color = P.muted, modifier = Modifier.padding(bottom = 20.dp))
            content()
            VSpace(16.dp)
        }
        Column(Modifier.padding(top = 8.dp, bottom = 16.dp)) { bottom() }
    }
}

@Composable
fun WelcomeScreen(onStart: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        VSpace(40.dp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            LogoMark(44.dp)
            Spacer(Modifier.size(8.dp))
            Wordmark(20.sp, animate = true)
        }
        Text("차에 타면 네비가 켜지고,\n내리면 알아서 꺼져요", style = T.title.copy(fontSize = 30.sp, lineHeight = 39.sp), color = P.ink, modifier = Modifier.padding(top = 28.dp, bottom = 8.dp))
        Text("한 번만 설정하면 매일 자동으로 움직여요.", style = T.body, color = P.muted)
        VSpace(32.dp)
        StoryLine(P.go, "충전기 꽂기 · 차 블루투스 연결", "네비와 자주 쓰는 앱이 바로 켜져요", true)
        StoryLine(P.go, "운전", "화면을 안 만져도 돼요", true)
        StoryLine(P.muted, "충전기 빼기 · 시동 끄기", "잠시 뒤 켰던 앱만 깔끔하게 꺼요", false)
        Spacer(Modifier.weight(1f))
        Cta("시작하기", onClick = onStart)
        Text("설정은 언제든 바꿀 수 있어요", style = T.body.copy(fontSize = 14.5.sp), color = P.muted,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 14.dp, bottom = 16.dp))
    }
}

@Composable
fun TestScreen(store: Store, onDone: () -> Unit) {
    val c = LocalContext.current
    val state by Engine.state.collectAsState()
    var success by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        store.setOnboarded(true)
        if (store.enabled) DriveService.start(c)
    }
    LaunchedEffect(state) { if (state is DriveState.Driving) success = true }
    val inf = rememberInfiniteTransition(label = "p")
    val ring by inf.animateFloat(0.5f, 1.6f, infiniteRepeatable(tween(1600), RepeatMode.Restart), label = "r")
    val how = if (store.useCharge) "지금 충전기를 꽂아 보세요." else "차 블루투스를 연결해 보세요."
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        VSpace(52.dp)
        Text(if (success) "잘 작동해요!" else "준비됐어요.\n한번 시험해 볼까요?", style = T.title.copy(fontSize = 30.sp, lineHeight = 39.sp), color = P.ink, modifier = Modifier.padding(top = 12.dp, bottom = 8.dp))
        Text(if (success) "이제 차에서도 똑같이 움직여요." else "$how ${(store.nav?.let { store.label(it) } ?: store.appsText()).ig()} 켜지면 성공이에요.", style = T.body, color = P.muted)
        VSpace(24.dp)
        Card(Modifier.padding(0.dp)) {
            Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                if (success) {
                    DoneMark(true); Spacer(Modifier.size(12.dp))
                    Column {
                        Text("시험 성공", style = T.item, color = P.ink)
                        Text("${store.appsText().ig()} 켜졌어요", style = T.sub, color = P.muted)
                    }
                } else {
                    Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(10.dp).graphicsLayer { scaleX = ring; scaleY = ring; alpha = (1.6f - ring) / 1.1f }.clip(CircleShape).border(2.dp, P.go, CircleShape))
                        Box(Modifier.size(10.dp).clip(CircleShape).background(P.go))
                    }
                    Spacer(Modifier.size(12.dp))
                    Text(if (store.useCharge) "충전기를 기다리는 중…" else "블루투스 연결을 기다리는 중…", style = T.item, color = P.go)
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Cta("완료", kind = "go", onClick = onDone)
        Text(if (success) " " else "나중에 차에서 해 볼게요", style = T.body.copy(fontSize = 14.5.sp), color = P.muted,
            modifier = Modifier.align(Alignment.CenterHorizontally).clip(CircleShape).clickable { onDone() }.padding(14.dp))
    }
}
