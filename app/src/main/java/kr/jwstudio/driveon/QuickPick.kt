package kr.jwstudio.driveon

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat

/**
 * 탈 때 목적지 빠른 선택 카드.
 * 네비가 켜진 직후 화면 아래에 몇 초간 뜬다. 누르면 그곳으로 안내 시작, 안 누르면 사라지고 평소처럼.
 * 운전 중이 아니라 '출발 전'에만 뜨고, 자동으로 출발하지 않는다.
 */
object QuickPick {
    private const val SHOW_MS = 9000L
    private var view: View? = null
    private val h = Handler(Looper.getMainLooper())

    data class Spot(val kind: String, val label: String, val name: String, val lat: Double, val lng: Double)

    fun spots(c: Context): List<Spot> {
        val list = mutableListOf<Spot>()
        Prefs.place(c, "home")?.let { list += Spot("home", "집", it.first, it.second, it.third) }
        Prefs.place(c, "work")?.let { list += Spot("work", "회사", it.first, it.second, it.third) }
        Prefs.favorites(c).forEach { list += Spot("fav", it.first, it.first, it.second, it.third) }
        val sug = Routes.suggestedKind()
        return list.sortedBy { if (it.kind == sug) 0 else 1 }
    }

    fun canShow(c: Context): Boolean =
        Prefs.quickPick(c) && License.pro(c) && !Remote.quickPickOff(c) && Routes.supported(Prefs.navPkg(c), c) && spots(c).isNotEmpty() &&
            (Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(c))

    fun show(c: Context) {
        if (!canShow(c)) return
        hide(c)
        val ctx = c.applicationContext
        val dark = (ctx.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        val surface = if (dark) Color.parseColor("#171A1D") else Color.WHITE
        val surface2 = if (dark) Color.parseColor("#1F2327") else Color.parseColor("#EEF0EB")
        val ink = if (dark) Color.parseColor("#F1F3F0") else Color.parseColor("#14171A")
        val muted = if (dark) Color.parseColor("#9AA3AC") else Color.parseColor("#5C646D")
        val go = if (dark) Color.parseColor("#2BC88A") else Color.parseColor("#0B8F5F")
        val onGo = if (dark) Color.parseColor("#06140E") else Color.WHITE
        val dp = ctx.resources.displayMetrics.density
        fun px(v: Int) = (v * dp).toInt()
        val bold = ResourcesCompat.getFont(ctx, R.font.pretendard_bold) ?: Typeface.DEFAULT_BOLD
        val xbold = ResourcesCompat.getFont(ctx, R.font.pretendard_extrabold) ?: Typeface.DEFAULT_BOLD
        val regular = ResourcesCompat.getFont(ctx, R.font.pretendard_regular) ?: Typeface.DEFAULT

        val spots = spots(ctx)
        val sug = Routes.suggestedKind()
        val nav = Prefs.navPkg(ctx) ?: return

        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(18), px(16), px(18), px(14))
            background = GradientDrawable().apply { setColor(surface); cornerRadius = 24 * dp }
            elevation = 12 * dp
        }
        card.addView(TextView(ctx).apply {
            text = "어디로 갈까요?"; textSize = 18f; typeface = xbold; setTextColor(ink)
        })
        card.addView(TextView(ctx).apply {
            text = "누르면 바로 안내를 시작해요 · ${Engine.appLabel(ctx, nav)}"; textSize = 13f; typeface = regular; setTextColor(muted)
            setPadding(0, px(2), 0, px(12))
        })

        fun button(label: String, sub: String?, primary: Boolean, onClick: () -> Unit) = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(16), px(10), px(16), px(10))
            minimumHeight = px(60)
            background = GradientDrawable().apply { setColor(if (primary) go else surface2); cornerRadius = 16 * dp }
            addView(TextView(ctx).apply { text = label; textSize = 17f; typeface = bold; setTextColor(if (primary) onGo else ink) })
            if (sub != null) addView(TextView(ctx).apply {
                text = sub; textSize = 12.5f; typeface = regular; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
                setTextColor(if (primary) onGo else muted); alpha = if (primary) .85f else 1f
            })
            isClickable = true
            setOnClickListener { onClick() }
        }

        // 첫 번째(지금 시간에 어울리는 곳)는 크게, 나머지는 2열
        val first = spots.first()
        val firstPrimary = first.kind == sug
        card.addView(button(if (firstPrimary) "${first.label.ro()} 출발" else first.label,
            first.name, firstPrimary) { pick(ctx, nav, first) }, LinearLayout.LayoutParams(-1, -2))
        val rest = spots.drop(1)
        rest.chunked(2).forEach { pair ->
            val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            pair.forEachIndexed { i, s ->
                val lp = LinearLayout.LayoutParams(0, -2, 1f).apply { if (i == 0 && pair.size == 2) marginEnd = px(8) }
                row.addView(button(s.label, if (s.kind == "fav") null else s.name, false) { pick(ctx, nav, s) }, lp)
            }
            if (pair.size == 1) row.addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f).apply { marginStart = px(8) })
            card.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(8) })
        }
        // 닫기 + 남은 시간 막대
        val bottom = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(0, px(10), 0, 0) }
        val bar = View(ctx).apply { background = GradientDrawable().apply { setColor(go); cornerRadius = 3 * dp } }
        val barWrap = FrameLayout(ctx).apply {
            background = GradientDrawable().apply { setColor(surface2); cornerRadius = 3 * dp }
            addView(bar, FrameLayout.LayoutParams(-1, px(4)))
        }
        bottom.addView(barWrap, LinearLayout.LayoutParams(-1, px(4)))
        bottom.addView(TextView(ctx).apply {
            text = "그냥 지도만 볼게요"; textSize = 14.5f; typeface = bold; setTextColor(muted); gravity = Gravity.CENTER
            setPadding(0, px(12), 0, px(4)); isClickable = true
            setOnClickListener { Prefs.log(ctx, "→ 목적지 선택 안 함"); hide(ctx) }
        })
        card.addView(bottom)

        val root = FrameLayout(ctx).apply { setPadding(px(12), 0, px(12), px(12)); addView(card) }
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.BOTTOM; y = px(56) }
        try {
            ctx.getSystemService(WindowManager::class.java).addView(root, lp)
        } catch (e: Exception) { Prefs.log(ctx, "→ 목적지 카드 표시 실패: ${e.javaClass.simpleName}"); return }
        view = root
        Prefs.log(ctx, "→ 목적지 빠른 선택 카드 표시")

        // 등장 애니메이션 + 남은 시간
        root.translationY = 80 * dp; root.alpha = 0f
        root.animate().translationY(0f).alpha(1f).setDuration(260).setInterpolator(DecelerateInterpolator()).start()
        barWrap.post {
            ValueAnimator.ofFloat(1f, 0f).apply {
                duration = SHOW_MS
                addUpdateListener { bar.scaleX = it.animatedValue as Float; bar.pivotX = 0f }
                start()
            }
        }
        h.postDelayed({ hide(ctx) }, SHOW_MS)
    }

    private fun pick(c: Context, nav: String, s: Spot) {
        hide(c)
        Engine.startRoute(c, nav, s.name, s.lat, s.lng, if (s.kind == "fav") "" else s.kind)
    }

    fun hide(c: Context) {
        h.removeCallbacksAndMessages(null)
        val v = view ?: return
        view = null
        try { c.applicationContext.getSystemService(WindowManager::class.java).removeView(v) } catch (_: Exception) {}
    }
}
