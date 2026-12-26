package kr.jwstudio.driveon

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * 이용 기간
 * - 처음 14일: 전부 무료 (체험)
 * - 그 뒤: 광고 1편 볼 때마다 7일씩 자동 실행 (최대 30일 앞까지 쌓임)
 * - 평생 이용권(3,900원): 기간 없음 + 광고 없음 + 편의 기능
 */
object License {
    const val TRIAL_DAYS = 14
    const val AD_DAYS = 7
    private const val DAY = 86_400_000L
    private const val MAX_AHEAD = 30 * DAY

    sealed interface Plan {
        data object Lifetime : Plan
        /** until = 체험 끝, total = 광고로 미리 연장한 것까지 포함한 끝 */
        data class Trial(val until: Long, val total: Long = until) : Plan
        data class AdPass(val until: Long) : Plan
        data object Expired : Plan
    }

    /** 화면이 다시 그려지도록 바뀔 때마다 올림 */
    val tick = MutableStateFlow(0)
    private fun bump() { tick.value++ }

    private fun sp(c: Context) = c.getSharedPreferences("driveon_plan", Context.MODE_PRIVATE)

    fun trialStart(c: Context): Long {
        var t = sp(c).getLong("trial_start", 0L)
        if (t == 0L) { t = System.currentTimeMillis(); sp(c).edit().putLong("trial_start", t).apply() }
        return t
    }

    /** OWNER = 수석님 개인 폰 전용 빌드: 결제 없이 항상 평생 이용 */
    fun lifetime(c: Context) = BuildConfig.OWNER || sp(c).getBoolean("lifetime", false)
    fun setLifetime(c: Context, v: Boolean) {
        if (lifetime(c) == v) return
        sp(c).edit().putBoolean("lifetime", v).apply()
        Prefs.log(c, if (v) "평생 이용권 적용" else "평생 이용권 해제")
        bump()
    }

    fun passUntil(c: Context) = sp(c).getLong("pass_until", 0L)

    fun plan(c: Context): Plan {
        if (lifetime(c)) return Plan.Lifetime
        val now = System.currentTimeMillis()
        val trialEnd = trialStart(c) + TRIAL_DAYS * DAY
        val pass = passUntil(c)
        return when {
            trialEnd > now -> Plan.Trial(trialEnd, maxOf(trialEnd, pass))   // 체험 중 광고로 연장해도 체험 혜택은 유지
            pass > now -> Plan.AdPass(pass)
            else -> Plan.Expired
        }
    }

    /** 자동 실행 가능 여부 */
    fun canRun(c: Context) = plan(c) != Plan.Expired

    /** 편의 기능(주차 위치, 목적지 고르기, 같이 켤 앱 여러 개, 화면 끄기): 체험 중이거나 평생 이용권 */
    fun pro(c: Context) = when (plan(c)) { Plan.Lifetime, is Plan.Trial -> true; else -> false }

    /** 배너 광고: 체험이 끝난 무료 사용자만, 원격으로 끌 수 있음 */
    fun showAds(c: Context) = when (plan(c)) { is Plan.AdPass, Plan.Expired -> !Remote.adsOff(c); else -> false }

    fun until(c: Context): Long? = when (val p = plan(c)) { is Plan.Trial -> p.total; is Plan.AdPass -> p.until; else -> null }

    /** 남은 날 (올림) */
    fun daysLeft(c: Context): Int? = until(c)?.let { ((it - System.currentTimeMillis() + DAY - 1) / DAY).toInt() }

    /** 광고를 끝까지 봤을 때: 지금(또는 남은 기간 끝)부터 7일 연장 */
    fun extendByAd(c: Context) {
        val now = System.currentTimeMillis()
        val base = maxOf(now, until(c) ?: now)
        val next = minOf(base + AD_DAYS * DAY, now + MAX_AHEAD)
        sp(c).edit().putLong("pass_until", next).apply()
        Prefs.log(c, "광고 보상: ${AD_DAYS}일 연장")
        bump()
    }

    fun canExtend(c: Context): Boolean {
        if (lifetime(c)) return false
        val u = until(c) ?: return true
        return u + AD_DAYS * DAY <= System.currentTimeMillis() + MAX_AHEAD
    }

    /** 끝나기 하루 전 안내는 하루 한 번만 */
    fun shouldRemind(c: Context): Boolean {
        val left = daysLeft(c) ?: return false
        if (lifetime(c) || left > 1) return false
        val last = sp(c).getLong("reminded", 0L)
        if (System.currentTimeMillis() - last < DAY) return false
        sp(c).edit().putLong("reminded", System.currentTimeMillis()).apply()
        return true
    }

    // ---------- 시험판 전용 ----------
    fun debugEndTrial(c: Context) { sp(c).edit().putLong("trial_start", System.currentTimeMillis() - TRIAL_DAYS * DAY - 1000).apply(); bump() }
    fun debugEndPass(c: Context) { sp(c).edit().putLong("pass_until", 0L).apply(); bump() }
    fun debugReset(c: Context) { sp(c).edit().clear().apply(); bump() }
}
