package kr.jwstudio.driveon

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/**
 * 원격 긴급 스위치.
 * 네비·One UI 업데이트로 어떤 기능이 고장 나면, 앱 업데이트 없이 그 기능만 끈다.
 * 받지 못하면 마지막으로 받은 값, 처음이면 '모두 정상'으로 동작한다 (스위치가 앱을 멈추게 하지 않게).
 *
 * {
 *   "routeOff": ["com.skt.tmap.ku"],   // 이 네비는 목적지 안내 대신 그냥 실행
 *   "closeCardsOff": false,            // '켰던 앱만 끄기' 대신 홈 + 백그라운드 종료
 *   "quickPickOff": false,             // 탈 때 목적지 카드 끄기
 *   "parkingOff": false,               // 주차 위치 저장 끄기
 *   "adsOff": false,                   // 광고 끄기
 *   "notice": ""                       // 메인 화면 안내 문구
 * }
 */
object Remote {
    private const val EVERY = 3 * 3_600_000L
    @Volatile private var cached: JSONObject? = null

    private fun sp(c: Context) = c.getSharedPreferences("driveon_remote", Context.MODE_PRIVATE)

    private fun json(c: Context): JSONObject {
        cached?.let { return it }
        val j = try { JSONObject(sp(c).getString("json", "{}")!!) } catch (_: Exception) { JSONObject() }
        cached = j
        return j
    }

    fun routeOff(c: Context, pkg: String): Boolean {
        val a = json(c).optJSONArray("routeOff") ?: return false
        return (0 until a.length()).any { a.optString(it) == pkg }
    }
    fun closeCardsOff(c: Context) = json(c).optBoolean("closeCardsOff", false)
    fun quickPickOff(c: Context) = json(c).optBoolean("quickPickOff", false)
    fun parkingOff(c: Context) = json(c).optBoolean("parkingOff", false)
    fun adsOff(c: Context) = json(c).optBoolean("adsOff", false)
    fun notice(c: Context): String = json(c).optString("notice", "").trim()
    fun lastFetch(c: Context) = sp(c).getLong("at", 0L)

    fun refresh(c: Context, force: Boolean = false, done: ((Boolean) -> Unit)? = null) {
        val app = c.applicationContext
        if (!force && System.currentTimeMillis() - lastFetch(app) < EVERY) { done?.invoke(false); return }
        thread(name = "remote-config") {
            var ok = false
            try {
                val conn = URL(BuildConfig.CONFIG_URL).openConnection() as HttpURLConnection
                conn.connectTimeout = 5000; conn.readTimeout = 5000
                conn.setRequestProperty("Cache-Control", "no-cache")
                if (conn.responseCode == 200) {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val j = JSONObject(body)
                    val changed = j.toString() != json(app).toString()
                    sp(app).edit().putString("json", j.toString()).putLong("at", System.currentTimeMillis()).apply()
                    cached = j
                    ok = true
                    if (changed) { Prefs.log(app, "원격 설정 바뀜: ${summary(j)}"); License.tick.value++ }
                } else sp(app).edit().putLong("at", System.currentTimeMillis()).apply()
                conn.disconnect()
            } catch (_: Exception) { /* 오프라인 등: 마지막 값 유지 */ }
            done?.invoke(ok)
        }
    }

    fun summary(j: JSONObject): String {
        val parts = mutableListOf<String>()
        j.optJSONArray("routeOff")?.let { a -> if (a.length() > 0) parts += "길안내 끔(" + (0 until a.length()).joinToString(",") { Engine.KNOWN_NAVS[a.optString(it)] ?: a.optString(it) } + ")" }
        if (j.optBoolean("closeCardsOff")) parts += "켰던 앱만 끄기 끔"
        if (j.optBoolean("quickPickOff")) parts += "목적지 카드 끔"
        if (j.optBoolean("parkingOff")) parts += "주차 위치 끔"
        if (j.optBoolean("adsOff")) parts += "광고 끔"
        return if (parts.isEmpty()) "모두 정상" else parts.joinToString(" · ")
    }
    fun summary(c: Context) = summary(json(c))
}
