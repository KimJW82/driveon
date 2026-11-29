package kr.jwstudio.driveon

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.net.URLEncoder
import java.util.Calendar
import java.util.Locale

/** 주차 위치: 내릴 때 현재 위치를 한 번만 잡아 저장 */
object Parking {
    fun fgOk(c: Context) = c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    fun bgOk(c: Context) = Build.VERSION.SDK_INT < 29 || c.checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED
    fun ready(c: Context) = fgOk(c) && bgOk(c)

    @Suppress("MissingPermission")
    fun capture(c: Context) {
        if (!Prefs.parkingOn(c)) return
        if (!ready(c)) { Prefs.log(c, "→ 위치 허용이 없어 주차 위치를 저장하지 못함"); return }
        val lm = c.getSystemService(LocationManager::class.java) ?: return
        val provider = when {
            Build.VERSION.SDK_INT >= 31 && lm.hasProvider(LocationManager.FUSED_PROVIDER) -> LocationManager.FUSED_PROVIDER
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            else -> LocationManager.NETWORK_PROVIDER
        }
        val save = { loc: Location? ->
            val l = loc ?: listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
                .mapNotNull { p -> try { lm.getLastKnownLocation(p) } catch (_: Exception) { null } }.maxByOrNull { it.time }
            if (l != null) { Prefs.setParking(c, l.latitude, l.longitude); Prefs.log(c, "→ 주차 위치 저장 (오차 ${l.accuracy.toInt()}m)"); Notifs.showParked(c) }
            else Prefs.log(c, "→ 위치를 잡지 못해 주차 위치를 저장하지 못함")
        }
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                lm.getCurrentLocation(provider, null, c.mainExecutor) { first ->
                    // 실내·지하 등으로 오차가 크면 GPS로 한 번 더 잡아 더 정확한 쪽을 저장
                    if (first != null && first.accuracy > 50 && provider != LocationManager.GPS_PROVIDER && lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                        save(first)
                        lm.getCurrentLocation(LocationManager.GPS_PROVIDER, null, c.mainExecutor) { g ->
                            if (g != null && g.accuracy < first.accuracy) save(g)
                        }
                    } else save(first)
                }
            } else {
                var done = false
                val h = Handler(Looper.getMainLooper())
                val lis = object : LocationListener { override fun onLocationChanged(l: Location) { if (!done) { done = true; save(l) } } }
                @Suppress("DEPRECATION") lm.requestSingleUpdate(provider, lis, Looper.getMainLooper())
                h.postDelayed({ if (!done) { done = true; lm.removeUpdates(lis); save(null) } }, 30_000)
            }
        } catch (e: Exception) { Prefs.log(c, "→ 주차 위치 오류: ${e.javaClass.simpleName}") }
    }

    private fun nmapPlace(lat: Double, lng: Double) =
        "nmap://place?lat=$lat&lng=$lng&name=${Uri.encode("주차 위치")}&appname=kr.jwstudio.driveon" to "com.nhn.android.nmap"

    /** 지도 앱에서 주차 위치 보기: 쓰는 네비 앱 → 카카오맵 → 기본 지도 순 (앱 고르기 창이 뜨지 않게) */
    fun viewIntent(c: Context, lat: Double, lng: Double): Intent {
        val nav = Prefs.navPkg(c)
        fun has(p: String) = Engine.installed(c, p)
        val (uri, pkg) = when {
            nav == "com.nhn.android.nmap" -> nmapPlace(lat, lng)
            has("net.daum.android.map") -> "kakaomap://look?p=$lat,$lng" to "net.daum.android.map"
            has("com.nhn.android.nmap") -> nmapPlace(lat, lng)
            has("com.google.android.apps.maps") -> "geo:$lat,$lng?q=$lat,$lng(${Uri.encode("주차 위치")})" to "com.google.android.apps.maps"
            else -> "geo:$lat,$lng?q=$lat,$lng(${Uri.encode("주차 위치")})" to null
        }
        return Intent(Intent.ACTION_VIEW, Uri.parse(uri)).apply { if (pkg != null) setPackage(pkg) }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

/** 출퇴근 자동 길안내 */
object Routes {
    /** 출퇴근 시간에 '자동 출발'을 켠 경우의 목적지: 평일 4~11시 회사, 평일 15~23시 집 */
    fun destinationNow(c: Context): Pair<String, Triple<String, Double, Double>>? {
        if (!Prefs.autoRoute(c)) return null
        return suggestedKind()?.let { k -> Prefs.place(c, k)?.let { k to it } }
    }

    /** 지금 시간에 어울리는 곳 (빠른 선택 카드에서 맨 앞에 크게) */
    fun suggestedKind(): String? {
        val cal = Calendar.getInstance()
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        if (dow == Calendar.SATURDAY || dow == Calendar.SUNDAY) return null
        return when (cal.get(Calendar.HOUR_OF_DAY)) { in 4..11 -> "work"; in 15..23 -> "home"; else -> null }
    }

    /** 네비별 목적지 길안내 시작 링크. 지원하지 않으면 null */
    fun intent(pkg: String, name: String, lat: Double, lng: Double, c: Context? = null): Intent? {
        if (c != null && Remote.routeOff(c, pkg)) return null
        val n = URLEncoder.encode(name, "UTF-8")
        val uri = when (pkg) {
            "com.nhn.android.nmap" -> "nmap://navigation?dlat=$lat&dlng=$lng&dname=$n&appname=kr.jwstudio.driveon"
            "com.skt.tmap.ku" -> "tmap://route?goalname=$n&goalx=$lng&goaly=$lat"
            "net.daum.android.map" -> "kakaomap://route?ep=$lat,$lng&by=CAR"
            // 카카오내비: 표준 geo 링크로 경로 화면(3초 뒤 자동 안내) — SDK 키 불필요
            "com.locnall.KimGiSa" -> "geo:$lat,$lng?q=$lat,$lng(${Uri.encode(name)})"
            else -> return null
        }
        return Intent(Intent.ACTION_VIEW, Uri.parse(uri)).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun supported(pkg: String?, c: Context? = null) = pkg != null && intent(pkg, "", 0.0, 0.0, c) != null

    /** 주소 → 좌표 (안드로이드 기본 지오코더) */
    @Suppress("DEPRECATION")
    fun geocode(c: Context, q: String): Triple<String, Double, Double>? = try {
        Geocoder(c, Locale.KOREA).getFromLocationName(q, 1)?.firstOrNull()
            // 시·군 단위로만 잡히면(예: '경기도 오산시') 엉뚱한 곳으로 안내하므로 실패로 본다
            ?.takeIf { a -> a.thoroughfare != null || a.subLocality != null || a.featureName?.let { f -> f != a.locality && f != a.adminArea } == true }
            ?.let { a ->
                val label = a.getAddressLine(0)?.removePrefix("대한민국 ")?.trim() ?: q
                Triple(label, a.latitude, a.longitude)
            }
    } catch (_: Exception) { null }
}
