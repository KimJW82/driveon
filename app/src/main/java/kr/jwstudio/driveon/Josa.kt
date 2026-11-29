package kr.jwstudio.driveon

/** 한국어 조사: 받침 있으면 a, 없으면 b */
private fun hasBatchim(w: String): Boolean {
    val t = w.trimEnd()
    val ch = t.lastOrNull() ?: return false
    if (ch in '가'..'힣') return (ch - '가') % 28 != 0
    if (ch.isDigit()) return ch in "013678"            // 영·일·삼·육·칠·팔
    val s = t.lowercase()
    val last = s.last()
    // 영어 끝소리 근사: Music(뮤직) Map(맵) Chrome(크롬) Line(라인) / Tube(튜브) Mode(모드) Car(카)
    if (last == 'e') return s.length >= 2 && s[s.length - 2] in "mnl"
    return last in "bcdgklmnpt"
}

private fun josa(w: String, a: String, b: String) = w + if (hasBatchim(w)) a else b
internal fun josaProbe(w: String) = hasBatchim(w)

fun String.ig() = josa(this, "이", "가")
fun String.eul() = josa(this, "을", "를")
fun String.eun() = josa(this, "은", "는")

/** 으로/로: 받침이 있으면 '으로'(ㄹ받침은 '로') */
fun String.ro(): String {
    val ch = trimEnd().lastOrNull() ?: return this
    if (ch in '가'..'힣') { val j = (ch - '가') % 28; return this + if (j == 0 || j == 8) "로" else "으로" }
    return this + if (hasBatchimPublic(this)) "으로" else "로"
}
private fun hasBatchimPublic(w: String) = josaProbe(w)
