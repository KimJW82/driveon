package com.jw.driveon

import android.content.Context
import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 설정 저장소 + 동작 기록 */
object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("driveon", Context.MODE_PRIVATE)

    fun enabled(c: Context) = sp(c).getBoolean("enabled", true)
    fun setEnabled(c: Context, v: Boolean) = sp(c).edit().putBoolean("enabled", v).apply()

    fun navPkg(c: Context): String? = sp(c).getString("nav", null)
    fun setNavPkg(c: Context, v: String?) = sp(c).edit().putString("nav", v).apply()

    fun useCharge(c: Context) = sp(c).getBoolean("charge", true)
    fun setUseCharge(c: Context, v: Boolean) = sp(c).edit().putBoolean("charge", v).apply()

    fun useBt(c: Context) = sp(c).getBoolean("bt", false)
    fun setUseBt(c: Context, v: Boolean) = sp(c).edit().putBoolean("bt", v).apply()

    fun btDevices(c: Context): Set<String> = sp(c).getStringSet("btdev", emptySet())!!.toSet()
    fun setBtDevices(c: Context, v: Set<String>) = sp(c).edit().putStringSet("btdev", v).apply()

    fun autoClose(c: Context) = sp(c).getBoolean("autoclose", true)
    fun setAutoClose(c: Context, v: Boolean) = sp(c).edit().putBoolean("autoclose", v).apply()

    /** 연결 해제 후 종료까지 기다리는 시간(초). 짧은 접촉 불량으로 꺼지는 것 방지 */
    fun closeDelay(c: Context) = sp(c).getInt("closedelay", 10)
    fun setCloseDelay(c: Context, v: Int) = sp(c).edit().putInt("closedelay", v).apply()

    /** 0 = 홈으로 보내고 백그라운드 종료, 1 = 최근 앱 '모두 닫기'(접근성 필요) */
    fun closeMode(c: Context) = sp(c).getInt("closemode", 0)
    fun setCloseMode(c: Context, v: Int) = sp(c).edit().putInt("closemode", v).apply()

    private val fmt = SimpleDateFormat("MM/dd HH:mm:ss", Locale.KOREA)

    fun log(c: Context, msg: String) {
        Log.i("DriveOn", msg)
        val line = "${fmt.format(Date())}  $msg"
        val old = sp(c).getString("log", "")!!.split('\n').filter { it.isNotBlank() }
        val next = (listOf(line) + old).take(60).joinToString("\n")
        sp(c).edit().putString("log", next).apply()
    }

    fun logs(c: Context): List<String> = sp(c).getString("log", "")!!.split('\n').filter { it.isNotBlank() }
    fun clearLogs(c: Context) = sp(c).edit().remove("log").apply()
}
