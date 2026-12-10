package com.uhammers.voicetimer

/**
 * Turns spoken Hebrew like "טיימר ל-40 דקות", "טיימר לעשר דקות", "טיימר לשעה וחצי"
 * into a number of seconds. No Android dependencies, so it can be tested anywhere.
 */
object HebrewParser {

    private val numbers: Map<String, Double> = mapOf(
        "אחד" to 1.0, "אחת" to 1.0,
        "שניים" to 2.0, "שנים" to 2.0, "שתיים" to 2.0, "שתים" to 2.0, "שני" to 2.0, "שתי" to 2.0,
        "שלוש" to 3.0, "שלושה" to 3.0, "שלושת" to 3.0, "שלש" to 3.0, "שלשה" to 3.0,
        "ארבע" to 4.0, "ארבעה" to 4.0, "ארבעת" to 4.0,
        "חמש" to 5.0, "חמישה" to 5.0, "חמשה" to 5.0, "חמשת" to 5.0,
        "שש" to 6.0, "שישה" to 6.0, "ששה" to 6.0, "ששת" to 6.0,
        "שבע" to 7.0, "שבעה" to 7.0, "שבעת" to 7.0,
        "שמונה" to 8.0, "שמונת" to 8.0,
        "תשע" to 9.0, "תשעה" to 9.0, "תשעת" to 9.0,
        "עשר" to 10.0, "עשרה" to 10.0, "עשרת" to 10.0,
        "עשרים" to 20.0, "שלושים" to 30.0, "שלשים" to 30.0, "ארבעים" to 40.0,
        "חמישים" to 50.0, "שישים" to 60.0, "שבעים" to 70.0, "שמונים" to 80.0,
        "תשעים" to 90.0, "מאה" to 100.0
    )

    /** word -> (seconds per unit, implied count) */
    private val units: Map<String, Pair<Int, Int>> = mapOf(
        "שנייה" to (1 to 1), "שניה" to (1 to 1), "שניות" to (1 to 1), "שנ" to (1 to 1),
        "דקה" to (60 to 1), "דקות" to (60 to 1), "דק" to (60 to 1), "דקותיים" to (60 to 2),
        "שעה" to (3600 to 1), "שעות" to (3600 to 1), "שעתיים" to (3600 to 2)
    )

    private val fractions: Map<String, Double> = mapOf("חצי" to 0.5, "רבע" to 0.25)

    private sealed class Tok {
        data class Num(val v: Double) : Tok()
        data class Unit(val sec: Int, val count: Int) : Tok()
        data class Frac(val v: Double) : Tok()
        object Quarters : Tok()
        data class Clock(val sec: Int) : Tok()
    }

    private val cancelWords = listOf("בטל", "ביטול", "תבטל", "עצור", "תעצור", "הפסק", "תפסיק")

    fun isCancel(text: String): Boolean = cancelWords.any { text.contains(it) }

    /** Seconds, or null when no duration was understood. */
    fun parse(text: String): Int? {
        var s = text
            .replace("טיימר", " ").replace("טימר", " ")
            .replace('-', ' ').replace('־', ' ').replace('"', ' ').replace('\'', ' ')
            .replace('׳', ' ').replace('״', ' ').replace(',', ' ').replace('?', ' ').replace('!', ' ')
        s = s.replace(Regex("(?<=[א-ת])(?=\\d)"), " ").replace(Regex("(?<=\\d)(?=[א-ת])"), " ")
        val toks = s.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.mapNotNull { resolve(it) }
        // Without the word "טיימר", only accept phrases that name an amount ("40 דקות"),
        // so a stray "מה השעה" does not start a one-hour timer.
        val hasTrigger = text.contains("טיימר") || text.contains("טימר")
        if (!hasTrigger && toks.none { it is Tok.Num || it is Tok.Frac || it is Tok.Clock || (it is Tok.Unit && it.count > 1) }) return null

        var total = 0.0
        var pending: Double? = null
        var lastUnit = 0
        for (i in toks.indices) {
            when (val t = toks[i]) {
                is Tok.Num -> pending = (pending ?: 0.0) + t.v
                is Tok.Quarters -> pending = (pending ?: 1.0) * 0.25
                is Tok.Frac -> {
                    val nextIsUnit = i + 1 < toks.size && toks[i + 1] is Tok.Unit
                    if (nextIsUnit) pending = (pending ?: 1.0) * t.v
                    else if (lastUnit > 0) total += lastUnit * t.v
                }
                is Tok.Unit -> {
                    val n = pending ?: 1.0
                    total += n * t.count * t.sec
                    lastUnit = t.sec
                    pending = null
                }
                is Tok.Clock -> total += t.sec
            }
        }
        pending?.let { p ->
            val unit = when (lastUnit) { 0 -> 60; 3600 -> 60; else -> 1 }
            total += p * unit
        }
        val secs = Math.round(total).toInt()
        return if (secs in 1..(24 * 3600)) secs else null
    }

    private fun resolve(w: String): Tok? {
        val candidates = mutableListOf(w)
        if (w.length > 1 && w[0] in "ולבה") candidates += w.substring(1)
        if (w.length > 2 && (w.startsWith("ול") || w.startsWith("של"))) candidates += w.substring(2)
        for (c in candidates) {
            numbers[c]?.let { return Tok.Num(it) }
            units[c]?.let { return Tok.Unit(it.first, it.second) }
            fractions[c]?.let { return Tok.Frac(it) }
            if (c == "רבעי") return Tok.Quarters
            c.toDoubleOrNull()?.let { return Tok.Num(it) }
            if (Regex("\\d{1,2}:\\d{2}(:\\d{2})?").matches(c)) {
                val p = c.split(":").map { it.toInt() }
                val sec = if (p.size == 2) p[0] * 60 + p[1] else p[0] * 3600 + p[1] * 60 + p[2]
                return Tok.Clock(sec)
            }
        }
        return null
    }

    /** Human Hebrew text, e.g. "40 דקות", "שעה וחצי", "שעה ו-20 דקות". */
    fun describe(totalSec: Int): String {
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        if (s == 0 && m == 30 && h == 0) return "חצי שעה"
        if (s == 0 && m == 15 && h == 0) return "רבע שעה"
        if (s == 0 && m == 30 && h > 0) return hours(h) + " וחצי"
        if (s == 30 && h == 0 && m > 0) return minutes(m) + " וחצי"
        val parts = mutableListOf<String>()
        if (h > 0) parts += hours(h)
        if (m > 0) parts += minutes(m)
        if (s > 0) parts += seconds(s)
        if (parts.isEmpty()) return seconds(0)
        return parts.reduce { a, b -> if (b[0].isDigit()) "$a ו-$b" else "$a ו$b" }
    }

    private fun hours(n: Int) = when (n) { 1 -> "שעה"; 2 -> "שעתיים"; else -> "$n שעות" }
    private fun minutes(n: Int) = when (n) { 1 -> "דקה"; else -> "$n דקות" }
    private fun seconds(n: Int) = when (n) { 1 -> "שנייה"; else -> "$n שניות" }

    /** "טיימר ל-40 דקות" / "טיימר לשעה" */
    fun spokenName(totalSec: Int): String {
        val d = describe(totalSec)
        return if (d[0].isDigit()) "טיימר ל-$d" else "טיימר ל$d"
    }

    fun clock(ms: Long): String {
        val total = ((ms + 999) / 1000).coerceAtLeast(0)
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) String.format("%d:%02d:%02d", h, m, s) else String.format("%02d:%02d", m, s)
    }
}
