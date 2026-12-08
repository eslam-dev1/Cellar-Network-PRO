package com.cellzing.networktools.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Thread-safe, zero-churn date and time formatting utilities backed by [ThreadLocal] instances.
 * Eliminates repeated [SimpleDateFormat] allocations inside Compose loops and background workers.
 */
object DateTimeFormatters {
    private val clockTimeFmt = threadLocalFormat("HH:mm")
    private val timeSecondsFmt = threadLocalFormat("HH:mm:ss")
    private val shortDateFmt = threadLocalFormat("MM/dd")
    private val compactTimestampFmt = threadLocalFormat("HH:mm:ss • dd/MM")
    private val minuteDateFmt = threadLocalFormat("HH:mm • dd/MM")
    private val isoDateTimeFmt = threadLocalFormat("yyyy-MM-dd HH:mm:ss")
    private val slashDateTimeFmt = threadLocalFormat("yyyy/MM/dd HH:mm:ss")
    private val fileTimestampFmt = threadLocalFormat("yyyyMMdd_HHmmss")

    private fun threadLocalFormat(pattern: String): ThreadLocal<SimpleDateFormat> =
        object : ThreadLocal<SimpleDateFormat>() {
            override fun initialValue(): SimpleDateFormat = SimpleDateFormat(pattern, Locale.US)
        }

    fun formatClockTime(timestampMillis: Long): String =
        requireNotNull(clockTimeFmt.get()).format(Date(timestampMillis))

    fun formatTimeWithSeconds(timestampMillis: Long): String =
        requireNotNull(timeSecondsFmt.get()).format(Date(timestampMillis))

    fun formatShortDate(timestampMillis: Long): String =
        requireNotNull(shortDateFmt.get()).format(Date(timestampMillis))

    fun formatCompactTimestamp(timestampMillis: Long): String =
        requireNotNull(compactTimestampFmt.get()).format(Date(timestampMillis))

    fun formatMinuteDate(timestampMillis: Long): String =
        requireNotNull(minuteDateFmt.get()).format(Date(timestampMillis))

    fun formatIsoDateTime(timestampMillis: Long): String =
        requireNotNull(isoDateTimeFmt.get()).format(Date(timestampMillis))

    fun formatSlashDateTime(timestampMillis: Long): String =
        requireNotNull(slashDateTimeFmt.get()).format(Date(timestampMillis))

    fun formatFileTimestamp(timestampMillis: Long = System.currentTimeMillis()): String =
        requireNotNull(fileTimestampFmt.get()).format(Date(timestampMillis))
}
