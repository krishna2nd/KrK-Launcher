package com.tilelauncher.tv.data

import android.net.TrafficStats
import java.util.Locale

data class SpeedSample(val rxPerSecond: Long = 0L, val txPerSecond: Long = 0L, val available: Boolean = true)

/**
 * Real-time network throughput from [TrafficStats]: two totals sampled a second apart,
 * which needs no permission and works on Wi-Fi, Ethernet and mobile alike.
 */
object NetworkSpeed {

    private var lastRx = -1L
    private var lastTx = -1L
    private var lastAt = 0L

    @Synchronized
    fun sample(): SpeedSample {
        val rx = TrafficStats.getTotalRxBytes()
        val tx = TrafficStats.getTotalTxBytes()
        val now = System.currentTimeMillis()
        if (rx == TrafficStats.UNSUPPORTED.toLong() || tx == TrafficStats.UNSUPPORTED.toLong()) {
            return SpeedSample(available = false)
        }
        val previousRx = lastRx
        val previousTx = lastTx
        val previousAt = lastAt
        lastRx = rx
        lastTx = tx
        lastAt = now
        if (previousRx < 0 || previousAt <= 0) return SpeedSample()
        val seconds = ((now - previousAt).coerceAtLeast(1)) / 1000.0
        return SpeedSample(
            rxPerSecond = ((rx - previousRx).coerceAtLeast(0) / seconds).toLong(),
            txPerSecond = ((tx - previousTx).coerceAtLeast(0) / seconds).toLong()
        )
    }

    /** `0 B/s`, `812 KB/s`, `12.4 MB/s`. */
    fun format(bytesPerSecond: Long): String {
        val value = bytesPerSecond.coerceAtLeast(0)
        return when {
            value < 1024 -> "$value B/s"
            value < 1024 * 1024 -> String.format(Locale.US, "%.0f KB/s", value / 1024.0)
            value < 1024L * 1024 * 1024 -> String.format(Locale.US, "%.1f MB/s", value / (1024.0 * 1024))
            else -> String.format(Locale.US, "%.2f GB/s", value / (1024.0 * 1024 * 1024))
        }
    }
}
