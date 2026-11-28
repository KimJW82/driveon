package com.jw.driveon

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

/** 1단계 시제품 화면: 설정 + 권한 + 테스트 + 기록 */
class MainActivity : Activity() {

    private lateinit var body: LinearLayout
    private val dp get() = resources.displayMetrics.density
    private fun px(v: Int) = (v * dp).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val scroll = ScrollView(this)
        body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(16), px(20), px(16), px(32))
            setBackgroundColor(Color.parseColor("#F4F6FA"))
        }
        scroll.addView(body)
        scroll.setBackgroundColor(Color.parseColor("#F4F6FA"))
        // 안드로이드 15+ 는 화면 끝까지 그려지므로 상태바·내비게이션바만큼 여백을 직접 준다
        scroll.setOnApplyWindowInsetsListener { _, insets ->
            val top: Int
            val bottom: Int
            if (Build.VERSION.SDK_INT >= 30) {
                val i = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                top = i.top; bottom = i.bottom
            } else {
                @Suppress("DEPRECATION") run { top = insets.systemWindowInsetTop; bottom = insets.systemWindowInsetBottom }
            }
            body.setPadding(px(16), top + px(16), px(16), bottom + px(32))
            insets
        }
        setContentView(scroll)
        // 밝은 배경이므로 상태바·내비게이션바 아이콘을 어둡게
        if (Build.VERSION.SDK_INT >= 30) {
            window.insetsController?.setSystemBarsAppearance(
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS)
        } else if (Build.VERSION.SDK_INT >= 23) {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        }
        if (Prefs.enabled(this)) DriveService.start(this)
    }

    override fun onResume() {
        super.onResume()
        render()
        // 서비스가 막 시작된 경우 상태 표시를 한 번 더 갱신
        body.postDelayed({ if (!isFinishing) render() }, 700)
    }

    // ---------- 화면 그리기 ----------

    private fun render() {
        body.removeAllViews()
        body.addView(text("드라이브온", 26f, bold = true))
        body.addView(text("차에 타면 네비가 켜지고, 내리면 꺼집니다 (시제품 0.1)", 14f, color = "#667085").also { it.setPadding(0, px(2), 0, px(12)) })

        // 사용 스위치
        card {
            val sw = Switch(this).apply {
                text = "자동 실행 사용"
                textSize = 18f
                isChecked = Prefs.enabled(this@MainActivity)
                setOnCheckedChangeListener { _, v ->
                    Prefs.setEnabled(this@MainActivity, v)
                    if (v) DriveService.start(this@MainActivity) else DriveService.stop(this@MainActivity)
                    body.postDelayed({ render() }, 500)
                }
            }
            it.addView(sw)
            it.addView(text(if (DriveService.running) "● 대기 중 — 차량 연결을 감시하고 있습니다" else "○ 꺼짐", 14f,
                color = if (DriveService.running) "#12B76A" else "#98A2B3"))
        }

        // 네비 앱
        section("1. 네비 앱")
        card {
            it.addView(text(Engine.appLabel(this, Prefs.navPkg(this)), 18f, bold = true))
            it.addView(button("네비 앱 고르기") { pickNav() })
        }

        // 실행 조건
        section("2. 언제 켤까요")
        card {
            it.addView(check("충전기를 꽂으면 (유선·무선)", Prefs.useCharge(this)) { v -> Prefs.setUseCharge(this, v) })
            it.addView(check("차량 블루투스가 연결되면", Prefs.useBt(this)) { v ->
                Prefs.setUseBt(this, v)
                if (v && Prefs.btDevices(this).isEmpty()) pickBt()
                render()
            })
            if (Prefs.useBt(this)) {
                val n = Prefs.btDevices(this).size
                it.addView(text(if (n == 0) "선택된 기기 없음" else "선택된 기기 ${n}개", 14f, color = "#667085"))
                it.addView(button("블루투스 기기 고르기") { pickBt() })
            }
        }

        // 종료
        section("3. 내리면")
        card {
            it.addView(check("연결이 끊기면 네비 자동 종료", Prefs.autoClose(this)) { v -> Prefs.setAutoClose(this, v); render() })
            if (Prefs.autoClose(this)) {
                val d = Prefs.closeDelay(this)
                it.addView(button("끊긴 뒤 ${d}초 기다렸다 종료 (바꾸기)") {
                    val opts = intArrayOf(0, 5, 10, 30, 60)
                    AlertDialog.Builder(this).setTitle("기다리는 시간")
                        .setItems(opts.map { s -> "${s}초" }.toTypedArray()) { _, w -> Prefs.setCloseDelay(this, opts[w]); render() }
                        .show()
                })
                val modes = arrayOf("기본: 홈 화면으로 보내고 종료", "확실하게: 최근 앱 '모두 닫기' (접근성 필요)")
                it.addView(button(modes[Prefs.closeMode(this)] + " (바꾸기)") {
                    AlertDialog.Builder(this).setTitle("종료 방식")
                        .setItems(modes) { _, w -> Prefs.setCloseMode(this, w); render() }
                        .show()
                })
            }
        }

        // 권한
        section("4. 필요한 권한")
        card {
            if (Build.VERSION.SDK_INT >= 33) perm("알림", checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED, it) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
            }
            perm("다른 앱 위에 표시 (네비 자동 실행에 필수)", Settings.canDrawOverlays(this), it) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            }
            val pm = getSystemService(PowerManager::class.java)
            perm("배터리 최적화 예외 (감시가 끊기지 않게)", pm.isIgnoringBatteryOptimizations(packageName), it) {
                startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
            }
            if (Build.VERSION.SDK_INT >= 31) perm("근처 기기 (블루투스 이름 확인)", checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED, it) {
                requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 2)
            }
            perm("접근성 (확실한 자동 종료용, 선택)", accessibilityOn(), it) {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }

        // 테스트
        section("5. 테스트")
        card {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(button("지금 실행") { Engine.launchNav(this) }, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(button("지금 종료") { Engine.closeNav(this) }, LinearLayout.LayoutParams(0, -2, 1f))
            it.addView(row)
        }

        // 기록
        section("동작 기록")
        card {
            val logs = Prefs.logs(this)
            it.addView(text(if (logs.isEmpty()) "아직 기록이 없습니다" else logs.take(30).joinToString("\n"), 13f, color = "#344054").also { t ->
                t.typeface = Typeface.MONOSPACE
            })
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(button("새로고침") { render() }, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(button("기록 지우기") { Prefs.clearLogs(this); render() }, LinearLayout.LayoutParams(0, -2, 1f))
            it.addView(row)
        }
    }

    private fun accessibilityOn(): Boolean {
        val want = ComponentName(this, CloseAccessibilityService::class.java).flattenToString()
        val list = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        return list.split(':').any { it.equals(want, ignoreCase = true) }
    }

    // ---------- 선택 창 ----------

    private fun pickNav() {
        val pm = packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(launcher, 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .filter { it.first != packageName }
            .distinctBy { it.first }
        val navs = apps.filter { it.first in Engine.KNOWN_NAVS }.sortedBy { Engine.KNOWN_NAVS.keys.indexOf(it.first) }
        val others = apps.filter { it.first !in Engine.KNOWN_NAVS }.sortedBy { it.second }
        val all = navs + others
        val labels = all.map { if (it.first in Engine.KNOWN_NAVS) "★ ${it.second}" else it.second }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(if (navs.isEmpty()) "네비 앱 고르기 (설치된 네비 없음)" else "네비 앱 고르기")
            .setItems(labels) { _, w -> Prefs.setNavPkg(this, all[w].first); render() }
            .show()
    }

    private fun pickBt() {
        if (Build.VERSION.SDK_INT >= 31 && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 3)
            return
        }
        val adapter = getSystemService(BluetoothManager::class.java)?.adapter
        val bonded = try { adapter?.bondedDevices?.toList() ?: emptyList() } catch (_: SecurityException) { emptyList() }
        if (bonded.isEmpty()) {
            AlertDialog.Builder(this).setMessage("연결해 본 블루투스 기기가 없습니다.\n폰 설정에서 차량 블루투스를 먼저 연결해 주세요.")
                .setPositiveButton("확인", null).show()
            return
        }
        val names = bonded.map { d -> (try { d.name } catch (_: SecurityException) { null }) ?: d.address }.toTypedArray()
        val sel = Prefs.btDevices(this).toMutableSet()
        val checked = bonded.map { it.address in sel }.toBooleanArray()
        AlertDialog.Builder(this).setTitle("차량 블루투스 기기")
            .setMultiChoiceItems(names, checked) { _, w, v -> if (v) sel.add(bonded[w].address) else sel.remove(bonded[w].address) }
            .setPositiveButton("저장") { _, _ -> Prefs.setBtDevices(this, sel); render() }
            .setNegativeButton("취소", null)
            .show()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 3 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) pickBt()
        render()
    }

    // ---------- 작은 부품 ----------

    private fun text(s: String, size: Float, bold: Boolean = false, color: String = "#101828") = TextView(this).apply {
        text = s; textSize = size; setTextColor(Color.parseColor(color))
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun section(s: String) {
        body.addView(text(s, 15f, bold = true, color = "#475467").also { it.setPadding(px(4), px(18), 0, px(6)) })
    }

    private fun card(fill: (LinearLayout) -> Unit) {
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(16), px(14), px(16), px(14))
            background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = 16 * dp }
        }
        fill(c)
        body.addView(c, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = px(4) })
    }

    private fun button(s: String, onClick: () -> Unit) = Button(this).apply {
        text = s; textSize = 15f; isAllCaps = false
        setOnClickListener { onClick() }
    }

    private fun check(s: String, v: Boolean, onChange: (Boolean) -> Unit) = CheckBox(this).apply {
        text = s; textSize = 16f; isChecked = v
        setPadding(px(4), px(6), 0, px(6))
        setOnCheckedChangeListener { _, b -> onChange(b) }
    }

    private fun perm(label: String, ok: Boolean, parent: LinearLayout, fix: () -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, px(4), 0, px(4))
        }
        row.addView(text((if (ok) "✅ " else "❌ ") + label, 15f), LinearLayout.LayoutParams(0, -2, 1f))
        if (!ok) row.addView(button("켜기") { fix() })
        parent.addView(row)
    }

    @Suppress("unused")
    private fun gap() = View(this).apply { layoutParams = LinearLayout.LayoutParams(1, px(8)) }
}
