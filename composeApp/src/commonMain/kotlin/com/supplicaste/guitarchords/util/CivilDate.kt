package com.supplicaste.guitarchords.util

/** Fecha civil simple, sin dependencias externas. */
data class CivilDate(val year: Int, val month: Int, val day: Int) {
    val monthKey: String get() = "$year-${two(month)}"
    val dayKey: String get() = "$year-${two(month)}-${two(day)}"
}

fun two(n: Int): String = if (n < 10) "0$n" else n.toString()

private fun floorDiv(a: Long, b: Long): Long {
    var q = a / b
    if (a % b != 0L && ((a < 0) != (b < 0))) q -= 1
    return q
}

fun epochDayFromMillis(millis: Long, offsetMinutes: Int): Long =
    floorDiv(millis + offsetMinutes * 60_000L, 86_400_000L)

fun civilFromEpochDay(epochDay: Long): CivilDate {
    val z = epochDay + 719_468
    val era = floorDiv(z, 146_097)
    val doe = z - era * 146_097
    val yoe = (doe - doe / 1_460 + doe / 36_524 - doe / 146_096) / 365
    val y = yoe + era * 400
    val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
    val mp = (5 * doy + 2) / 153
    val d = doy - (153 * mp + 2) / 5 + 1
    val m = mp + if (mp < 10) 3 else -9
    val year = if (m <= 2) y + 1 else y
    return CivilDate(year.toInt(), m.toInt(), d.toInt())
}

fun civilFromMillis(millis: Long, offsetMinutes: Int): CivilDate =
    civilFromEpochDay(epochDayFromMillis(millis, offsetMinutes))

fun monthKeyFromMillis(millis: Long, offsetMinutes: Int): String =
    civilFromMillis(millis, offsetMinutes).monthKey

fun isLeapYear(year: Int): Boolean =
    (year % 4 == 0 && year % 100 != 0) || year % 400 == 0

fun daysInMonth(year: Int, month: Int): Int = when (month) {
    1, 3, 5, 7, 8, 10, 12 -> 31
    4, 6, 9, 11 -> 30
    2 -> if (isLeapYear(year)) 29 else 28
    else -> 30
}

/** 0 = lunes ... 6 = domingo. */
fun weekdayIndex(epochDay: Long): Int {
    val raw = (epochDay + 3) % 7
    return (((raw % 7) + 7) % 7).toInt()
}

val MONTH_NAMES_ES = listOf(
    "enero", "febrero", "marzo", "abril", "mayo", "junio",
    "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre",
)

val WEEKDAY_NAMES_ES = listOf(
    "lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo",
)

fun monthLabel(monthKey: String): String {
    val parts = monthKey.split("-")
    if (parts.size != 2) return monthKey
    val year = parts[0].toIntOrNull() ?: return monthKey
    val month = parts[1].toIntOrNull() ?: return monthKey
    if (month !in 1..12) return monthKey
    val name = MONTH_NAMES_ES[month - 1]
    return "$name de $year"
}

fun shortMonthLabel(monthKey: String): String {
    val parts = monthKey.split("-")
    val month = parts.getOrNull(1)?.toIntOrNull() ?: return monthKey
    if (month !in 1..12) return monthKey
    val name = MONTH_NAMES_ES[month - 1]
    return name.replaceFirstChar { it.uppercase() }
}

fun shiftMonth(monthKey: String, delta: Int): String {
    val parts = monthKey.split("-")
    val year = parts.getOrNull(0)?.toIntOrNull() ?: return monthKey
    val month = parts.getOrNull(1)?.toIntOrNull() ?: return monthKey
    var m = month + delta
    var y = year
    while (m < 1) { m += 12; y -= 1 }
    while (m > 12) { m -= 12; y += 1 }
    return "$y-${two(m)}"
}

fun formatLongDate(date: CivilDate): String =
    "${date.day} de ${MONTH_NAMES_ES[date.month - 1]} de ${date.year}"

/** "1 canción" / "3 canciones". */
fun plural(count: Int, singular: String, many: String): String =
    "$count " + if (count == 1) singular else many
