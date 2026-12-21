package com.bookingapp.akright.data

import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.toInstant
import kotlin.time.Duration.Companion.minutes

val KAMPALA: TimeZone = TimeZone.of("Africa/Kampala")

/**
 * Free start times for one day. Slots step every 30 minutes inside the opening hours,
 * skip anything that overlaps a booking, and skip times that have already passed.
 */
fun slotStarts(
    day: LocalDate,
    hours: List<WorkingHour>,
    durationMinutes: Int,
    booked: List<BookedRange>,
    now: Instant,
): List<Instant> {
    val weekday = day.dayOfWeek.isoDayNumber % 7 // Sunday = 0, matching the database
    val todayHours = hours.firstOrNull { it.weekday == weekday } ?: return emptyList()

    val open = day.atTime(LocalTime.parse(todayHours.opens_at)).toInstant(KAMPALA)
    val close = day.atTime(LocalTime.parse(todayHours.closes_at)).toInstant(KAMPALA)
    val length = durationMinutes.minutes

    val result = mutableListOf<Instant>()
    var start = open
    while (start + length <= close) {
        val end = start + length
        val clashes = booked.any { start < it.ends_at && end > it.starts_at }
        if (!clashes && start > now) result += start
        start += 30.minutes
    }
    return result
}
