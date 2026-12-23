package com.example.core

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

object InrFormatter {
    private const val MASKED = "₹ ••••••"

    fun formatPaise(
        paise: Long,
        hidden: Boolean = false,
        showDecimals: Boolean = false,
        signed: Boolean = false
    ): String {
        if (hidden) return MASKED
        val negative = paise < 0
        val absPaise = abs(paise)
        val rupees = absPaise / 100L
        val remPaise = absPaise % 100L

        val formattedInt = formatIndianInteger(rupees)
        val prefix = when {
            negative -> "-₹"
            signed && paise > 0 -> "+₹"
            else -> "₹"
        }
        return if (showDecimals || remPaise != 0L) {
            "$prefix$formattedInt.${remPaise.toString().padStart(2, '0')}"
        } else {
            "$prefix$formattedInt"
        }
    }

    fun formatCompactPaise(paise: Long, hidden: Boolean = false): String {
        if (hidden) return "₹ •••"
        val sign = if (paise < 0) "-" else ""
        val rupees = abs(paise) / 100.0
        return when {
            rupees >= 1_00_00_000.0 -> "$sign₹${String.format(Locale.US, "%.2f", rupees / 1_00_00_000.0)}Cr"
            rupees >= 1_00_000.0 -> "$sign₹${String.format(Locale.US, "%.2f", rupees / 1_00_000.0)}L"
            rupees >= 1_000.0 -> "$sign₹${String.format(Locale.US, "%.1f", rupees / 1_000.0)}K"
            else -> "$sign₹${rupees.toLong()}"
        }
    }

    fun formatPercent(pct: Double?, signed: Boolean = true): String {
        if (pct == null || pct.isNaN() || pct.isInfinite()) return "—"
        val prefix = if (signed && pct > 0) "+" else ""
        return "$prefix${String.format(Locale.US, "%.2f", pct)}%"
    }

    private fun formatIndianInteger(value: Long): String {
        val digits = value.toString()
        if (digits.length <= 3) return digits
        val lastThree = digits.takeLast(3)
        val rest = digits.dropLast(3)
        val groupedRest = StringBuilder()
        var count = 0
        for (i in rest.length - 1 downTo 0) {
            groupedRest.append(rest[i])
            count++
            if (count == 2 && i > 0) {
                groupedRest.append(',')
                count = 0
            }
        }
        return "${groupedRest.reverse()},$lastThree"
    }

    fun parseRupeesToPaise(input: String): Long? {
        val cleaned = input.trim()
            .replace("₹", "")
            .replace(",", "")
            .replace(" ", "")
        if (cleaned.isEmpty()) return null
        val value = cleaned.toDoubleOrNull() ?: return null
        return Math.round(value * 100.0)
    }
}

object DateHelper {
    private val istZone: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")

    fun todayIso(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        fmt.timeZone = istZone
        return fmt.format(Date())
    }

    fun currentMonthKey(): String {
        val fmt = SimpleDateFormat("yyyy-MM", Locale.US)
        fmt.timeZone = istZone
        return fmt.format(Date())
    }

    fun shiftMonthKey(monthKey: String, deltaMonths: Int): String {
        val parts = monthKey.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: 2026
        val month = (parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1
        val cal = Calendar.getInstance(istZone)
        cal.set(Calendar.YEAR, year)
        cal.set(Calendar.MONTH, month)
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.add(Calendar.MONTH, deltaMonths)
        val fmt = SimpleDateFormat("yyyy-MM", Locale.US)
        fmt.timeZone = istZone
        return fmt.format(cal.time)
    }

    fun monthLabel(monthKey: String): String {
        val parseFmt = SimpleDateFormat("yyyy-MM", Locale.US).apply { timeZone = istZone }
        val outFmt = SimpleDateFormat("MMM yyyy", Locale.US).apply { timeZone = istZone }
        return try {
            val d = parseFmt.parse(monthKey) ?: return monthKey
            outFmt.format(d)
        } catch (_: Exception) {
            monthKey
        }
    }

    fun shortDateLabel(isoDate: String): String {
        val parseFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = istZone }
        val outFmt = SimpleDateFormat("dd MMM", Locale.US).apply { timeZone = istZone }
        return try {
            val d = parseFmt.parse(isoDate) ?: return isoDate
            outFmt.format(d)
        } catch (_: Exception) {
            isoDate
        }
    }

    fun daysBetweenIso(startIso: String, endIso: String): Long? {
        val parseFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
            isLenient = false
        }
        return try {
            val d1 = parseFmt.parse(startIso) ?: return null
            val d2 = parseFmt.parse(endIso) ?: return null
            (d2.time - d1.time) / 86_400_000L
        } catch (_: Exception) {
            null
        }
    }

    fun addDaysIso(isoDate: String, days: Int): String {
        val parseFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = istZone }
        val d = try { parseFmt.parse(isoDate) } catch (_: Exception) { null } ?: Date()
        val cal = Calendar.getInstance(istZone)
        cal.time = d
        cal.add(Calendar.DAY_OF_YEAR, days)
        return parseFmt.format(cal.time)
    }

    fun isValidIsoDate(value: String): Boolean {
        if (!Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(value)) return false
        val parseFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
        return try {
            parseFmt.parse(value) != null
        } catch (_: Exception) {
            false
        }
    }
}
