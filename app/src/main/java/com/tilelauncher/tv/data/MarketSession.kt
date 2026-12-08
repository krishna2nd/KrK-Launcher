package com.tilelauncher.tv.data

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/** One market session badge for the status bar. */
data class MarketSessionInfo(
    val key: String,
    val label: String,
    val open: Boolean,
    val detail: String
)

/**
 * Trading-session badges for the status bar: NSE/BSE (IST), NYSE/NASDAQ (New York),
 * LSE (London) and CRYPTO (always open). Weekends count as closed.
 *
 * Uses [Calendar] so it stays safe on minSdk 24 (no java.time desugaring needed).
 */
object MarketSession {

    private data class Spec(
        val label: String,
        val zone: String,
        val openHour: Int,
        val openMinute: Int,
        val closeHour: Int,
        val closeMinute: Int
    )

    private val specs = mapOf(
        "NSE" to Spec("NSE", "Asia/Kolkata", 9, 15, 15, 30),
        "BSE" to Spec("BSE", "Asia/Kolkata", 9, 15, 15, 30),
        "NYSE" to Spec("NYSE", "America/New_York", 9, 30, 16, 0),
        "NASDAQ" to Spec("NASDAQ", "America/New_York", 9, 30, 16, 0),
        "LSE" to Spec("LSE", "Europe/London", 8, 0, 16, 30),
        "CRYPTO" to Spec("CRYPTO", "UTC", 0, 0, 24, 0)
    )

    val keys: List<String> = listOf("NSE", "NYSE", "LSE", "CRYPTO")

    fun snapshot(keys: List<String>): List<MarketSessionInfo> = keys.mapNotNull { key ->
        val spec = specs[key.uppercase()] ?: return@mapNotNull null
        state(key.uppercase(), spec)
    }

    private fun state(key: String, spec: Spec): MarketSessionInfo {
        if (key == "CRYPTO") {
            return MarketSessionInfo(key, "CRYPTO", true, "24/7")
        }
        val calendar = Calendar.getInstance(TimeZone.getTimeZone(spec.zone), Locale.US)
        val day = calendar.get(Calendar.DAY_OF_WEEK)
        val minutes = calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE)
        val openMinutes = spec.openHour * 60 + spec.openMinute
        val closeMinutes = spec.closeHour * 60 + spec.closeMinute
        val weekday = day != Calendar.SATURDAY && day != Calendar.SUNDAY
        val open = weekday && minutes in openMinutes until closeMinutes
        val detail = when {
            open -> "closes ${clock(spec.closeHour, spec.closeMinute)}"
            weekday && minutes < openMinutes -> "opens ${clock(spec.openHour, spec.openMinute)}"
            weekday -> "opens Mon ${clock(spec.openHour, spec.openMinute)}"
            day == Calendar.SATURDAY -> "opens Mon ${clock(spec.openHour, spec.openMinute)}"
            else -> "opens tomorrow ${clock(spec.openHour, spec.openMinute)}"
        }
        return MarketSessionInfo(key, spec.label, open, detail)
    }

    private fun clock(hour: Int, minute: Int): String =
        String.format(Locale.US, "%02d:%02d", hour, minute)
}
