package kr.jwstudio.driveon

import android.animation.ObjectAnimator
import android.os.Bundle
import android.os.SystemClock
import android.graphics.Color
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.animation.doOnEnd
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import kr.jwstudio.driveon.ui.App
import kr.jwstudio.driveon.ui.DriveOnTheme

class MainActivity : ComponentActivity() {
    companion object {
        /** 알림에서 열 화면 (main / help / paywall) */
        val openScreen = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra("screen")?.let { openScreen.value = it }
    }

    override fun onResume() {
        super.onResume()
        Remote.refresh(this)
        Billing.restore(null)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        val t0 = SystemClock.uptimeMillis()
        // 로고 애니메이션(약 1초)이 끝까지 보이도록 잠깐 유지
        splash.setKeepOnScreenCondition { savedInstanceState == null && SystemClock.uptimeMillis() - t0 < 950 }
        splash.setOnExitAnimationListener { v ->
            ObjectAnimator.ofFloat(v.view, "alpha", 1f, 0f).apply {
                duration = 220
                doOnEnd { v.remove() }
                start()
            }
        }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        Engine.restore(this)
        License.trialStart(this)
        if (!BuildConfig.OWNER) { Billing.init(this); Ads.init(this) }
        intent?.getStringExtra("screen")?.let { openScreen.value = it }
        setContent { DriveOnTheme { App() } }
    }
}
