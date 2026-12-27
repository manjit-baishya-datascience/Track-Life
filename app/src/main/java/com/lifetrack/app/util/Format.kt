package com.lifetrack.app.util

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val IN = Locale("en", "IN")

/** "1234567" -> "12,34,567": the last three digits, then groups of two (lakh, crore). */
private fun groupIndian(digits: String): String {
    if (digits.length <= 3) return digits
    val head = digits.dropLast(3)
    val pairs = head.reversed().chunked(2).joinToString(",").reversed()
    return pairs + "," + digits.takeLast(3)
}

/** 12345650 paise -> "₹1,23,456.50" (Indian comma grouping). Whole rupees are shown without ".00". */
fun formatMoney(paise: Long): String {
    val abs = kotlin.math.abs(paise)
    val rupees = groupIndian((abs / 100).toString())
    val rest = abs % 100
    val text = if (rest == 0L) rupees else "$rupees.%02d".format(rest)
    return (if (paise < 0) "-₹" else "₹") + text
}

/** "1,250.50" -> 125050 paise. Returns null if the text is not a number. */
fun parseMoney(text: String): Long? =
    text.replace(",", "").trim().toBigDecimalOrNull()
        ?.movePointRight(2)?.setScale(0, RoundingMode.HALF_UP)?.toLong()

/** Paise -> plain text for an input box, e.g. "1250.5". */
fun moneyInput(paise: Long?): String =
    if (paise == null || paise == 0L) "" else BigDecimal(paise).movePointLeft(2).stripTrailingZeros().toPlainString()

fun today(): Long = LocalDate.now().toEpochDay()

private val dayMonth = DateTimeFormatter.ofPattern("d MMM", IN)
private val dayMonthYear = DateTimeFormatter.ofPattern("d MMM yyyy", IN)
private val weekday = DateTimeFormatter.ofPattern("EEEE, d MMMM", IN)

fun formatDate(epochDay: Long): String {
    val d = LocalDate.ofEpochDay(epochDay)
    return when (epochDay - today()) {
        0L -> "Today"
        -1L -> "Yesterday"
        1L -> "Tomorrow"
        else -> d.format(if (d.year == LocalDate.now().year) dayMonth else dayMonthYear)
    }
}

fun formatShortDate(epochDay: Long): String = LocalDate.ofEpochDay(epochDay).format(dayMonth)
fun formatLongDate(epochDay: Long): String = LocalDate.ofEpochDay(epochDay).format(weekday)

/** 510 -> "8:30 AM" */
fun formatTime(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    val h12 = if (h % 12 == 0) 12 else h % 12
    return "%d:%02d %s".format(h12, m, if (h < 12) "AM" else "PM")
}

fun formatDateTime(millis: Long): String {
    val dt = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault())
    return formatDate(dt.toLocalDate().toEpochDay()) + ", " + formatTime(dt.hour * 60 + dt.minute)
}

/** Millis for a date + minutes after midnight, in the phone's time zone. */
fun toMillis(epochDay: Long, minutes: Int): Long =
    LocalDate.ofEpochDay(epochDay).atStartOfDay(ZoneId.systemDefault()).plusMinutes(minutes.toLong())
        .toInstant().toEpochMilli()

/**
 * The budget month that contains [day]. With startDay = 4 a month runs from the 4th to the 3rd.
 * Returns first and last day (both included).
 */
fun budgetPeriod(startDay: Int, day: Long = today()): Pair<Long, Long> {
    val d = LocalDate.ofEpochDay(day)
    fun startIn(month: LocalDate) = month.withDayOfMonth(startDay.coerceIn(1, month.lengthOfMonth()))
    var start = startIn(d)
    if (start.isAfter(d)) start = startIn(d.minusMonths(1))
    val next = startIn(start.plusMonths(1).withDayOfMonth(1))
    return start.toEpochDay() to next.toEpochDay() - 1
}

// ---------- Fitness numbers ----------

private fun plain(value: Long, scale: Int): String =
    BigDecimal.valueOf(value, scale).stripTrailingZeros().toPlainString()

private fun parseScaled(text: String, scale: Int): Int? =
    text.replace(",", "").trim().toBigDecimalOrNull()
        ?.movePointRight(scale)?.setScale(0, java.math.RoundingMode.HALF_UP)
        ?.takeIf { it.signum() >= 0 && it < BigDecimal(Int.MAX_VALUE) }?.toInt()

/** 42500 grams -> "42.5 kg" */
fun formatKg(grams: Int): String = plain(grams.toLong(), 3) + " kg"

/** For input boxes: 42500 -> "42.5", and 0 -> "" */
fun kgInput(grams: Int): String = if (grams == 0) "" else plain(grams.toLong(), 3)

/** "42.5" -> 42500 grams. null when it is not a number. */
fun parseKg(text: String): Int? = parseScaled(text, 3)

/** 2500 metres -> "2.5 km" */
fun formatKm(metres: Int): String = plain((metres / 10).toLong(), 2) + " km"
fun kmInput(metres: Int): String = if (metres == 0) "" else plain(metres.toLong(), 3)
fun parseKm(text: String): Int? = parseScaled(text, 3)

/** 75 -> "1 h 15 min" */
fun formatMinutes(minutes: Int): String = when {
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0 -> "${minutes / 60} h"
    else -> "${minutes / 60} h ${minutes % 60} min"
}
