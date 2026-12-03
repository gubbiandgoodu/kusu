package com.example.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object Formatters {
    private val indianLocale = Locale("en", "IN")

    fun formatDate(millis: Long): String {
        val sdf = SimpleDateFormat("dd MMM yyyy", indianLocale)
        return sdf.format(Date(millis))
    }

    fun formatShortDate(millis: Long): String {
        val sdf = SimpleDateFormat("dd MMM", indianLocale)
        return sdf.format(Date(millis))
    }

    fun formatNumericDate(millis: Long): String {
        val sdf = SimpleDateFormat("dd/MM/yyyy", indianLocale)
        return sdf.format(Date(millis))
    }

    fun formatTime(millis: Long): String {
        val sdf = SimpleDateFormat("hh:mm a", indianLocale)
        return sdf.format(Date(millis))
    }

    fun formatDateTime(millis: Long): String {
        val sdf = SimpleDateFormat("dd MMM yyyy, hh:mm a", indianLocale)
        return sdf.format(Date(millis))
    }

    fun formatMonthYear(millis: Long): String {
        val sdf = SimpleDateFormat("MMMM yyyy", indianLocale)
        return sdf.format(Date(millis))
    }

    fun formatYear(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy", indianLocale)
        return sdf.format(Date(millis))
    }

    fun formatDayHeader(millis: Long): String {
        val todayStart = startOfDay(System.currentTimeMillis())
        val yesterdayStart = todayStart - 86_400_000L
        val targetStart = startOfDay(millis)
        return when (targetStart) {
            todayStart -> "Today · ${formatShortDate(millis)}"
            yesterdayStart -> "Yesterday · ${formatShortDate(millis)}"
            else -> SimpleDateFormat("EEE, dd MMM yyyy", indianLocale).format(Date(millis))
        }
    }

    fun formatRelativeTime(millis: Long): String {
        val diff = System.currentTimeMillis() - millis
        if (diff < 0) return formatDate(millis)
        val minutes = diff / 60_000L
        val hours = minutes / 60L
        val days = hours / 24L
        return when {
            minutes < 1 -> "Just now"
            minutes < 60 -> "${minutes}m ago"
            hours < 24 -> "${hours}h ago"
            days == 1L -> "Yesterday"
            days < 7 -> "${days}d ago"
            else -> formatShortDate(millis)
        }
    }

    fun formatAgeFromDob(dobMillis: Long?, nowMillis: Long = System.currentTimeMillis()): String {
        if (dobMillis == null || dobMillis <= 0L) return "Add date of birth"
        if (dobMillis > nowMillis) return "Arriving soon"

        val dob = Calendar.getInstance().apply { timeInMillis = dobMillis }
        val now = Calendar.getInstance().apply { timeInMillis = nowMillis }

        var years = now.get(Calendar.YEAR) - dob.get(Calendar.YEAR)
        var months = now.get(Calendar.MONTH) - dob.get(Calendar.MONTH)
        var days = now.get(Calendar.DAY_OF_MONTH) - dob.get(Calendar.DAY_OF_MONTH)

        if (days < 0) {
            months -= 1
            val prevMonth = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                add(Calendar.MONTH, -1)
            }
            days += prevMonth.getActualMaximum(Calendar.DAY_OF_MONTH)
        }
        if (months < 0) {
            years -= 1
            months += 12
        }

        return when {
            years >= 2 -> {
                if (months > 0) "$years yrs, $months mos" else "$years years old"
            }
            years == 1 -> {
                if (months > 0) "1 yr, $months ${if (months == 1) "mo" else "mos"}" else "1 year old"
            }
            months >= 1 -> {
                val mLabel = if (months == 1) "month" else "months"
                if (days > 0) "$months $mLabel, $days ${if (days == 1) "day" else "days"}"
                else "$months $mLabel old"
            }
            else -> {
                val totalDays = ((nowMillis - dobMillis) / 86_400_000L).toInt().coerceAtLeast(0)
                when {
                    totalDays == 0 -> "Newborn · Today"
                    totalDays == 1 -> "1 day old"
                    else -> "$totalDays days old"
                }
            }
        }
    }

    fun ageInMonths(dobMillis: Long?, targetMillis: Long = System.currentTimeMillis()): Double {
        if (dobMillis == null || dobMillis <= 0L || targetMillis < dobMillis) return 0.0
        val days = (targetMillis - dobMillis).toDouble() / 86_400_000.0
        return (days / 30.4375).coerceAtLeast(0.0)
    }

    fun formatWeight(kg: Double?): String {
        if (kg == null) return "—"
        return String.format(indianLocale, "%.2f kg", kg)
    }

    fun formatWeightDelta(deltaKg: Double?): String {
        if (deltaKg == null) return ""
        val sign = if (deltaKg >= 0) "+" else "-"
        val absVal = abs(deltaKg)
        return if (absVal < 1.0) {
            "$sign${(absVal * 1000).toInt()} g"
        } else {
            String.format(indianLocale, "%s%.2f kg", sign, absVal)
        }
    }

    fun formatLength(cm: Double?): String {
        if (cm == null) return "—"
        return String.format(indianLocale, "%.1f cm", cm)
    }

    fun formatLengthDelta(deltaCm: Double?): String {
        if (deltaCm == null) return ""
        val sign = if (deltaCm >= 0) "+" else "-"
        return String.format(indianLocale, "%s%.1f cm", sign, abs(deltaCm))
    }

    fun formatCustomValue(value: Double?, unit: String): String {
        if (value == null) return "—"
        val formattedNum = if (value % 1.0 == 0.0) {
            value.toInt().toString()
        } else {
            String.format(indianLocale, "%.2f", value).trimEnd('0').trimEnd('.')
        }
        return if (unit.isBlank()) formattedNum else "$formattedNum $unit"
    }

    fun formatCustomDelta(delta: Double?, unit: String): String {
        if (delta == null) return ""
        val sign = if (delta >= 0) "+" else "-"
        val absVal = abs(delta)
        val formattedNum = if (absVal % 1.0 == 0.0) {
            absVal.toInt().toString()
        } else {
            String.format(indianLocale, "%.2f", absVal).trimEnd('0').trimEnd('.')
        }
        return if (unit.isBlank()) "$sign$formattedNum" else "$sign$formattedNum $unit"
    }

    fun formatDurationMinutes(totalMinutes: Int): String {
        val h = totalMinutes / 60
        val m = totalMinutes % 60
        return when {
            h > 0 && m > 0 -> "${h}h ${m}m"
            h > 0 -> "${h}h"
            else -> "${m}m"
        }
    }

    fun formatReminderTime(minutesFromMidnight: Int): String {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, (minutesFromMidnight / 60).coerceIn(0, 23))
            set(Calendar.MINUTE, (minutesFromMidnight % 60).coerceIn(0, 59))
        }
        return formatTime(cal.timeInMillis)
    }

    fun startOfDay(millis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun dayKey(year: Int, monthZeroBased: Int, day: Int): Long {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun formatBytes(bytes: Long): String {
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format(indianLocale, "%.1f KB", bytes / 1024.0)
            else -> String.format(indianLocale, "%.2f MB", bytes / (1024.0 * 1024.0))
        }
    }

    fun daysUntil(futureMillis: Long): Int {
        val today = startOfDay(System.currentTimeMillis())
        val target = startOfDay(futureMillis)
        return ((target - today) / 86_400_000L).toInt()
    }
}
