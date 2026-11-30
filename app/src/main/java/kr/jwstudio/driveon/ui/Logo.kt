package kr.jwstudio.driveon.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.min

/** 아이소메트릭 로고 A: 초록 도로 타일 + 떠 있는 길안내 화살표 */
private const val C30 = 0.8660254f

private class Iso(val s: Float, val cx: Float, val cy: Float) {
    fun p(x: Float, y: Float, z: Float) = Offset(cx + (x - y) * C30 * s, cy + (x + y) * 0.5f * s - z * s)
}

private fun DrawScope.poly(iso: Iso, pts: List<Triple<Float, Float, Float>>, color: Color, dy: Float = 0f) {
    val path = Path()
    pts.forEachIndexed { i, (x, y, z) -> val o = iso.p(x, y, z); if (i == 0) path.moveTo(o.x, o.y + dy) else path.lineTo(o.x, o.y + dy) }
    path.close()
    drawPath(path, color)
}

private fun t(x: Float, y: Float, z: Float) = Triple(x, y, z)

/**
 * @param bob 화살표 위아래 흔들림 (dp 비율, 운행 중 표시용)
 */
@Composable
fun LogoMark(size: Dp, modifier: Modifier = Modifier, bob: Boolean = false) {
    val inf = rememberInfiniteTransition(label = "bob")
    val b by inf.animateFloat(0f, if (bob) 1f else 0f, infiniteRepeatable(tween(1200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "b")
    Canvas(modifier.size(size)) {
        // 로고 bbox (단위 s): 폭 3.464, 높이 2.426 → 정사각 캔버스에 맞춤
        val s = min(this.size.width / 3.6f, this.size.height / 2.6f)
        val iso = Iso(s, this.size.width / 2f, this.size.height / 2f - (-0.426f + 2f) / 2f * s)
        val h = .38f
        poly(iso, listOf(t(0f, 2f, h), t(2f, 2f, h), t(2f, 2f, 0f), t(0f, 2f, 0f)), Color(0xFF065A3A))
        poly(iso, listOf(t(2f, 0f, h), t(2f, 2f, h), t(2f, 2f, 0f), t(2f, 0f, 0f)), Color(0xFF087249))
        poly(iso, listOf(t(0f, 0f, h), t(2f, 0f, h), t(2f, 2f, h), t(0f, 2f, h)), Color(0xFF0B8F5F))
        poly(iso, listOf(t(.68f, 0f, h), t(1.32f, 0f, h), t(1.32f, 2f, h), t(.68f, 2f, h)), Color(0xFF1F2428))
        for ((a, bb) in listOf(.12f to .42f, .62f to .92f, 1.12f to 1.42f, 1.62f to 1.9f))
            poly(iso, listOf(t(.96f, a, h), t(1.04f, a, h), t(1.04f, bb, h), t(.96f, bb, h)), Color.White)
        poly(iso, listOf(t(1f, .45f, h), t(1.42f, 1.5f, h), t(1f, 1.25f, h), t(.58f, 1.5f, h)), Color.Black.copy(alpha = .28f - b * .08f))
        val dy = -b * s * .12f
        val z = 1.05f
        val shape = listOf(1f to .25f, 1.5f to 1.55f, 1f to 1.2f, .5f to 1.55f)
        poly(iso, shape.map { t(it.first, it.second, z - .16f) }, Color(0xFFBFE6D3), dy)
        for ((p1, p2) in listOf(shape[1] to shape[2], shape[2] to shape[3], shape[0] to shape[1]))
            poly(iso, listOf(t(p1.first, p1.second, z), t(p2.first, p2.second, z), t(p2.first, p2.second, z - .16f), t(p1.first, p1.second, z - .16f)), Color(0xFFA9DBC3), dy)
        poly(iso, shape.map { t(it.first, it.second, z) }, Color.White, dy)
    }
}

/** 「DriveSwitch」 글자. animate=true면 한 자씩 올라오고 'Switch'가 켜진다 */
@Composable
fun Wordmark(fontSize: TextUnit = 20.sp, animate: Boolean = false) {
    val letters = "DriveSwitch".map { it.toString() }
    Row(verticalAlignment = Alignment.CenterVertically) {
        letters.forEachIndexed { i, ch ->
            val a = remember { Animatable(if (animate) 0f else 1f) }
            LaunchedEffect(Unit) { if (animate) { kotlinx.coroutines.delay(35L * i); a.animateTo(1f, tween(380, easing = FastOutSlowInEasing)) } }
            Text(
                ch,
                style = T.title.copy(fontSize = fontSize, letterSpacing = (-0.3).sp),
                color = if (i >= 5) P.go else P.ink,
                modifier = Modifier.graphicsLayer { alpha = a.value; translationY = (1f - a.value) * 14.dp.toPx() },
            )
        }
    }
}
