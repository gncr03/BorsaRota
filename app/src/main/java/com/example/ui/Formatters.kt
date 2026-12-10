package com.example.ui

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object BistFormatters {
    private val turkishLocale = Locale("tr", "TR")
    private val symbols = DecimalFormatSymbols(turkishLocale).apply {
        decimalSeparator = ','
        groupingSeparator = '.'
    }

    fun formatTl(value: Double): String {
        val df = DecimalFormat("#,##0.00", symbols)
        return "${df.format(value)} ₺"
    }

    fun formatPricePlain(value: Double): String {
        val df = DecimalFormat("#,##0.00", symbols)
        return df.format(value)
    }

    fun formatIndex(value: Double): String {
        val df = DecimalFormat("#,##0.00", symbols)
        return df.format(value)
    }

    fun formatPercent(value: Double, includeSign: Boolean = true): String {
        val cleaned = if (kotlin.math.abs(value) < 0.005) 0.0 else value
        val sign = when {
            cleaned < 0.0 -> "-"
            includeSign && cleaned > 0.0 -> "+"
            else -> ""
        }
        val df = DecimalFormat("0.00", symbols)
        return "$sign%${df.format(kotlin.math.abs(cleaned))}"
    }

    fun formatRiskReward(value: Double): String {
        val df = DecimalFormat("0.0", symbols)
        return "1 : ${df.format(value)}"
    }

    fun formatVolume(volume: Long): String = when {
        volume >= 1_000_000_000L -> String.format(turkishLocale, "%.2f Mr", volume / 1_000_000_000.0)
        volume >= 1_000_000L -> String.format(turkishLocale, "%.2f Mn", volume / 1_000_000.0)
        volume >= 1_000L -> String.format(turkishLocale, "%.1f B", volume / 1_000.0)
        else -> volume.toString()
    }

    fun formatCompactTl(amount: Double): String {
        val absVal = kotlin.math.abs(amount)
        return when {
            absVal >= 1_000_000_000.0 -> String.format(turkishLocale, "%.2f Mr ₺", absVal / 1_000_000_000.0)
            absVal >= 1_000_000.0 -> String.format(turkishLocale, "%.1f Mn ₺", absVal / 1_000_000.0)
            absVal >= 1_000.0 -> String.format(turkishLocale, "%.0f B ₺", absVal / 1_000.0)
            else -> String.format(turkishLocale, "%.0f ₺", absVal)
        }
    }

    fun formatSignedCompactTl(amount: Double): String {
        val prefix = when {
            amount > 0.0 -> "+"
            amount < 0.0 -> "-"
            else -> ""
        }
        return "$prefix${formatCompactTl(amount)}"
    }

    fun formatCandleDate(timestampSec: Long, isIntraday: Boolean): String {
        val pattern = if (isIntraday) "dd MMM HH:mm" else "dd MMM yyyy"
        val sdf = SimpleDateFormat(pattern, turkishLocale)
        return sdf.format(Date(timestampSec * 1000L))
    }

    fun formatUpdatedTime(millis: Long): String {
        val sdf = SimpleDateFormat("HH:mm", turkishLocale)
        return sdf.format(Date(millis))
    }

    fun formatUpdatedTimeWithSeconds(millis: Long): String {
        val sdf = SimpleDateFormat("HH:mm:ss", turkishLocale)
        return sdf.format(Date(millis))
    }
}
