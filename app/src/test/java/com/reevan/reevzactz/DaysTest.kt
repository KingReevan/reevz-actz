package com.reevan.reevzactz

import com.reevan.reevzactz.util.TodayClock
import com.reevan.reevzactz.util.dayAt
import com.reevan.reevzactz.util.durationUntilNextDay
import com.reevan.reevzactz.util.formatDay
import com.reevan.reevzactz.util.formatHour
import com.reevan.reevzactz.util.oldestKeptDay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

class DaysTest {

    private val india = ZoneId.of("Asia/Kolkata")
    private fun at(text: String, zone: ZoneId = india) = ZonedDateTime.of(LocalDateTime.parse(text), zone)
    private val nov28 = LocalDate.of(2026, 11, 28)
    private val nov29 = LocalDate.of(2026, 11, 29)

    @Test
    fun beforeTheStartHour_itIsStillYesterday() {
        assertEquals(nov28, dayAt(at("2026-11-29T00:40"), dayStartHour = 4))
        assertEquals(nov28, dayAt(at("2026-11-29T03:59:59"), dayStartHour = 4))
    }

    @Test
    fun fromTheStartHour_itIsTheNewDay() {
        assertEquals(nov29, dayAt(at("2026-11-29T04:00"), dayStartHour = 4))
        assertEquals(nov29, dayAt(at("2026-11-29T23:59"), dayStartHour = 4))
    }

    @Test
    fun midnightStart_isTheCalendarDay() {
        assertEquals(nov29, dayAt(at("2026-11-29T00:00"), dayStartHour = 0))
        assertEquals(nov28, dayAt(at("2026-11-28T23:59:59"), dayStartHour = 0))
    }

    @Test
    fun nextDay_isAtTheStartHour() {
        assertEquals(Duration.ofHours(1), durationUntilNextDay(at("2026-11-29T03:00"), 4))
        assertEquals(Duration.ofHours(7), durationUntilNextDay(at("2026-11-28T21:00"), 4))
        assertEquals(Duration.ofHours(3), durationUntilNextDay(at("2026-11-28T21:00"), 0))
    }

    @Test
    fun exactlyAtTheStart_theNextDayIsAFullDayAway() {
        assertEquals(Duration.ofDays(1), durationUntilNextDay(at("2026-11-29T04:00"), 4))
    }

    @Test
    fun dstGap_theDayStartsWhenTheGapEnds() {
        // New York, 8 March 2026: 02:00 jumps to 03:00. With a 2 AM start the day begins at 03:00.
        val ny = ZoneId.of("America/New_York")
        assertEquals(Duration.ofHours(1), durationUntilNextDay(at("2026-03-08T01:00", ny), 2))
        assertEquals(LocalDate.of(2026, 3, 8), dayAt(at("2026-03-08T03:00", ny), 2))
    }

    @Test
    fun sevenPastDaysAreKept() {
        assertEquals(LocalDate.of(2026, 11, 21), oldestKeptDay(nov28))
    }

    @Test
    fun formats() {
        assertEquals("Saturday, 28 November", formatDay(nov28, Locale.UK))
        assertEquals("04:00", formatHour(4, is24Hour = true, Locale.UK))
        assertEquals("12:00 am", formatHour(0, is24Hour = false, Locale.UK).lowercase())
    }

    @Test
    fun todayClock_isUnknownUntilItKnowsTheHour_thenFollowsIt() = runBlocking {
        val clock = TodayClock(now = { at("2026-11-29T01:30") })
        assertNull(clock.today.value)
        clock.refresh()
        assertNull(clock.today.value)

        val ticking = launch { clock.tick(4) }
        yield()
        assertEquals(nov28, clock.today.value)
        ticking.cancel()

        val midnight = launch { clock.tick(0) }
        yield()
        assertEquals(nov29, clock.today.value)
        assertEquals(0, clock.dayStartHour)
        midnight.cancel()
    }
}
