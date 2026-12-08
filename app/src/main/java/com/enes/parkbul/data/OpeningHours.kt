package com.enes.parkbul.data

import java.util.Calendar

/**
 * OSM "opening_hours" değerinin sık görülen biçimlerini çözer:
 *   "24/7", "Mo-Fr 08:00-18:00; Sa 09:00-13:00", "Mo-Su 07:00-01:00", "Mo,We 10:00-12:00,13:00-17:00", "Su off"
 * Anlaşılamayan biçimlerde null döner (uygulama "saat bilgisi yok" der).
 */
object OpeningHours {
    private val days = listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su")

    fun isOpenNow(value: String, now: Calendar = Calendar.getInstance()): Boolean? {
        val v = value.trim()
        if (v == "24/7") return true
        // Calendar: Pazar=1 … Cumartesi=7 → Mo=0 … Su=6
        val today = (now.get(Calendar.DAY_OF_WEEK) + 5) % 7
        val yesterday = (today + 6) % 7
        val minute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)

        var result: Boolean? = null
        var understood = false
        for (rawRule in v.split(';')) {
            val rule = rawRule.trim()
            if (rule.isEmpty()) continue
            val parts = rule.split(Regex("\\s+"), limit = 2)
            val (daySpec, timeSpec) = when {
                parts.size == 2 && parts[0].first().isLetter() -> parts[0] to parts[1]
                parts[0].first().isDigit() -> "Mo-Su" to rule
                else -> return null
            }
            val ruleDays = parseDays(daySpec) ?: return null
            understood = true
            if (timeSpec.trim() == "off" || timeSpec.trim() == "closed") {
                if (today in ruleDays) result = false
                continue
            }
            for (range in timeSpec.split(',')) {
                val m = Regex("""(\d{1,2}):(\d{2})\s*-\s*(\d{1,2}):(\d{2})""").find(range.trim()) ?: return null
                val (h1, m1, h2, m2) = m.destructured
                val start = h1.toInt() * 60 + m1.toInt()
                var end = h2.toInt() * 60 + m2.toInt()
                if (end <= start) end += 24 * 60 // gece yarısını geçen saatler
                if (today in ruleDays) {
                    // Sonraki kurallar öncekileri geçersiz kılar (OSM kuralı), aynı kuraldaki aralıklar birleşir.
                    if (minute in start until end) return true
                    if (result != true) result = false
                }
                if (yesterday in ruleDays && end > 24 * 60 && minute < end - 24 * 60) return true
            }
        }
        return if (understood) result ?: false else null
    }

    private fun parseDays(spec: String): Set<Int>? {
        val out = mutableSetOf<Int>()
        for (part in spec.split(',')) {
            val p = part.trim()
            if (p == "PH") continue
            val range = p.split('-')
            val a = days.indexOf(range[0])
            if (a < 0) return null
            if (range.size == 1) { out += a; continue }
            val b = days.indexOf(range[1])
            if (b < 0) return null
            var d = a
            while (true) { out += d; if (d == b) break; d = (d + 1) % 7 }
        }
        return out
    }
}
