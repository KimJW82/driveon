package kr.jwstudio.driveon.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import kr.jwstudio.driveon.Ads
import kr.jwstudio.driveon.Billing
import kr.jwstudio.driveon.BuildConfig
import kr.jwstudio.driveon.Health
import kr.jwstudio.driveon.License
import kr.jwstudio.driveon.Prefs
import kr.jwstudio.driveon.Remote
import java.text.SimpleDateFormat
import java.util.Locale

fun Context.activity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) { if (c is Activity) return c; c = c.baseContext }
    return null
}

/** 이용 상태를 읽고, 바뀌면 다시 그린다 */
@Composable
fun rememberPlan(): License.Plan {
    val c = LocalContext.current
    val t by License.tick.collectAsState()
    return remember(t, System.currentTimeMillis() / 60_000) { License.plan(c) }
}

private val mdFmt = SimpleDateFormat("M월 d일", Locale.KOREA)

fun planText(c: Context): String = when (val p = License.plan(c)) {
    License.Plan.Lifetime -> "평생 이용 중"
    is License.Plan.Trial -> if (p.total > p.until) "무료 체험 중 · ${mdFmt.format(p.total)}까지 이용"
        else "무료 체험 ${((p.until - System.currentTimeMillis() + 86_399_999L) / 86_400_000L)}일 남음"
    is License.Plan.AdPass -> "${mdFmt.format(p.until)}까지 이용"
    License.Plan.Expired -> "이용 기간 끝남"
}

/** 광고 보고 연장: 버튼에서 호출 */
fun watchAd(c: Context, busy: (Boolean) -> Unit) {
    val a = c.activity() ?: return
    if (!License.canExtend(c)) { Toast.makeText(c, "이미 충분히 연장돼 있어요 (최대 30일)", Toast.LENGTH_SHORT).show(); return }
    busy(true)
    Ads.showRewarded(a) { ok, msg ->
        a.runOnUiThread {
            busy(false)
            Toast.makeText(c, if (ok) "${License.AD_DAYS}일 연장됐어요 · ${planText(c)}" else (msg ?: "연장되지 않았어요"), Toast.LENGTH_SHORT).show()
        }
    }
}

fun buyLifetime(c: Context) {
    val a = c.activity() ?: return
    when {
        License.lifetime(c) -> Toast.makeText(c, "이미 평생 이용권이 있어요", Toast.LENGTH_SHORT).show()
        Billing.buy(a) -> {}
        else -> Toast.makeText(c, "결제를 준비 중이에요. 스토어 등록 뒤에 열려요.", Toast.LENGTH_SHORT).show()
    }
}

// ---------------- 메인: 이용 상태 한 줄 ----------------

@Composable
fun PlanRow(go: (String) -> Unit) {
    val c = LocalContext.current
    val plan = rememberPlan()
    if (plan == License.Plan.Lifetime || plan == License.Plan.Expired) return
    val left = License.daysLeft(c) ?: 0
    val soon = left <= 2
    Row(Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (soon) P.waitSoft else P.surface)
        .clickable { go("paywall") }.padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(planText(c), style = T.label.copy(fontSize = 14.sp), color = if (soon) P.wait else P.ink, modifier = Modifier.weight(1f))
        Text(if (soon) "연장하기 ›" else "평생 3,900원 ›", style = T.label.copy(fontSize = 14.sp), color = if (soon) P.wait else P.go)
    }
}

// ---------------- 메인: 대기 화면 배너 ----------------

@Composable
fun BannerAd() {
    val c = LocalContext.current
    val plan = rememberPlan()
    if (!License.showAds(c) || plan == License.Plan.Lifetime) return
    val w = LocalConfiguration.current.screenWidthDp - 40
    Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        Text("광고", style = T.small.copy(fontSize = 11.sp), color = P.muted, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
        AndroidView(
            factory = { ctx ->
                Ads.init(ctx)
                AdView(ctx).apply {
                    adUnitId = BuildConfig.AD_BANNER
                    setAdSize(AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(ctx, w))
                    loadAd(AdRequest.Builder().build())
                }
            },
            onRelease = { it.destroy() },
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)),
        )
    }
}

// ---------------- 이용권 화면 ----------------

@Composable
fun PaywallScreen(back: () -> Unit) {
    val c = LocalContext.current
    val plan = rememberPlan()
    val price by Billing.price.collectAsState()
    var busy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        TopBar(left = "✕", onBack = back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            if (plan == License.Plan.Lifetime) {
                Text("평생 이용권을\n쓰고 있어요", style = T.title, color = P.ink, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
                Text("광고 없이, 기간 걱정 없이 모든 기능을 써요. 고마워요!", style = T.body, color = P.muted, modifier = Modifier.padding(bottom = 20.dp))
            } else {
                Text("한 번 결제로\n평생 써요", style = T.title, color = P.ink, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
                Text("구독이 아니에요. 매달 돈이 나가지 않아요.", style = T.body, color = P.muted, modifier = Modifier.padding(bottom = 6.dp))
                Text("지금: ${planText(c)}", style = T.label.copy(fontSize = 14.sp), color = if (plan == License.Plan.Expired) P.stop else P.go, modifier = Modifier.padding(bottom = 18.dp))
            }
            Card {
                Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 4.dp)) {
                    CmpRow("", "무료", "평생", head = true)
                    CmpRow("앱 자동 켜기 · 끄기", "✓", "✓")
                    CmpRow("휴게소 들렀다 이어서", "✓", "✓")
                    CmpRow("이용 기간", "광고 1편\n= ${License.AD_DAYS}일", "평생")
                    CmpRow("광고 없음", "—", "✓")
                    CmpRow("주차 위치 저장", "—", "✓")
                    CmpRow("탈 때 목적지 고르기", "—", "✓")
                    CmpRow("같이 켤 앱", "1개", "여러 개")
                    CmpRow("내리면 화면 끄기", "—", "✓")
                }
            }
            Text("처음 ${License.TRIAL_DAYS}일은 모든 기능을 무료로 써 볼 수 있어요.", style = T.small, color = P.muted, modifier = Modifier.padding(start = 4.dp, top = 10.dp))
            VSpace(16.dp)
        }
        if (plan != License.Plan.Lifetime) {
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.Bottom) {
                Text("평생 이용권", style = T.body, color = P.muted, modifier = Modifier.weight(1f))
                Text(price ?: "3,900원", style = T.hero.copy(fontSize = 38.sp), color = P.ink)
            }
            Cta("${price ?: "3,900원"}에 평생 쓰기", kind = "go") { buyLifetime(c) }
            VSpace(10.dp)
            Cta(if (busy) "광고 불러오는 중…" else "광고 1편 보고 ${License.AD_DAYS}일 더 쓰기", kind = "ghost", enabled = !busy) { watchAd(c) { busy = it } }
        }
        Text("구매 복원", style = T.body.copy(fontSize = 14.5.sp), color = P.muted,
            modifier = Modifier.align(Alignment.CenterHorizontally).clip(RoundedCornerShape(10.dp)).clickable {
                Billing.restore { owned ->
                    c.activity()?.runOnUiThread { Toast.makeText(c, if (owned) "평생 이용권을 되찾았어요" else "이 구글 계정으로 산 기록이 없어요", Toast.LENGTH_SHORT).show() }
                }
            }.padding(14.dp))
    }
}

@Composable
private fun CmpRow(a: String, b: String, c: String, head: Boolean = false) {
    if (!head) Divider()
    Row(Modifier.fillMaxWidth().heightIn(min = if (head) 28.dp else 46.dp).padding(vertical = if (head) 0.dp else 6.dp), verticalAlignment = Alignment.CenterVertically) {
        val st = if (head) T.label.copy(fontSize = 13.sp) else T.body.copy(fontSize = 14.5.sp)
        Text(a, style = st, color = if (head) P.muted else P.ink, modifier = Modifier.weight(1f))
        val bMuted = head || b == "—" || b.endsWith("개") || b.contains("광고")
        Text(b, style = st.copy(fontWeight = FontWeight.Bold, fontSize = if (b.contains("\n")) 12.5.sp else st.fontSize, lineHeight = 16.sp), color = if (bMuted) P.muted else P.go,
            modifier = Modifier.width(76.dp), textAlign = TextAlign.Center)
        Text(c, style = st.copy(fontWeight = FontWeight.ExtraBold), color = if (head) P.muted else P.go, modifier = Modifier.width(68.dp), textAlign = TextAlign.Center)
    }
}

// ---------------- 동작 기록: 시험판 도구 ----------------

@Composable
fun DebugTools() {
    if (!BuildConfig.DEBUG || BuildConfig.OWNER) return
    val c = LocalContext.current
    val plan = rememberPlan()
    fun toast(s: String) = Toast.makeText(c, s, Toast.LENGTH_SHORT).show()
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(16.dp)).background(P.waitSoft).padding(14.dp)) {
        Text("시험판 도구 · ${planText(c)} · 원격: ${Remote.summary(c)} · 연속 실패 ${Health.failStreak(c)}", style = T.small, color = P.ink)
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SmallBtn("체험 끝", filled = false) { License.debugEndTrial(c); toast(planText(c)) }
            SmallBtn("광고기간 끝", filled = false) { License.debugEndPass(c); toast(planText(c)) }
            SmallBtn(if (plan == License.Plan.Lifetime) "평생 해제" else "평생 켜기", filled = false) { License.setLifetime(c, plan != License.Plan.Lifetime) }
        }
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SmallBtn("원격 새로고침", filled = false) {
                Remote.refresh(c, force = true) { ok -> c.activity()?.runOnUiThread { toast(if (ok) "받음: ${Remote.summary(c)}" else "못 받음 (마지막 값 유지)") } }
            }
            SmallBtn("처음 상태로", filled = false) { License.debugReset(c); Health.reset(c); toast(planText(c)) }
        }
    }
}

@Composable
fun ExpiredHeroContent(go: (String) -> Unit) {
    val c = LocalContext.current
    var busy by remember { mutableStateOf(false) }
    Text("이용 기간이 끝났어요", style = T.label.copy(fontSize = 14.sp), color = P.wait)
    Text("자동 실행을\n잠시 쉬고 있어요", style = T.hero.copy(fontSize = 28.sp, lineHeight = 34.sp), color = P.ink, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
    Text("광고 1편을 끝까지 보면 ${License.AD_DAYS}일 동안 다시 자동으로 켜고 꺼요.", style = T.body, color = P.muted)
    Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.weight(1.3f).height(52.dp).clip(RoundedCornerShape(14.dp)).background(P.wait).clickable(enabled = !busy) { watchAd(c) { busy = it } }, contentAlignment = Alignment.Center) {
            Text(if (busy) "불러오는 중…" else "광고 보고 ${License.AD_DAYS}일 연장", style = T.button.copy(fontSize = 15.5.sp), color = androidx.compose.ui.graphics.Color.White)
        }
        Box(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(14.dp)).background(P.surface).clickable { go("paywall") }, contentAlignment = Alignment.Center) {
            Text("평생 3,900원", style = T.button.copy(fontSize = 15.5.sp), color = P.ink)
        }
    }
}

/** 원격 안내 문구 · 실패 반복 안내 */
@Composable
fun NoticeLines(go: (String) -> Unit) {
    val c = LocalContext.current
    @Suppress("UNUSED_VARIABLE") val t = License.tick.collectAsState().value
    val notice = Remote.notice(c)
    if (notice.isNotEmpty()) Text("📢 $notice", style = T.small, color = P.ink,
        modifier = Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(P.surface).padding(12.dp))
    val streak = Health.failStreak(c)
    if (streak >= 2) Text("최근 ${streak}번 연속으로 앱 켜기·끄기가 제대로 안 됐어요. 기록과 함께 문의해 주시면 고칠게요 ›", style = T.small, color = P.wait,
        modifier = Modifier.padding(top = 10.dp).clip(RoundedCornerShape(8.dp)).clickable { go("help") }.padding(vertical = 4.dp, horizontal = 4.dp))
}

@Suppress("unused") private fun logPlan(c: Context) = Prefs.log(c, planText(c))
