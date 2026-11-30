package kr.jwstudio.driveon.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kr.jwstudio.driveon.Engine
import kr.jwstudio.driveon.Perms
import kr.jwstudio.driveon.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// ---------------- 설정 ----------------

@Composable
fun SettingsScreen(store: Store, back: () -> Unit, go: (String) -> Unit) {
    val c = LocalContext.current
    @Suppress("UNUSED_VARIABLE") val t = store.permTick
    val acc = Perms.accessibilityOn(c)
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        TopBar("설정", onBack = back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            GroupLabel("기본")
            Card {
                Row64("켤 앱", trailing = { Value(store.appsText()) }, onClick = { go("apps") })
                Divider()
                Row64("켜는 조건", trailing = { Value(store.triggerText()) }, onClick = { go("cond") })
            }
            GroupLabel("끌 때")
            Card {
                Row64("끄기 전에 기다리기", "잠깐 빠졌다 다시 꽂혀도 안 꺼져요")
                Segmented(listOf(0, 5, 10, 30, 60), store.closeDelay, { delayText(it) }) { store.setCloseDelay(it) }
                Divider()
                Row64("켰던 앱만 끄기", if (acc) "다른 앱은 그대로 둬요 · 추천" else "접근성 허용이 필요해요 · 추천", selected = store.closeMode == 0,
                    onClick = { store.setCloseMode(0) }, trailing = { Radio(store.closeMode == 0) })
                Divider()
                Row64("최근 앱 모두 닫기", "가장 확실하지만 다른 앱도 닫혀요", selected = store.closeMode == 1,
                    onClick = { store.setCloseMode(1) }, trailing = { Radio(store.closeMode == 1) })
            }
            GroupLabel("잠깐 정차 (휴게소 등)")
            Card {
                Row64("다시 타면 하던 안내 이어서", "이 시간 안에는 앱을 끄지 않고 뒤에 남겨 둬요")
                Segmented(listOf(0, 5, 10, 30), store.resumeMin, { if (it == 0) "안 함" else "${it}분" }) { store.setResumeMin(it) }
            }
            if (!acc) Text("'켰던 앱만 깔끔하게 끄기' 허용이 꺼져 있어 지금은 홈 화면으로만 보내요.", style = T.small, color = P.wait,
                modifier = Modifier.padding(start = 4.dp, top = 10.dp).clickable { go("perms") })
            val pro = rememberPlan().let { kr.jwstudio.driveon.License.pro(c) }
            GroupLabel("운전 편의", extra = { Pill(if (pro && !kr.jwstudio.driveon.License.lifetime(c)) "체험 중 무료" else "평생 이용권", "pro") })
            val enablePark0 = rememberParkingEnabler(store)
            val enablePark = { if (pro) enablePark0() else go("paywall") }
            Card {
                Row64("자주 가는 곳", if (!pro) "평생 이용권으로 쓸 수 있어요" else if (store.home != null || store.work != null || store.favorites.isNotEmpty()) "탈 때 집·회사·즐겨찾기 중 고르기" else "탈 때 목적지를 한 번에 고르기", trailing = { Chev() }, onClick = { go(if (pro) "routes" else "paywall") })
                Divider()
                Row64("내리면 주차 위치 저장", if (store.parkingOn && kr.jwstudio.driveon.Parking.ready(c)) "켜짐" else "위치 '항상 허용'이 필요해요",
                    trailing = { Toggle(pro && store.parkingOn && kr.jwstudio.driveon.Parking.ready(c)) { v -> if (v) enablePark() else store.setParkingOn(false) } })
                Divider()
                Row64("내리면 화면 끄기", if (acc) "앱을 끈 뒤 화면을 잠가요" else "접근성 허용이 필요해요", trailing = { Toggle(pro && store.screenOff) { if (pro) store.setScreenOff(it) else go("paywall") } })
            }
            GroupLabel("기타")
            Card {
                Row64("허용 상태", trailing = { Value(if (Perms.missingRequired(c).isEmpty()) "모두 켜짐" else "확인 필요") }, onClick = { go("perms") })
                Divider()
                Row64("평생 이용권", trailing = { Value(planText(c)) }, onClick = { go("paywall") })
                Divider()
                Row64("도움말 · 자주 묻는 질문", trailing = { Chev() }, onClick = { go("help") })
            }
            Text("DriveSwitch ${versionName(c)}", style = T.small, color = P.muted,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 20.dp, bottom = 24.dp).clickable { go("log") })
        }
    }
}

fun versionName(c: android.content.Context): String = try { c.packageManager.getPackageInfo(c.packageName, 0).versionName ?: "" } catch (_: Exception) { "" }

@Composable
private fun Value(s: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(s, style = T.body.copy(fontSize = 14.5.sp), color = P.muted, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 180.dp))
        Chev()
    }
}

@Composable
fun Chev() = Text(" ›", style = T.title.copy(fontSize = 22.sp, fontWeight = FontWeight.Normal), color = P.muted)

@Composable
fun <V> Segmented(options: List<V>, selected: V, label: (V) -> String, onPick: (V) -> Unit) {
    Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(P.surface2).padding(3.dp)) {
        options.forEach { o ->
            val on = o == selected
            Box(Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(9.dp)).background(if (on) P.surface else P.surface2).clickable { onPick(o) },
                contentAlignment = Alignment.Center) {
                Text(label(o), style = T.label.copy(fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold), color = if (on) P.ink else P.muted)
            }
        }
    }
}

// ---------------- 편집 화면 (첫 설정 부품 재사용) ----------------

@Composable
fun EditScreen(title: String, back: () -> Unit, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        TopBar(title, onBack = back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { VSpace(6.dp); content(); VSpace(24.dp) }
    }
}

// ---------------- 앱 고르기 ----------------

@Composable
fun AppPicker(title: String, exclude: Set<String>, back: () -> Unit, navFirst: Boolean = true, onPick: (String) -> Unit) {
    val c = LocalContext.current
    val apps by produceState<List<AppInfo>?>(null) { value = withContext(Dispatchers.IO) { launchableApps(c) } }
    var q by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        TopBar(title, left = "✕", onBack = back)
        Box(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(14.dp)).background(P.surface).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
            if (q.isEmpty()) Text("앱 이름 검색", style = T.body, color = P.muted)
            BasicTextField(q, { q = it }, singleLine = true, textStyle = T.body.copy(color = P.ink), cursorBrush = SolidColor(P.go), modifier = Modifier.fillMaxWidth())
        }
        VSpace(12.dp)
        val list = apps
        if (list == null) Text("앱 목록을 불러오는 중…", style = T.body, color = P.muted, modifier = Modifier.padding(16.dp))
        else {
            val known = Engine.KNOWN_NAVS.keys
            val shown = list.filter { it.pkg !in exclude && (q.isBlank() || it.label.contains(q, ignoreCase = true)) }
                .sortedWith(compareBy({ navFirst && it.pkg !in known }, { it.label }))
            LazyColumn(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(P.surface)) {
                items(shown, key = { it.pkg }) { a ->
                    Row64(a.label, if (navFirst && a.pkg in known) "네비" else null, onClick = { onPick(a.pkg) }, leading = { AppIcon(a.pkg) })
                    Divider()
                }
            }
            VSpace(16.dp)
        }
    }
}

// ---------------- 도움말 ----------------

private val FAQ = listOf(
    "충전기를 꽂아도 안 켜져요" to "메인 화면이 빨간색이면 '다시 켜기'를 눌러 주세요. 흰색인데도 안 켜지면 '켜는 조건'에 충전이 켜져 있는지 확인해 주세요. 삼성폰이라면 아래 '삼성폰 설정 안내'도 해 주세요.",
    "내려도 앱이 안 꺼져요" to "'켰던 앱만 깔끔하게 끄기'(접근성) 허용을 켜 주세요. 이 허용이 없으면 홈 화면으로만 보내서, 길안내 중인 네비는 계속 켜져 있을 수 있어요.",
    "잠깐 정차했는데 꺼졌어요" to "설정 › '끄기 전에 기다리기'를 30초나 1분으로 늘려 주세요. 그 사이 다시 연결되면 끄지 않아요. 꺼지기 직전 알림의 '계속 켜 두기'를 눌러도 돼요.",
    "배터리를 많이 쓰나요?" to "아니요. 충전·블루투스 연결 신호만 기다려요. 위치를 추적하거나 화면을 계속 보지 않아요.",
    "이용권을 다른 폰에서도 쓸 수 있나요?" to "같은 구글 계정이면 이용권 화면의 '구매 복원'으로 다시 쓸 수 있어요.",
)

@Composable
fun HelpScreen(back: () -> Unit, showGuide: () -> Unit, go: (String) -> Unit) {
    val c = LocalContext.current
    var open by remember { mutableStateOf(0) }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        TopBar("도움말", onBack = back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            VSpace(6.dp)
            Card {
                FAQ.forEachIndexed { i, (q, a) ->
                    if (i > 0) Divider()
                    Column(Modifier.fillMaxWidth().clickable { open = if (open == i) -1 else i }.padding(16.dp).animateContentSize()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(q, style = T.item.copy(fontSize = 15.5.sp), color = P.ink, modifier = Modifier.weight(1f))
                            Text(if (open == i) "⌃" else "⌄", style = T.item, color = P.muted)
                        }
                        if (open == i) Text(a, style = T.body.copy(fontSize = 14.sp, lineHeight = 21.sp), color = P.muted, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            }
            VSpace(12.dp)
            Card { Row64(if (Perms.isSamsung()) "삼성폰 설정 안내" else "절전 설정 안내", "앱이 잠들지 않게 하는 방법", onClick = showGuide, trailing = { Chev() }) }
            VSpace(12.dp)
            Card { Row64("동작 기록 보기", "문의할 때 함께 보내 주시면 빨라요", onClick = { go("log") }, trailing = { Chev() }) }
            VSpace(20.dp)
        }
        Cta("문의하기 (이메일)", kind = "ghost") {
            val i = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).putExtra(Intent.EXTRA_SUBJECT, "[DriveSwitch ${versionName(c)}] 문의")
                .putExtra(Intent.EXTRA_TEXT, "\n\n---\n최근 기록\n" + Prefs.logs(c).take(20).joinToString("\n"))
            try { c.startActivity(i) } catch (_: Exception) { Toast.makeText(c, "메일 앱이 없어요", Toast.LENGTH_SHORT).show() }
        }
        VSpace(16.dp)
    }
}

@Composable
fun GuideSheetContent(onOpen: () -> Unit) {
    val samsung = Perms.isSamsung()
    Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
        Text(if (samsung) "삼성폰에서 안 꺼지게 하기" else "앱이 잠들지 않게 하기", style = T.title.copy(fontSize = 22.sp), color = P.ink, modifier = Modifier.padding(bottom = 6.dp))
        Text(if (samsung) "삼성폰은 배터리를 아끼려고 앱을 잠재워요. 2가지만 바꾸면 돼요." else "일부 폰은 배터리를 아끼려고 앱을 잠재워요.", style = T.body, color = P.muted, modifier = Modifier.padding(bottom = 8.dp))
        GuideStep(1, "DriveSwitch 배터리를 '제한 없음'으로", if (samsung) "앱 정보 › 배터리 › 제한 없음" else "앱 정보 › 배터리 › 제한 없음")
        Divider()
        GuideStep(2, "'사용하지 않는 앱 절전'에서 빼기", if (samsung) "설정 › 배터리 › 백그라운드 사용 제한" else "설정 › 배터리 › 절전 예외")
        VSpace(14.dp)
        Cta("설정 화면 열기", onClick = onOpen)
    }
}

@Composable
private fun GuideStep(n: Int, text: String, path: String) {
    Row(Modifier.padding(vertical = 12.dp)) {
        Box(Modifier.size(26.dp).clip(CircleShape).background(P.ink), contentAlignment = Alignment.Center) { Text("$n", style = T.label, color = P.bg) }
        Column(Modifier.padding(start = 12.dp)) {
            Text(text, style = T.item.copy(fontSize = 15.sp), color = P.ink)
            Text(path, style = T.label.copy(fontSize = 13.sp), color = P.muted, modifier = Modifier.padding(top = 6.dp).clip(RoundedCornerShape(6.dp)).background(P.surface2).padding(horizontal = 8.dp, vertical = 2.dp))
        }
    }
}

// ---------------- 동작 기록 ----------------

@Composable
fun LogScreen(back: () -> Unit) {
    val c = LocalContext.current
    val logs = remember { Prefs.logs(c) }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        TopBar("동작 기록", onBack = back)
        DebugTools()
        LazyColumn(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(P.surface).padding(16.dp)) {
            if (logs.isEmpty()) item { Text("아직 기록이 없어요", style = T.body, color = P.muted) }
            items(logs) { Text(it, style = T.small.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp), color = P.ink, modifier = Modifier.padding(vertical = 3.dp)) }
        }
        VSpace(16.dp)
    }
}
