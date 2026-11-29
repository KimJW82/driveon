package kr.jwstudio.driveon.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kr.jwstudio.driveon.R

/** 디자인 토큰 (기획안 ui-plan-v2 그대로) */
data class Palette(
    val bg: Color, val surface: Color, val surface2: Color, val ink: Color, val muted: Color, val line: Color,
    val go: Color, val goSoft: Color, val goInk: Color,
    val wait: Color, val waitSoft: Color,
    val stop: Color, val stopSoft: Color,
    val onAccent: Color, val dark: Boolean,
)

val Light = Palette(
    bg = Color(0xFFF4F5F1), surface = Color.White, surface2 = Color(0xFFEEF0EB), ink = Color(0xFF14171A), muted = Color(0xFF5C646D), line = Color(0xFFE2E5DF),
    go = Color(0xFF0B8F5F), goSoft = Color(0xFFDDF3E9), goInk = Color(0xFF06573A),
    wait = Color(0xFFB86E00), waitSoft = Color(0xFFFFF0D6),
    stop = Color(0xFFC8372D), stopSoft = Color(0xFFFDE5E2),
    onAccent = Color.White, dark = false,
)
val Dark = Palette(
    bg = Color(0xFF0D0F11), surface = Color(0xFF171A1D), surface2 = Color(0xFF1F2327), ink = Color(0xFFF1F3F0), muted = Color(0xFF9AA3AC), line = Color(0xFF2A2F34),
    go = Color(0xFF2BC88A), goSoft = Color(0xFF123326), goInk = Color(0xFF8FE7C2),
    wait = Color(0xFFF0A93A), waitSoft = Color(0xFF3A2A0F),
    stop = Color(0xFFFF6B5E), stopSoft = Color(0xFF3B1714),
    onAccent = Color(0xFF06140E), dark = true,
)

val LocalP = staticCompositionLocalOf { Light }
val P: Palette @Composable get() = LocalP.current

val Pretendard = FontFamily(
    Font(R.font.pretendard_regular, FontWeight.Normal),
    Font(R.font.pretendard_semibold, FontWeight.SemiBold),
    Font(R.font.pretendard_bold, FontWeight.Bold),
    Font(R.font.pretendard_extrabold, FontWeight.ExtraBold),
)

object T {
    val title = TextStyle(fontFamily = Pretendard, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, lineHeight = 34.sp, letterSpacing = (-0.5).sp)
    val hero = TextStyle(fontFamily = Pretendard, fontWeight = FontWeight.ExtraBold, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.8).sp)
    val body = TextStyle(fontFamily = Pretendard, fontWeight = FontWeight.Normal, fontSize = 15.5.sp, lineHeight = 23.sp)
    val item = TextStyle(fontFamily = Pretendard, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp)
    val sub = TextStyle(fontFamily = Pretendard, fontWeight = FontWeight.Normal, fontSize = 13.5.sp, lineHeight = 19.sp)
    val label = TextStyle(fontFamily = Pretendard, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, lineHeight = 18.sp)
    val button = TextStyle(fontFamily = Pretendard, fontWeight = FontWeight.Bold, fontSize = 17.sp)
    val small = TextStyle(fontFamily = Pretendard, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp)
}

@Composable
fun DriveOnTheme(content: @Composable () -> Unit) {
    val p = if (isSystemInDarkTheme()) Dark else Light
    val scheme = if (p.dark) darkColorScheme(primary = p.go, background = p.bg, surface = p.surface, onSurface = p.ink)
                 else lightColorScheme(primary = p.go, background = p.bg, surface = p.surface, onSurface = p.ink)
    CompositionLocalProvider(LocalP provides p) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

// ---------------- 공통 부품 ----------------

/** 눌렀을 때 살짝 작아지는 클릭 (촉감) */
@Composable
fun Modifier.press(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.97f else 1f, label = "press")
    return this.scale(s).clickable(interactionSource = src, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
}

@Composable
fun Cta(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, kind: String = "ink", onClick: () -> Unit) {
    val bg = when (kind) { "go" -> P.go; "ghost" -> Color.Transparent; "stop" -> P.stop; else -> P.ink }
    val fg = when (kind) { "go" -> P.onAccent; "ghost" -> P.ink; "stop" -> Color.White; else -> P.bg }
    Box(
        modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (bg.alpha == 0f) bg else bg.copy(alpha = if (enabled) 1f else 0.35f))
            .then(if (kind == "ghost") Modifier.border(1.dp, P.line, RoundedCornerShape(16.dp)) else Modifier)
            .press(enabled, onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = T.button, color = if (enabled || bg.alpha != 0f) fg else fg.copy(alpha = 0.4f)) }
}

@Composable
fun SmallBtn(text: String, filled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.height(40.dp).clip(RoundedCornerShape(12.dp))
            .background(if (filled) P.ink else P.surface2)
            .press(onClick = onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = T.label.copy(fontSize = 14.sp), color = if (filled) P.bg else P.ink) }
}

@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(P.surface), content = content)
}

@Composable
fun Divider() = Box(Modifier.fillMaxWidth().height(1.dp).background(P.line))

@Composable
fun Row64(
    title: String, sub: String? = null, selected: Boolean = false, onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null, trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .background(if (selected) P.goSoft else Color.Transparent)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f)) {
            Text(title, style = T.item, color = P.ink)
            if (sub != null) Text(sub, style = T.sub, color = if (selected) P.goInk.copy(alpha = .85f) else P.muted, modifier = Modifier.padding(top = 2.dp))
        }
        trailing?.invoke(this)
    }
}

@Composable
fun Radio(on: Boolean) {
    Box(Modifier.size(24.dp).clip(CircleShape).background(if (on) P.go else Color.Transparent)
        .border(2.dp, if (on) P.go else P.line, CircleShape), contentAlignment = Alignment.Center) {
        if (on) Box(Modifier.size(10.dp).clip(CircleShape).background(P.surface))
    }
}

@Composable
fun Check(on: Boolean) {
    Box(Modifier.size(24.dp).clip(RoundedCornerShape(7.dp)).background(if (on) P.go else Color.Transparent)
        .border(2.dp, if (on) P.go else P.line, RoundedCornerShape(7.dp)), contentAlignment = Alignment.Center) {
        if (on) Text("✓", style = T.label.copy(fontSize = 15.sp), color = P.onAccent)
    }
}

@Composable
fun DoneMark(on: Boolean) {
    Box(Modifier.size(28.dp).clip(CircleShape).background(if (on) P.go else Color.Transparent)
        .border(2.dp, if (on) P.go else P.line, CircleShape), contentAlignment = Alignment.Center) {
        if (on) Text("✓", style = T.label.copy(fontSize = 15.sp), color = P.onAccent)
    }
}

@Composable
fun Toggle(on: Boolean, onChange: (Boolean) -> Unit) {
    val x by animateFloatAsState(if (on) 20f else 0f, label = "sw")
    Box(Modifier.width(50.dp).height(30.dp).clip(RoundedCornerShape(30.dp)).background(if (on) P.go else P.line)
        .clickable { onChange(!on) }.padding(3.dp)) {
        Box(Modifier.padding(start = x.dp).size(24.dp).clip(CircleShape).background(Color.White))
    }
}

@Composable
fun GroupLabel(text: String, extra: (@Composable () -> Unit)? = null) {
    Row(Modifier.padding(start = 4.dp, top = 20.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = T.label, color = P.muted)
        if (extra != null) { Spacer(Modifier.width(6.dp)); extra() }
    }
}

@Composable
fun Pill(text: String, kind: String = "plain") {
    val (bg, fg) = when (kind) { "go" -> P.goSoft to P.goInk; "pro" -> P.ink to P.bg; else -> P.surface2 to P.muted }
    Text(text, style = T.label.copy(fontSize = 12.sp), color = fg,
        modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(bg).padding(horizontal = 8.dp, vertical = 3.dp))
}

@Composable
fun Steps(n: Int, total: Int = 3) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(total) { i -> Box(Modifier.width(22.dp).height(4.dp).clip(RoundedCornerShape(4.dp)).background(if (i < n) P.ink else P.line)) }
    }
}

@Composable
fun TopBar(title: String? = null, left: String = "←", onBack: (() -> Unit)?, center: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clip(CircleShape).then(if (onBack != null) Modifier.clickable { onBack() } else Modifier), contentAlignment = Alignment.Center) {
            if (onBack != null) Text(left, style = T.title.copy(fontSize = 22.sp, fontWeight = FontWeight.Normal), color = P.ink)
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            if (center != null) center() else if (title != null) Text(title, style = T.item.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold), color = P.ink)
        }
        Spacer(Modifier.size(48.dp))
    }
}

@Composable
fun VSpace(h: Dp) = Spacer(Modifier.height(h))
