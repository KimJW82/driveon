package kr.jwstudio.driveon

import android.app.Activity
import android.content.Context
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kotlin.concurrent.thread

/**
 * AdMob 광고
 * - 배너: 대기 화면 아래 (체험이 끝난 무료 사용자만, 운행 중에는 절대 안 보임)
 * - 보상형: 사용자가 직접 눌러서 볼 때만 → 끝까지 보면 7일 연장
 */
object Ads {
    @Volatile private var started = false

    fun init(c: Context) {
        if (started) return
        started = true
        thread(name = "ads-init") { MobileAds.initialize(c.applicationContext) {} }
    }

    /** 운행 중이면 광고 금지 */
    fun allowedNow(): Boolean = Engine.state.value == DriveState.Idle

    /**
     * 보상형 광고를 불러와 바로 보여 준다.
     * onResult(true) = 끝까지 봐서 연장됨, false = 실패/중간에 닫음 (msg 에 이유)
     */
    fun showRewarded(a: Activity, onResult: (Boolean, String?) -> Unit) {
        if (!allowedNow()) { onResult(false, "운행 중에는 광고를 보여 주지 않아요"); return }
        init(a)
        RewardedAd.load(a, BuildConfig.AD_REWARDED, AdRequest.Builder().build(), object : RewardedAdLoadCallback() {
            override fun onAdLoaded(ad: RewardedAd) {
                var earned = false
                ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                    override fun onAdDismissedFullScreenContent() {
                        onResult(earned, if (earned) null else "광고를 끝까지 봐야 연장돼요")
                    }
                    override fun onAdFailedToShowFullScreenContent(e: AdError) { onResult(false, "광고를 보여 주지 못했어요") }
                }
                ad.show(a) { earned = true; License.extendByAd(a) }
            }
            override fun onAdFailedToLoad(e: LoadAdError) {
                Prefs.log(a, "보상형 광고 불러오기 실패 (${e.code})")
                onResult(false, if (e.code == AdRequest.ERROR_CODE_NETWORK_ERROR) "인터넷 연결을 확인해 주세요" else "지금은 보여 줄 광고가 없어요. 잠시 뒤 다시 눌러 주세요")
            }
        })
    }
}
