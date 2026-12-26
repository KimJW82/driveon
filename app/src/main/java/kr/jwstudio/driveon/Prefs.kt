package kr.jwstudio.driveon

import android.content.Context
import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 설정 저장소 + 운행 기록 + 동작 기록 */
object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("driveon", Context.MODE_PRIVATE)

    fun onboarded(c: Context) = sp(c).getBoolean("onboarded", false)
    fun setOnboarded(c: Context, v: Boolean) = sp(c).edit().putBoolean("onboarded", v).apply()

    fun enabled(c: Context) = sp(c).getBoolean("enabled", true)
    fun setEnabled(c: Context, v: Boolean) = sp(c).edit().putBoolean("enabled", v).apply()

    /** 화면 맨 앞에 올 네비 */
    fun navPkg(c: Context): String? = sp(c).getString("nav", null)
    fun setNavPkg(c: Context, v: String?) = sp(c).edit().putString("nav", v).putBoolean("no_nav", false).apply()
    /** 네비 없이 고른 앱만 켜기 */
    fun noNav(c: Context): Boolean = sp(c).getBoolean("no_nav", false)
    fun setNoNav(c: Context) = sp(c).edit().putString("nav", null).putBoolean("no_nav", true).apply()

    /** 네비와 같이 켤 앱 (순서 유지) */
    fun extraPkgs(c: Context): List<String> = sp(c).getString("extras", "")!!.split(',').filter { it.isNotBlank() }
    fun setExtraPkgs(c: Context, v: List<String>) = sp(c).edit().putString("extras", v.distinct().joinToString(",")).apply()

    /** 실행 순서: 같이 켤 앱 먼저, 네비는 마지막(맨 앞 화면) */
    fun launchList(c: Context): List<String> = (extraPkgs(c).filter { it != navPkg(c) } + listOfNotNull(navPkg(c))).distinct()

    fun useCharge(c: Context) = sp(c).getBoolean("charge", true)
    fun setUseCharge(c: Context, v: Boolean) = sp(c).edit().putBoolean("charge", v).apply()

    fun useBt(c: Context) = sp(c).getBoolean("bt", false)
    fun setUseBt(c: Context, v: Boolean) = sp(c).edit().putBoolean("bt", v).apply()

    fun btDevices(c: Context): Set<String> = sp(c).getStringSet("btdev", emptySet())!!.toSet()
    fun setBtDevices(c: Context, v: Set<String>) = sp(c).edit().putStringSet("btdev", v).apply()

    /** 주소 → 표시 이름 (권한이 풀려도 이름을 보여 주기 위해 저장) */
    fun btName(c: Context, addr: String): String = sp(c).getString("btname_$addr", null) ?: addr
    fun setBtName(c: Context, addr: String, name: String) = sp(c).edit().putString("btname_$addr", name).apply()

    fun autoClose(c: Context) = sp(c).getBoolean("autoclose", true)
    fun setAutoClose(c: Context, v: Boolean) = sp(c).edit().putBoolean("autoclose", v).apply()

    fun closeDelay(c: Context) = sp(c).getInt("closedelay", 10)
    fun setCloseDelay(c: Context, v: Int) = sp(c).edit().putInt("closedelay", v).apply()

    /** 0 = 켰던 앱만 끄기, 1 = 최근 앱 모두 닫기 */
    fun closeMode(c: Context) = sp(c).getInt("closemode", 0)
    fun setCloseMode(c: Context, v: Int) = sp(c).edit().putInt("closemode", v).apply()

    fun screenOff(c: Context) = sp(c).getBoolean("screenoff", false)
    fun setScreenOff(c: Context, v: Boolean) = sp(c).edit().putBoolean("screenoff", v).apply()

    /** 잠깐 정차 허용 시간(분). 이 안에 다시 타면 하던 안내를 이어서. 0이면 바로 완전히 끔 */
    fun resumeMin(c: Context) = sp(c).getInt("resumemin", 10)
    fun setResumeMin(c: Context, v: Int) = sp(c).edit().putInt("resumemin", v).apply()

    // ---------- 주차 위치 ----------
    fun parkingOn(c: Context) = sp(c).getBoolean("parking", false)
    fun setParkingOn(c: Context, v: Boolean) = sp(c).edit().putBoolean("parking", v).apply()
    fun parking(c: Context): Triple<Double, Double, Long>? {
        val t = sp(c).getLong("park_t", 0L); if (t == 0L) return null
        return Triple(sp(c).getString("park_lat", "0")!!.toDouble(), sp(c).getString("park_lng", "0")!!.toDouble(), t)
    }
    fun setParking(c: Context, lat: Double, lng: Double) = sp(c).edit()
        .putString("park_lat", lat.toString()).putString("park_lng", lng.toString()).putLong("park_t", System.currentTimeMillis()).apply()

    // ---------- 자주 가는 곳 · 빠른 선택 ----------
    fun quickPick(c: Context) = sp(c).getBoolean("quickpick", true)
    fun setQuickPick(c: Context, v: Boolean) = sp(c).edit().putBoolean("quickpick", v).apply()
    /** 즐겨찾기 (최대 3곳): 이름|위도|경도 */
    fun favorites(c: Context): List<Triple<String, Double, Double>> = sp(c).getString("favs", "")!!.split(";;").filter { it.isNotBlank() }
        .mapNotNull { s -> s.split('|').takeIf { it.size == 3 }?.let { p -> val a = p[1].toDoubleOrNull(); val b = p[2].toDoubleOrNull(); if (a == null || b == null) null else Triple(p[0], a, b) } }
    fun setFavorites(c: Context, v: List<Triple<String, Double, Double>>) =
        sp(c).edit().putString("favs", v.take(3).joinToString(";;") { "${it.first.replace("|", " ").replace(";", " ")}|${it.second}|${it.third}" }).apply()

    // ---------- 출퇴근 자동 길안내 ----------
    fun autoRoute(c: Context) = sp(c).getBoolean("autoroute", false)
    fun setAutoRoute(c: Context, v: Boolean) = sp(c).edit().putBoolean("autoroute", v).apply()
    /** kind = "home" | "work" → (이름, 위도, 경도) */
    fun place(c: Context, kind: String): Triple<String, Double, Double>? {
        val n = sp(c).getString("${kind}_name", null) ?: return null
        return Triple(n, sp(c).getString("${kind}_lat", "0")!!.toDouble(), sp(c).getString("${kind}_lng", "0")!!.toDouble())
    }
    fun setPlace(c: Context, kind: String, name: String?, lat: Double = 0.0, lng: Double = 0.0) {
        val e = sp(c).edit()
        if (name == null) e.remove("${kind}_name") else e.putString("${kind}_name", name).putString("${kind}_lat", lat.toString()).putString("${kind}_lng", lng.toString())
        e.apply()
    }

    /** 이번 운행에 실제로 켠 앱 (끌 때 사용) */
    fun launched(c: Context): List<String> = sp(c).getString("launched", "")!!.split(',').filter { it.isNotBlank() }
    fun setLaunched(c: Context, v: List<String>) = sp(c).edit().putString("launched", v.joinToString(",")).apply()

    /** 잠금 화면이라 못 끈 앱이 있음 → 잠금을 풀 때 끔 */
    fun pendingClose(c: Context) = sp(c).getBoolean("pending_close", false)
    fun setPendingClose(c: Context, v: Boolean) = sp(c).edit().putBoolean("pending_close", v).apply()

    // ---------- 운행 기록 ----------
    fun drivingSince(c: Context) = sp(c).getLong("since", 0L)
    fun drivingSource(c: Context) = sp(c).getString("since_src", "") ?: ""
    fun startTrip(c: Context, source: String) = sp(c).edit().putLong("since", System.currentTimeMillis()).putLong("last_plugged", System.currentTimeMillis()).putString("since_src", source).apply()

    /** 정차 시작 시각 (운행 기록의 끝 시각으로 씀) */
    fun pausedAt(c: Context) = sp(c).getLong("paused_at", 0L)
    fun setPausedAt(c: Context, v: Long) = sp(c).edit().putLong("paused_at", v).apply()

    /** 운행 중 마지막으로 '충전 중'을 확인한 시각 (해제 신호를 놓쳤을 때 운행 끝 시각으로 씀) */
    fun lastPlugged(c: Context) = sp(c).getLong("last_plugged", 0L)
    fun setLastPlugged(c: Context, v: Long) = sp(c).edit().putLong("last_plugged", v).apply()

    fun endTrip(c: Context) {
        val s = drivingSince(c)
        if (s <= 0) return
        val e = pausedAt(c).takeIf { it > s } ?: System.currentTimeMillis()
        setPausedAt(c, 0L)
        val list = (listOf("$s-$e") + sp(c).getString("trips", "")!!.split(',').filter { it.isNotBlank() }).take(30)
        sp(c).edit().putString("trips", list.joinToString(",")).putLong("since", 0L).apply()
    }

    /** (시작, 끝) 목록, 최신 순. 1분 미만은 시험·접촉 불량으로 보고 숨김 */
    fun trips(c: Context): List<Pair<Long, Long>> = sp(c).getString("trips", "")!!.split(',').filter { it.isNotBlank() }
        .mapNotNull { t ->
            val p = t.split('-')
            if (p.size != 2) null else {
                val a = p[0].toLongOrNull(); val b = p[1].toLongOrNull()
                if (a == null || b == null) null else a to b
            }
        }
        .filter { it.second - it.first >= 60_000 }

    // ---------- 동작 기록 ----------
    private val fmt = SimpleDateFormat("MM/dd HH:mm:ss", Locale.KOREA)

    fun log(c: Context, msg: String) {
        Log.i("DriveOn", msg)
        val line = "${fmt.format(Date())}  $msg"
        val old = sp(c).getString("log", "")!!.split('\n').filter { it.isNotBlank() }
        sp(c).edit().putString("log", (listOf(line) + old).take(80).joinToString("\n")).apply()
    }

    fun logs(c: Context): List<String> = sp(c).getString("log", "")!!.split('\n').filter { it.isNotBlank() }

    /** 샤오미 권한 상태를 못 읽는 폰: 설정 화면을 한 번 열어 봤으면 된 것으로 */
    fun miuiOpened(c: Context, key: String): Boolean = sp(c).getBoolean("miui_$key", false)
    fun setMiuiOpened(c: Context, key: String) = sp(c).edit().putBoolean("miui_$key", true).apply()
}
