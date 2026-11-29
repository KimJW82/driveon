package kr.jwstudio.driveon.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kr.jwstudio.driveon.Engine
import kr.jwstudio.driveon.Parking
import kr.jwstudio.driveon.Routes
import kr.jwstudio.driveon.eun
import kr.jwstudio.driveon.ro
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 주차 위치 허용 흐름: 안내(명시적 고지) → 앱 사용 중 위치 → '항상 허용'
 * 구글 정책상 백그라운드 위치는 이유를 먼저 설명해야 한다.
 */
@Composable
fun rememberParkingEnabler(store: Store): () -> Unit {
    val c = LocalContext.current
    var step by remember { mutableStateOf(0) } // 0 없음, 1 안내, 2 항상 허용 안내
    val bg = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        store.permTick++
        if (Parking.ready(c)) store.setParkingOn(true)
        else Toast.makeText(c, "'항상 허용'을 골라야 내릴 때 위치를 저장할 수 있어요", Toast.LENGTH_LONG).show()
    }
    val fg = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        store.permTick++
        if (r.values.any { it }) { if (Parking.bgOk(c)) store.setParkingOn(true) else step = 2 }
    }
    if (step == 1) AlertDialog(
        onDismissRequest = { step = 0 }, containerColor = P.surface,
        title = { Text("주차 위치 저장", style = T.item.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold), color = P.ink) },
        text = { Text("차에서 내리는 순간(충전기·블루투스가 끊길 때) 한 번만 위치를 잡아 이 폰에 저장해요.\n\n앱을 닫아 둔 상태에서도 동작해야 해서 위치를 '항상 허용'으로 해 주셔야 해요. 위치는 서버로 보내지 않고, 운전 중에는 위치를 추적하지 않아요.", style = T.body, color = P.ink) },
        confirmButton = { TextButton(onClick = { step = 0; fg.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }) { Text("계속", style = T.label.copy(fontSize = 15.sp), color = P.go) } },
        dismissButton = { TextButton(onClick = { step = 0 }) { Text("나중에", style = T.label.copy(fontSize = 15.sp), color = P.muted) } },
    )
    if (step == 2) AlertDialog(
        onDismissRequest = { step = 0 }, containerColor = P.surface,
        title = { Text("한 단계 남았어요", style = T.item.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold), color = P.ink) },
        text = { Text("다음 화면에서 위치 권한을 '항상 허용'으로 바꿔 주세요.", style = T.body, color = P.ink) },
        confirmButton = { TextButton(onClick = { step = 0; if (Build.VERSION.SDK_INT >= 29) bg.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION) }) { Text("바꾸러 가기", style = T.label.copy(fontSize = 15.sp), color = P.go) } },
        dismissButton = { TextButton(onClick = { step = 0 }) { Text("나중에", style = T.label.copy(fontSize = 15.sp), color = P.muted) } },
    )
    return {
        when {
            Parking.ready(c) -> store.setParkingOn(true)
            Parking.fgOk(c) -> step = 2
            else -> step = 1
        }
    }
}

// ---------------- 자주 가는 곳 (목적지 빠른 선택) ----------------

@Composable
fun RouteScreen(store: Store, back: () -> Unit) {
    val nav = store.nav
    val ok = Routes.supported(nav)
    EditScreen("자주 가는 곳", back) {
        Text("차에 타면 네비 위에 큰 버튼이 몇 초간 떠요. 누르면 그곳으로 바로 안내하고, 안 누르면 평소처럼 지도만 보여요.", style = T.body, color = P.muted, modifier = Modifier.padding(start = 4.dp, bottom = 12.dp))
        Card {
            Row64("탈 때 목적지 고르기", if (ok) "${store.label(nav).ro()} 안내해요" else "${store.label(nav).eun()} 아직 준비 중이에요",
                trailing = { Toggle(store.quickPick && ok) { if (ok) store.setQuickPick(it) } })
        }
        if (!ok) Text("지금 지원: 네이버 지도 · TMAP · 카카오내비 · 카카오맵", style = T.small, color = P.wait, modifier = Modifier.padding(start = 4.dp, top = 10.dp))
        GroupLabel("집 · 회사")
        PlaceEditor(store, "home", "집")
        VSpace(10.dp)
        PlaceEditor(store, "work", "회사")
        GroupLabel("즐겨찾기", extra = { Text("· 최대 3곳", style = T.sub, color = P.muted) })
        FavEditor(store)
        GroupLabel("고급")
        Card {
            Row64("출퇴근 시간엔 자동 출발", "평일 아침 회사, 저녁 집으로 고르지 않아도 바로 안내해요. 다른 곳에 갈 땐 직접 바꿔야 해요.",
                trailing = { Toggle(store.autoRoute && ok) { if (ok) store.setAutoRoute(it) } })
        }
        VSpace(8.dp)
    }
}

@Composable
private fun SearchBox(onFound: (Triple<String, Double, Double>, String) -> Unit, onCancel: (() -> Unit)?) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    val kb = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    fun search() {
        if (q.isBlank() || busy) return
        busy = true; err = null
        kb?.hide()
        scope.launch {
            val r = withContext(Dispatchers.IO) { Routes.geocode(c, q.trim()) }
            busy = false
            if (r == null) err = "정확한 위치를 찾지 못했어요. 도로명 주소나 '오산시 ○○'처럼 지역을 붙여 다시 써 주세요."
            else { onFound(r, q.trim()); q = "" }
        }
    }
    Column(Modifier.padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.layout.Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(12.dp)).background(P.surface2).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
                if (q.isEmpty()) Text("주소 또는 건물 이름", style = T.body, color = P.muted)
                BasicTextField(q, { q = it; err = null }, singleLine = true, textStyle = T.body.copy(color = P.ink), cursorBrush = SolidColor(P.go),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { search() }),
                    modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.width(8.dp))
            SmallBtn(if (busy) "찾는 중" else "찾기") { search() }
        }
        err?.let { Text(it, style = T.small, color = P.stop, modifier = Modifier.padding(top = 8.dp)) }
        if (onCancel != null) Text("취소", style = T.label, color = P.muted, modifier = Modifier.padding(top = 10.dp).clickable { onCancel() })
    }
}

@Composable
private fun PlaceEditor(store: Store, kind: String, title: String) {
    val c = LocalContext.current
    val cur = if (kind == "home") store.home else store.work
    var editing by remember(cur) { mutableStateOf(false) }
    Card {
        if (cur != null && !editing) {
            Row64(title, cur.first, trailing = { SmallBtn("바꾸기", filled = false) { editing = true } })
            Divider()
            Row(Modifier.fillMaxWidth().clickable {
                val nav = store.nav ?: return@clickable
                Engine.startRoute(c, nav, cur.first, cur.second, cur.third, kind)
            }.padding(16.dp)) { Text("${if (kind == "home") "집으로" else "회사로"} 안내 시험해 보기 ›", style = T.label.copy(fontSize = 14.5.sp), color = P.go) }
        } else {
            Text(title, style = T.item, color = P.ink, modifier = Modifier.padding(start = 16.dp, top = 16.dp))
            SearchBox(onFound = { r, _ -> store.setPlace(kind, r); editing = false }, onCancel = if (cur != null) ({ editing = false }) else null)
        }
    }
}

@Composable
private fun FavEditor(store: Store) {
    var adding by remember { mutableStateOf(false) }
    Card {
        store.favorites.forEachIndexed { i, f ->
            if (i > 0) Divider()
            Row64(f.first, trailing = { SmallBtn("삭제", filled = false) { store.removeFavorite(i) } })
        }
        if (store.favorites.size < 3) {
            if (store.favorites.isNotEmpty()) Divider()
            if (adding) SearchBox(onFound = { r, typed -> store.addFavorite(Triple(typed, r.second, r.third)); adding = false }, onCancel = { adding = false })
            else Row(Modifier.fillMaxWidth().clickable { adding = true }.padding(16.dp)) { Text("+ 즐겨찾기 추가 (마트, 학원 등)", style = T.item, color = P.go) }
        }
    }
}

fun openAppLocationSettings(c: android.content.Context) =
    c.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${c.packageName}")))
