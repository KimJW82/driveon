package kr.jwstudio.driveon.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kr.jwstudio.driveon.DriveService
import kr.jwstudio.driveon.DriveState
import kr.jwstudio.driveon.Engine
import kr.jwstudio.driveon.Perm
import kr.jwstudio.driveon.Perms
import kr.jwstudio.driveon.Prefs
import kr.jwstudio.driveon.eul
import kr.jwstudio.driveon.ig
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun MainScreen(store: Store, go: (String) -> Unit, showGuide: () -> Unit) {
    val c = LocalContext.current
    val state by Engine.state.collectAsState()
    @Suppress("UNUSED_VARIABLE") val t = store.permTick
    val missing = Perms.missingRequired(c)
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state) {
        while (true) { now = System.currentTimeMillis(); delay(if (state is DriveState.Closing) 200 else 15_000) }
    }
    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { store.permTick++ }

    val plan = rememberPlan()
    val mode = when {
        missing.isNotEmpty() && store.enabled -> "err"
        plan == kr.jwstudio.driveon.License.Plan.Expired && state == DriveState.Idle -> "expired"
        !store.enabled -> "off"
        state is DriveState.Closing -> "wait"
        state is DriveState.Parked -> "park"
        state is DriveState.Driving -> "drive"
        else -> "idle"
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp).verticalScroll(rememberScrollState())) {
        // 머리글
        Row(Modifier.fillMaxWidth().height(60.dp), verticalAlignment = Alignment.CenterVertically) {
            LogoMark(34.dp, bob = mode == "drive")
            Spacer(Modifier.width(6.dp))
            Wordmark(20.sp, animate = true)
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(48.dp).clip(CircleShape).clickable { go("settings") }, contentAlignment = Alignment.Center) { GearIcon() }
        }

        AnimatedContent(mode, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) }, label = "hero") { m ->
            when (m) {
                "expired" -> Hero(P.waitSoft) { ExpiredHeroContent(go) }
                "err" -> Hero(P.stopSoft) {
                    Text("⚠ 자동 실행이 멈췄어요", style = T.label.copy(fontSize = 14.sp), color = P.stop)
                    Text(if (missing.size == 1) "허용 하나가\n꺼져 있어요" else "허용 ${missing.size}개가\n꺼져 있어요", style = T.hero.copy(fontSize = 28.sp, lineHeight = 34.sp), color = P.ink, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
                    Text("${if (missing.size > 1) "'${missing.first().title}' 등이" else "'${missing.first().title}'".let { q -> q + (if ("${missing.first().title}".ig().endsWith("이")) "이" else "가") }} 꺼졌어요. 폰 업데이트 뒤에 자주 생겨요.", style = T.body, color = P.muted)
                    HeroButtons {
                        HeroBtn("다시 켜기", P.stop, Color.White, Modifier.weight(1f)) {
                            val p = missing.first()
                            if (p == Perm.NOTIFY && Build.VERSION.SDK_INT >= 33) notif.launch(Manifest.permission.POST_NOTIFICATIONS)
                            else Perms.settingsIntent(c, p)?.let { c.startActivity(it) }
                        }
                    }
                    Text("왜 자꾸 꺼지나요? ›", style = T.label.copy(fontSize = 14.sp), color = P.stop,
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp).clip(RoundedCornerShape(10.dp)).clickable { showGuide() }.padding(8.dp))
                }
                "wait" -> {
                    val s = state as? DriveState.Closing
                    val left = s?.let { ((it.deadline - now) / 1000.0).coerceAtLeast(0.0) } ?: 0.0
                    Hero(P.waitSoft) {
                        Text(s?.reason ?: "연결이 끊겼어요", style = T.label.copy(fontSize = 14.sp), color = P.wait)
                        Text("${kotlin.math.ceil(left).toInt()}초 뒤 앱을 꺼요", style = T.hero, color = P.ink, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
                        Text("그 사이 다시 연결되면 그대로 둬요.", style = T.body, color = P.muted)
                        val frac = s?.let { (left / it.totalSec).toFloat().coerceIn(0f, 1f) } ?: 0f
                        Box(Modifier.padding(top = 16.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(6.dp)).background(P.ink.copy(alpha = .08f))) {
                            Box(Modifier.fillMaxWidth(frac).height(6.dp).clip(RoundedCornerShape(6.dp)).background(P.wait))
                        }
                        HeroButtons {
                            HeroBtn("지금 끄기", P.ink, P.bg, Modifier.weight(1f)) { Engine.closeNow(c) }
                            HeroBtn("계속 켜 두기", P.surface, P.ink, Modifier.weight(1f)) { Engine.keepOpen(c) }
                        }
                    }
                }
                "park" -> {
                    val s = state as? DriveState.Parked
                    val leftMin = s?.let { kotlin.math.ceil((it.killAt - now) / 60_000.0).toInt().coerceAtLeast(0) } ?: 0
                    Hero(P.goSoft) {
                        Text("정차 중", style = T.label.copy(fontSize = 14.sp), color = P.goInk)
                        Text("${leftMin}분 안에 다시 타면\n이어서 안내해요", style = T.hero.copy(fontSize = 28.sp, lineHeight = 34.sp), color = P.ink, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
                        Text("앱은 잠시 뒤에 남겨 뒀어요. 시간이 지나면 완전히 꺼요.", style = T.body, color = P.muted)
                        HeroButtons {
                            HeroBtn("지금 완전히 끄기", P.ink, P.bg, Modifier.weight(1f)) { Engine.closeNow(c) }
                        }
                    }
                }
                "drive" -> {
                    val s = state as? DriveState.Driving
                    val min = s?.let { ((now - it.since) / 60_000).toInt() } ?: 0
                    Hero(P.go) {
                        Row(verticalAlignment = Alignment.CenterVertically) { Pulse(P.onAccent); Spacer(Modifier.width(8.dp)); Text("운행 중", style = T.label.copy(fontSize = 14.sp), color = P.onAccent) }
                        Text(if (min < 1) "방금 출발했어요" else "${min}분째 운전 중", style = T.hero, color = P.onAccent, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
                        Text("${s?.source ?: ""} 연결 ${hm(s?.since ?: now)} · ${store.appsText().replace(" + ", " · ")} 실행 중", style = T.body, color = P.onAccent.copy(alpha = .9f))
                        HeroButtons {
                            HeroBtn(if (store.nav != null) "네비 열기" else "앱 열기", P.onAccent.copy(alpha = .18f), P.onAccent, Modifier.weight(1f)) { (store.nav ?: store.extras.lastOrNull())?.let { Engine.startApp(c, it) } }
                            HeroBtn("지금 끄기", Color.Black.copy(alpha = .16f), P.onAccent, Modifier.weight(1f)) { Engine.closeNow(c) }
                        }
                    }
                }
                else -> Hero(P.surface) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Toggle(store.enabled) { v -> store.setEnabled(v); if (v) DriveService.start(c) else DriveService.stop(c) }
                        Spacer(Modifier.width(10.dp))
                        Text(if (store.enabled) "자동 실행 켜짐" else "자동 실행 꺼짐", style = T.label.copy(fontSize = 14.sp), color = P.muted)
                    }
                    Text(if (store.enabled) "대기 중" else "쉬는 중", style = T.hero, color = if (store.enabled) P.ink else P.muted, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
                    Text(idleText(store, c), style = T.body, color = P.muted)
                }
            }
        }

        VSpace(12.dp)
        Card {
            RuleRow("켜기", store.triggerText()) { go("cond") }
            Divider()
            RuleRow("앱", store.appsText()) { go("apps") }
            Divider()
            RuleRow("끄기", store.closeText()) { go("settings") }
        }

        if (!Perms.accessibilityOn(c) && store.enabled && missing.isEmpty())
            Text("'켰던 앱만 깔끔하게 끄기' 허용이 꺼져 있어요. 지금은 홈 화면으로만 보내요. 켜기 ›", style = T.small, color = P.wait,
                modifier = Modifier.padding(start = 4.dp, top = 10.dp).clip(RoundedCornerShape(8.dp)).clickable { go("perms") }.padding(vertical = 4.dp))
        if (mode == "idle" || mode == "off") PlanRow(go)
        NoticeLines(go)
        ParkingCard(store, mode, go)

        GroupLabel("최근 운행")
        val trips = remember(state) { Prefs.trips(c).take(3) }
        Card(Modifier.padding(0.dp)) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                if (trips.isEmpty()) Text("아직 운행 기록이 없어요. 차에서 한 번 써 보세요.", style = T.body.copy(fontSize = 14.5.sp), color = P.muted, modifier = Modifier.padding(vertical = 14.dp))
                trips.forEachIndexed { i, (a, b) ->
                    if (i > 0) Divider()
                    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                        Text("${dayLabel(a)} ${hm(a)} — ${hm(b)}", style = T.body.copy(fontSize = 14.5.sp), color = P.ink, modifier = Modifier.weight(1f))
                        Text("${((b - a) / 60_000)}분", style = T.body.copy(fontSize = 14.5.sp), color = P.muted)
                    }
                }
            }
        }
        if (mode == "idle" || mode == "off" || mode == "expired") BannerAd()
        if (mode == "drive") Text("운행 중에는 광고를 보여 주지 않아요", style = T.small, color = P.muted, modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 18.dp))
        VSpace(24.dp)
    }
}

private fun idleText(store: Store, c: android.content.Context): String {
    val apps = store.appsText().replace(" + ", " · ")
    if (!store.enabled) return "켜 두면 차에 연결될 때 ${apps.eul()} 켜요."
    val dev = store.btDevices.joinToString(", ") { Prefs.btName(c, it) }
    val bt = store.useBt && store.btDevices.isNotEmpty()
    val cond = when {
        store.useCharge && bt -> "충전기를 꽂거나 ${dev}에 연결되면"
        store.useCharge -> "충전기를 꽂으면"
        bt -> "${dev}에 연결되면"
        else -> "켜는 조건을 고르면"
    }
    return "$cond ${apps.eul()} 켜요."
}

@Composable
private fun ParkingCard(store: Store, mode: String, go: (String) -> Unit) {
    val c = LocalContext.current
    @Suppress("UNUSED_VARIABLE") val t = store.permTick
    val enable0 = rememberParkingEnabler(store)
    rememberPlan()
    val pro = kr.jwstudio.driveon.License.pro(c)
    val enable = { if (pro) enable0() else go("paywall") }
    if (mode == "drive" || mode == "wait") return
    val p = remember(mode, t) { Prefs.parking(c) }
    GroupLabel("주차 위치", extra = { Pill(if (pro && !kr.jwstudio.driveon.License.lifetime(c)) "체험 중 무료" else "평생 이용권", "pro") })
    Card {
        if (!pro && p == null) {
            Row64("내리면 주차 위치 저장하기", "평생 이용권으로 쓸 수 있어요", onClick = enable, trailing = { SmallBtn("보기") { enable() } })
        } else if (!store.parkingOn || !kr.jwstudio.driveon.Parking.ready(c)) {
            Row64("내리면 주차 위치 저장하기", "\"어디 댔더라?\" 걱정 끝", onClick = enable, trailing = { SmallBtn("켜기") { enable() } })
        } else if (p == null) {
            Row64("다음에 내릴 때 저장할게요", "충전기를 빼거나 차 블루투스가 끊기면 저장해요")
        } else {
            Row64("${dayLabel(p.third)} ${hm(p.third)}에 주차", "눌러서 지도에서 보기", onClick = {
                try { c.startActivity(kr.jwstudio.driveon.Parking.viewIntent(c, p.first, p.second)) } catch (_: Exception) {}
            }, trailing = { SmallBtn("지도") { try { c.startActivity(kr.jwstudio.driveon.Parking.viewIntent(c, p.first, p.second)) } catch (_: Exception) {} } })
        }
    }
}

@Composable
private fun Hero(bg: Color, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(bg).padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 20.dp), content = content)
}

@Composable
private fun HeroButtons(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), content = content)
}

@Composable
private fun HeroBtn(text: String, bg: Color, fg: Color, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.height(52.dp).clip(RoundedCornerShape(14.dp)).background(bg).press(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(text, style = T.button.copy(fontSize = 15.5.sp), color = fg)
    }
}

@Composable
private fun RuleRow(k: String, v: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(k, style = T.label, color = P.muted, modifier = Modifier.width(44.dp))
        Text(v, style = T.item.copy(fontSize = 15.5.sp), color = P.ink, modifier = Modifier.weight(1f))
        Text("›", style = T.title.copy(fontSize = 22.sp, fontWeight = FontWeight.Normal), color = P.muted)
    }
}

@Composable
fun Pulse(color: Color) {
    val inf = rememberInfiniteTransition(label = "pulse")
    val r by inf.animateFloat(0.6f, 1.8f, infiniteRepeatable(tween(1800), RepeatMode.Restart), label = "r")
    Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(10.dp).graphicsLayer { scaleX = r; scaleY = r; alpha = ((1.8f - r) / 1.2f).coerceIn(0f, 1f) }.clip(CircleShape).border(2.dp, color, CircleShape))
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
    }
}

@Composable
fun GearIcon() {
    val ink = P.ink
    androidx.compose.foundation.Canvas(Modifier.size(24.dp).graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }) {
        val c = center
        val rOut = size.minDimension * 0.36f
        val tooth = size.minDimension * 0.13f
        for (i in 0 until 8) {
            val a = Math.toRadians(i * 45.0)
            val dx = kotlin.math.cos(a).toFloat(); val dy = kotlin.math.sin(a).toFloat()
            drawLine(ink, androidx.compose.ui.geometry.Offset(c.x + dx * rOut * 0.8f, c.y + dy * rOut * 0.8f),
                androidx.compose.ui.geometry.Offset(c.x + dx * (rOut + tooth), c.y + dy * (rOut + tooth)),
                strokeWidth = size.minDimension * 0.15f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        }
        drawCircle(ink, rOut)
        drawCircle(androidx.compose.ui.graphics.Color.Transparent, rOut * 0.42f, blendMode = androidx.compose.ui.graphics.BlendMode.Clear)
    }
}

private val hmFmt = SimpleDateFormat("HH:mm", Locale.KOREA)
private val mdFmt = SimpleDateFormat("M월 d일", Locale.KOREA)
fun hm(t: Long): String = hmFmt.format(t)
fun dayLabel(t: Long): String {
    val a = Calendar.getInstance().apply { timeInMillis = t }
    val n = Calendar.getInstance()
    val days = ((n.apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0) }.timeInMillis - a.apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0) }.timeInMillis) / 86_400_000L).toInt()
    return when (days) { 0 -> "오늘"; 1 -> "어제"; else -> mdFmt.format(t) }
}
