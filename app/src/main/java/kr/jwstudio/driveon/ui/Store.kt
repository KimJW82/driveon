package kr.jwstudio.driveon.ui

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import kr.jwstudio.driveon.Engine
import kr.jwstudio.driveon.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 화면이 읽는 설정 상태 (쓰면 바로 저장) */
class Store(private val c: Context) {
    var onboarded by mutableStateOf(Prefs.onboarded(c)); private set
    var enabled by mutableStateOf(Prefs.enabled(c)); private set
    var nav by mutableStateOf(Prefs.navPkg(c)); private set
    var extras by mutableStateOf(Prefs.extraPkgs(c)); private set
    var noNav by mutableStateOf(Prefs.noNav(c)); private set
    var useCharge by mutableStateOf(Prefs.useCharge(c)); private set
    var useBt by mutableStateOf(Prefs.useBt(c)); private set
    var btDevices by mutableStateOf(Prefs.btDevices(c)); private set
    var closeDelay by mutableIntStateOf(Prefs.closeDelay(c)); private set
    var closeMode by mutableIntStateOf(Prefs.closeMode(c)); private set
    var screenOff by mutableStateOf(Prefs.screenOff(c)); private set
    var resumeMin by mutableIntStateOf(Prefs.resumeMin(c)); private set
    var parkingOn by mutableStateOf(Prefs.parkingOn(c)); private set
    var autoRoute by mutableStateOf(Prefs.autoRoute(c)); private set
    var home by mutableStateOf(Prefs.place(c, "home")); private set
    var work by mutableStateOf(Prefs.place(c, "work")); private set
    var quickPick by mutableStateOf(Prefs.quickPick(c)); private set
    var favorites by mutableStateOf(Prefs.favorites(c)); private set
    /** 설정 화면에서 돌아올 때마다 올려서 허용 상태를 다시 읽게 함 */
    var permTick by mutableIntStateOf(0)

    @JvmName("putOnboarded") fun setOnboarded(v: Boolean) { onboarded = v; Prefs.setOnboarded(c, v) }
    @JvmName("putEnabled") fun setEnabled(v: Boolean) { enabled = v; Prefs.setEnabled(c, v) }
    fun chooseNoNav() { nav = null; noNav = true; Prefs.setNoNav(c) }
    /** 1단계를 넘어갈 수 있는지: 네비를 골랐거나, 네비 없이 앱을 1개 이상 */
    fun appsReady() = nav != null || (noNav && extras.isNotEmpty())
    @JvmName("putNav") fun setNav(v: String?) { nav = v; noNav = false; Prefs.setNavPkg(c, v); extras = extras.filter { it != v }; Prefs.setExtraPkgs(c, extras) }
    fun addExtra(v: String) { if (v != nav) { extras = (extras + v).distinct(); Prefs.setExtraPkgs(c, extras) } }
    fun removeExtra(v: String) { extras = extras - v; Prefs.setExtraPkgs(c, extras) }
    @JvmName("putUseCharge") fun setUseCharge(v: Boolean) { useCharge = v; Prefs.setUseCharge(c, v) }
    @JvmName("putUseBt") fun setUseBt(v: Boolean) { useBt = v; Prefs.setUseBt(c, v) }
    fun toggleBt(addr: String, name: String) {
        btDevices = if (addr in btDevices) btDevices - addr else btDevices + addr
        Prefs.setBtName(c, addr, name); Prefs.setBtDevices(c, btDevices)
    }
    @JvmName("putCloseDelay") fun setCloseDelay(v: Int) { closeDelay = v; Prefs.setCloseDelay(c, v) }
    @JvmName("putCloseMode") fun setCloseMode(v: Int) { closeMode = v; Prefs.setCloseMode(c, v) }
    @JvmName("putScreenOff") fun setScreenOff(v: Boolean) { screenOff = v; Prefs.setScreenOff(c, v) }
    @JvmName("putResumeMin") fun setResumeMin(v: Int) { resumeMin = v; Prefs.setResumeMin(c, v) }
    @JvmName("putParkingOn") fun setParkingOn(v: Boolean) { parkingOn = v; Prefs.setParkingOn(c, v) }
    @JvmName("putAutoRoute") fun setAutoRoute(v: Boolean) { autoRoute = v; Prefs.setAutoRoute(c, v) }
    @JvmName("putQuickPick") fun setQuickPick(v: Boolean) { quickPick = v; Prefs.setQuickPick(c, v) }
    fun addFavorite(p: Triple<String, Double, Double>) { favorites = (favorites + p).take(3); Prefs.setFavorites(c, favorites) }
    fun removeFavorite(i: Int) { favorites = favorites.filterIndexed { j, _ -> j != i }; Prefs.setFavorites(c, favorites) }
    fun setPlace(kind: String, p: Triple<String, Double, Double>?) {
        Prefs.setPlace(c, kind, p?.first, p?.second ?: 0.0, p?.third ?: 0.0)
        if (kind == "home") home = p else work = p
    }

    fun label(pkg: String?) = Engine.appLabel(c, pkg)
    fun appsText(): String {
        val names = (listOfNotNull(nav) + extras).map { label(it) }
        return if (names.isEmpty()) "선택 안 함" else names.joinToString(" + ")
    }
    fun triggerText(): String {
        val parts = mutableListOf<String>()
        if (useCharge) parts += "충전"
        if (useBt) parts += if (btDevices.isEmpty()) "블루투스" else btDevices.joinToString(", ") { Prefs.btName(c, it) }
        return if (parts.isEmpty()) "없음" else parts.joinToString(" · ")
    }
    fun closeText(): String = when {
        !Prefs.autoClose(c) -> "끄지 않기"
        resumeMin > 0 -> "${resumeMin}분 정차 뒤 ${if (closeMode == 1) "모두 닫기" else "켰던 앱만 끄기"}"
        closeMode == 1 -> "${delayText(closeDelay)} 뒤 최근 앱 모두 닫기"
        else -> "${delayText(closeDelay)} 뒤 켰던 앱만 끄기"
    }
}

fun delayText(s: Int) = if (s >= 60) "${s / 60}분" else "${s}초"

// ---------------- 설치된 앱 ----------------

data class AppInfo(val pkg: String, val label: String)

fun launchableApps(c: Context): List<AppInfo> {
    val pm = c.packageManager
    val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(launcher, 0)
        .map { AppInfo(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
        .filter { it.pkg != c.packageName }
        .distinctBy { it.pkg }
        .sortedBy { it.label }
}

fun installedNavs(c: Context): List<AppInfo> =
    Engine.KNOWN_NAVS.keys.filter { Engine.installed(c, it) }.map { AppInfo(it, Engine.appLabel(c, it)) }

private val iconCache = HashMap<String, ImageBitmap>()

@Composable
fun AppIcon(pkg: String, size: Dp = 44.dp) {
    val c = LocalContext.current
    val px = with(androidx.compose.ui.platform.LocalDensity.current) { size.roundToPx() }
    val img by produceState(iconCache[pkg], pkg) {
        if (value == null) value = withContext(Dispatchers.IO) {
            try { c.packageManager.getApplicationIcon(pkg).toBitmap(px, px).asImageBitmap().also { iconCache[pkg] = it } } catch (_: Exception) { null }
        }
    }
    val bmp = img
    if (bmp != null) Image(bmp, null, Modifier.size(size).clip(RoundedCornerShape(size * 0.27f)))
    else Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.27f)).background(P.surface2), contentAlignment = Alignment.Center) {
        Text(Engine.appLabel(c, pkg).take(1), style = T.item, color = P.muted)
    }
}

// ---------------- 블루투스 기기 ----------------

data class BtDev(val addr: String, val name: String, val kind: Int) // kind: 0 차량, 1 이어폰, 2 기타

fun btPermOk(c: Context) = Build.VERSION.SDK_INT < 31 || c.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

@SuppressLint("MissingPermission")
fun bondedDevices(c: Context): List<BtDev> {
    if (!btPermOk(c)) return emptyList()
    val adapter = c.getSystemService(BluetoothManager::class.java)?.adapter ?: return emptyList()
    return try {
        adapter.bondedDevices.map { d ->
            val cls = d.bluetoothClass?.deviceClass ?: 0
            val kind = when (cls) {
                BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO, BluetoothClass.Device.AUDIO_VIDEO_HANDSFREE -> 0
                BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES, BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET -> 1
                else -> 2
            }
            BtDev(d.address, d.name ?: d.address, kind)
        }.sortedWith(compareBy({ it.kind }, { it.name }))
    } catch (_: SecurityException) { emptyList() }
}
