package kr.jwstudio.driveon.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kr.jwstudio.driveon.Perm
import kr.jwstudio.driveon.Perms

/** 1단계: 켤 앱 (네비 1개 + 같이 켤 앱) */
@Composable
fun ColumnScope.AppsContent(store: Store, onPickNav: () -> Unit, onAddExtra: () -> Unit) {
    val c = LocalContext.current
    val navs = remember { installedNavs(c) }
    val shown = (navs.map { it.pkg } + listOfNotNull(store.nav)).distinct()
    Card {
        if (shown.isEmpty()) { Row64("이 폰에서 네비를 찾지 못했어요", "아래에서 직접 고르거나, 네비 없이 쓸 수 있어요"); Divider() }
        shown.forEachIndexed { i, pkg ->
            if (i > 0) Divider()
            Row64(store.label(pkg), selected = store.nav == pkg, onClick = { store.setNav(pkg) },
                leading = { AppIcon(pkg) }, trailing = { Radio(store.nav == pkg) })
        }
        if (shown.isNotEmpty()) Divider()
        Row64("네비 없이 쓰기", "아래에서 고른 앱만 켜요", selected = store.noNav, onClick = { store.chooseNoNav() },
            leading = {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(P.surface2), contentAlignment = Alignment.Center) {
                    Text("—", style = T.item, color = P.muted)
                }
            }, trailing = { Radio(store.noNav) })
    }
    Text("목록에 없는 네비 고르기", style = T.body.copy(fontSize = 14.5.sp), color = P.muted,
        modifier = Modifier.align(Alignment.CenterHorizontally).clip(RoundedCornerShape(10.dp)).clickable { onPickNav() }.padding(12.dp))

    if (store.noNav) GroupLabel("켤 앱", extra = { Text("· 1개 이상", style = T.sub, color = P.go) })
    else GroupLabel("같이 켤 앱", extra = { Text("· 선택", style = T.sub, color = P.muted) })
    Card {
        store.extras.forEachIndexed { i, pkg ->
            val sub = when {
                !store.noNav -> "네비 다음에 켜고, 화면은 네비로"
                i == store.extras.lastIndex -> "맨 마지막에 켜서 화면에 보여요"
                else -> "충전하면 같이 켜요"
            }
            Row64(store.label(pkg), sub, leading = { AppIcon(pkg) }, trailing = {
                Box(Modifier.size(32.dp).clip(CircleShape).background(P.surface2).clickable { store.removeExtra(pkg) }, contentAlignment = Alignment.Center) {
                    Text("✕", style = T.sub, color = P.muted)
                }
            })
            Divider()
        }
        Row(
            Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable { onAddExtra() }.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).border(1.5.dp, P.go, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                Text("+", style = T.title.copy(fontWeight = FontWeight.Normal, fontSize = 22.sp), color = P.go)
            }
            Text("앱 추가", style = T.item, color = P.go)
        }
    }
    if (store.noNav && store.extras.isEmpty())
        Text("네비 없이 쓰려면 켤 앱을 1개 이상 추가해 주세요.", style = T.small, color = P.wait, modifier = Modifier.padding(start = 4.dp, top = 10.dp))
}

/** 2단계: 언제 켤까요 */
@Composable
fun ColumnScope.CondContent(store: Store) {
    val c = LocalContext.current
    var tick by remember { mutableStateOf(0) }
    val btLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) store.setUseBt(true); tick++
    }
    Card {
        Row64("충전기를 꽂으면", "유선·무선 거치대 모두", selected = store.useCharge, onClick = { store.setUseCharge(!store.useCharge) }, trailing = { Check(store.useCharge) })
        Divider()
        Row64("차 블루투스가 연결되면", "차량 오디오에 연결될 때", selected = store.useBt, onClick = {
            if (!store.useBt && Build.VERSION.SDK_INT >= 31 && !btPermOk(c)) btLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
            else store.setUseBt(!store.useBt)
        }, trailing = { Check(store.useBt) })
    }
    if (store.useBt) {
        val devs = remember(tick) { bondedDevices(c) }
        GroupLabel("어느 기기가 내 차인가요?")
        Card {
            if (devs.isEmpty()) Row64("연결해 본 블루투스 기기가 없어요", "폰 설정에서 차 블루투스를 먼저 연결해 주세요")
            devs.forEachIndexed { i, d ->
                if (i > 0) Divider()
                Row64(d.name, when (d.kind) { 0 -> "차량"; 1 -> "이어폰"; else -> null }, onClick = { store.toggleBt(d.addr, d.name) },
                    trailing = { Check(d.addr in store.btDevices) })
            }
        }
        if (devs.any { it.kind == 1 && it.addr in store.btDevices })
            Text("이어폰을 고르면 걸을 때도 켜져요.", style = T.small, color = P.wait, modifier = Modifier.padding(start = 4.dp, top = 10.dp))
    }
}

fun condReady(store: Store) = (store.useCharge || store.useBt) && (!store.useBt || store.btDevices.isNotEmpty() || store.useCharge)

/** 3단계: 허용 */
@Composable
fun ColumnScope.PermContent(store: Store) {
    val c = LocalContext.current
    @Suppress("UNUSED_VARIABLE") val t = store.permTick
    var disclose by remember { mutableStateOf(false) }
    var miui by remember { mutableStateOf<Perm?>(null) }
    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { store.permTick++ }
    fun open(p: Perm) {
        when (p) {
            Perm.NOTIFY -> if (Build.VERSION.SDK_INT >= 33) notif.launch(Manifest.permission.POST_NOTIFICATIONS)
            Perm.ACCESS -> disclose = true
            Perm.MIUI_BG, Perm.MIUI_AUTO -> miui = p
            else -> Perms.settingsIntent(c, p)?.let { runCatching { c.startActivity(it) }.onFailure { c.startActivity(Perms.appDetails(c)) } }
        }
    }
    val all = Perms.applicable()
    Card {
        all.filter { it.required }.forEachIndexed { i, p ->
            if (i > 0) Divider()
            PermRow(p, Perms.granted(c, p)) { open(p) }
        }
    }
    GroupLabel("선택")
    Card { PermRow(Perm.ACCESS, Perms.granted(c, Perm.ACCESS), soft = true) { open(Perm.ACCESS) } }
    Text("허용하지 않으면 홈 화면으로만 보내요. 길안내 중인 네비는 계속 켜져 있을 수 있어요.", style = T.small, color = P.muted, modifier = Modifier.padding(start = 4.dp, top = 10.dp))

    miui?.let { p ->
        val bg = p == Perm.MIUI_BG
        AlertDialog(
            onDismissRequest = { miui = null },
            containerColor = P.surface,
            title = { Text(if (bg) "'새 창 표시' 허용하기" else "'자동 시작' 켜기", style = T.item.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold), color = P.ink) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (bg) {
                        MiuiStep(1, "다음 화면(기타 권한)에서", "'백그라운드에서 실행되는 동안 새 창 표시'를 눌러요")
                        MiuiStep(2, "'허용'을 골라요", "'항상 묻기'나 '거부'면 네비가 안 떠요")
                        MiuiStep(3, "같은 화면에서 '잠금 화면에 표시'도 '허용'", "화면이 잠겨 있을 때도 떠요 (권장)")
                    } else {
                        MiuiStep(1, "다음 화면(자동 시작) 목록에서", "'DriveSwitch'를 찾아요")
                        MiuiStep(2, "오른쪽 스위치를 켜요", "꺼져 있으면 폰이 DriveSwitch를 멈춰 끄기가 안 돼요")
                    }
                    Text("다 하고 뒤로 나오면 자동으로 체크돼요.", style = T.sub, color = P.muted)
                }
            },
            confirmButton = { TextButton(onClick = {
                miui = null
                kr.jwstudio.driveon.Prefs.setMiuiOpened(c, p.name)
                Perms.settingsIntent(c, p)?.let { runCatching { c.startActivity(it) }.onFailure { c.startActivity(Perms.appDetails(c)) } }
            }) { Text("설정 열기", style = T.label.copy(fontSize = 15.sp), color = P.go) } },
            dismissButton = { TextButton(onClick = { miui = null }) { Text("나중에", style = T.label.copy(fontSize = 15.sp), color = P.muted) } },
        )
    }

    if (disclose) AlertDialog(
        onDismissRequest = { disclose = false },
        containerColor = P.surface,
        title = { Text("접근성 권한 사용 안내", style = T.item.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold), color = P.ink) },
        text = {
            Text("DriveSwitch는 차에서 내리면 켰던 앱을 닫기 위해 접근성 권한을 사용해요.\n\n" +
                "• 최근 앱 화면에서 켰던 앱의 카드를 찾아 닫아요\n• 원하면 화면을 꺼요\n\n" +
                "화면 내용이나 개인정보는 수집·저장·전송하지 않아요.\n\n다음 화면에서 '설치된 앱 › DriveSwitch 앱 끄기'를 켜 주세요.",
                style = T.body, color = P.ink)
        },
        confirmButton = { TextButton(onClick = { disclose = false; Perms.settingsIntent(c, Perm.ACCESS)?.let { c.startActivity(it) } }) { Text("동의하고 켜기", style = T.label.copy(fontSize = 15.sp), color = P.go) } },
        dismissButton = { TextButton(onClick = { disclose = false }) { Text("나중에", style = T.label.copy(fontSize = 15.sp), color = P.muted) } },
    )
}

@Composable
private fun PermRow(p: Perm, ok: Boolean, soft: Boolean = false, onClick: () -> Unit) {
    Row64(p.title, p.why, leading = { DoneMark(ok) }, trailing = {
        if (!ok) SmallBtn(if (soft) "켜기" else "허용", filled = !soft, onClick = onClick)
    })
}

fun requiredDone(c: android.content.Context) = Perms.missingRequired(c).isEmpty()

@Composable
fun StoryLine(dot: Color, title: String, sub: String, rail: Boolean) {
    Row {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 5.dp)) {
            Box(Modifier.size(14.dp).clip(CircleShape).background(dot))
            if (rail) Box(Modifier.padding(vertical = 4.dp).size(2.dp, 34.dp).background(P.line))
        }
        Column(Modifier.padding(start = 14.dp)) {
            Text(title, style = T.item.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold), color = P.ink)
            Text(sub, style = T.body.copy(fontSize = 14.5.sp), color = P.muted)
        }
    }
}

@Composable
private fun MiuiStep(n: Int, title: String, sub: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(Modifier.size(24.dp).clip(CircleShape).background(P.go), contentAlignment = Alignment.Center) {
            Text("$n", style = T.sub.copy(fontWeight = FontWeight.Bold), color = P.onAccent)
        }
        Column(Modifier.padding(start = 10.dp)) {
            Text(title, style = T.body.copy(fontWeight = FontWeight.Bold), color = P.ink)
            Text(sub, style = T.sub, color = P.muted)
        }
    }
}
