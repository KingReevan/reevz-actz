package com.reevan.reevzactz.util

import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** A new day starts at 4 AM unless changed in Settings. */
const val DEFAULT_DAY_START_HOUR = 4

/** The hours Settings offers for "New day starts at": midnight to 6 AM. */
val DAY_START_HOURS: IntRange = 0..6

/** How many past days are kept (Settings > Past 7 days). Anything older is deleted. */
const val DAYS_KEPT = 7

/**
 * Which day it is at [now] when each day begins at [dayStartHour]:00 rather than midnight.
 * With the default 4 AM, 1:30 AM on the 29th is still the 28th.
 */
fun dayAt(now: ZonedDateTime, dayStartHour: Int): LocalDate {
    val date = now.toLocalDate()
    return if (now.toLocalTime() < LocalTime.of(dayStartHour, 0)) date.minusDays(1) else date
}

/**
 * Time from [now] until the next day begins at [dayStartHour]:00.
 *
 * `atZone` resolves a start time skipped by a DST change to the moment after the gap. Always
 * positive: exactly at the start of a day, the answer is the full day ahead.
 */
fun durationUntilNextDay(now: ZonedDateTime, dayStartHour: Int): Duration {
    val nextStart = dayAt(now, dayStartHour).plusDays(1).atTime(dayStartHour, 0).atZone(now.zone)
    return Duration.between(now, nextStart).coerceAtLeast(Duration.ofSeconds(1))
}

/** The oldest day still kept when it is [today]: everything before it is deleted. */
fun oldestKeptDay(today: LocalDate): LocalDate = today.minusDays(DAYS_KEPT.toLong())

/** A header or history date, e.g. "Saturday, 28 November". */
fun formatDay(date: LocalDate, locale: Locale = Locale.getDefault()): String =
    date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", locale))

/** A day-start hour as the phone shows times: "4:00 am" or "04:00". */
fun formatHour(hour: Int, is24Hour: Boolean, locale: Locale = Locale.getDefault()): String =
    LocalTime.of(hour, 0).format(DateTimeFormatter.ofPattern(if (is24Hour) "HH:mm" else "h:mm a", locale))
