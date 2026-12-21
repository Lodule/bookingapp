package com.bookingapp.akright

import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaInstant
import kotlinx.datetime.toJavaLocalDate

private val kampala: ZoneId = ZoneId.of("Africa/Kampala")
private val dateTimeFormat = DateTimeFormatter.ofPattern("EEE d MMM, HH:mm", Locale.ENGLISH)
private val timeFormat = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
private val dayFormat = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)

fun fmtDateTime(instant: Instant): String = dateTimeFormat.format(instant.toJavaInstant().atZone(kampala))

fun fmtTime(instant: Instant): String = timeFormat.format(instant.toJavaInstant().atZone(kampala))

fun fmtDay(day: LocalDate): String = dayFormat.format(day.toJavaLocalDate())

fun ugx(amount: Int): String = "UGX " + String.format(Locale.ENGLISH, "%,d", amount)

val statusLabels = mapOf(
    "pending" to "Waiting for confirmation",
    "confirmed" to "Confirmed",
    "completed" to "Completed",
    "cancelled" to "Cancelled",
    "no_show" to "No-show",
)

fun friendlyError(e: Exception): String = e.message?.takeIf { it.isNotBlank() } ?: "Something went wrong. Try again."
