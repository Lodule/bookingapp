package com.bookingapp.akright.data

import kotlinx.datetime.Instant
import kotlinx.serialization.Serializable

// Models match the tables in supabase/schema.sql. Field names stay snake_case
// so they map straight onto the database columns.

@Serializable
data class UserRow(val id: String, val role: String = "customer", val full_name: String? = null)

@Serializable
data class Provider(
    val id: String,
    val shop_name: String,
    val phone: String,
    val area: String = "Akright City",
    val landmark: String? = null,
    val description: String? = null,
    val category: String = "salon",
    val status: String = "pending",
)

@Serializable
data class Service(
    val id: String,
    val provider_id: String,
    val name: String,
    val price_ugx: Int,
    val duration_minutes: Int,
    val active: Boolean = true,
)

@Serializable
data class NewService(
    val provider_id: String,
    val name: String,
    val price_ugx: Int,
    val duration_minutes: Int,
)

@Serializable
data class WorkingHour(val weekday: Int, val opens_at: String, val closes_at: String)

@Serializable
data class NewWorkingHour(
    val provider_id: String,
    val weekday: Int,
    val opens_at: String,
    val closes_at: String,
)

/** Only the times of a booked slot. Returned by the booked_ranges database function. */
@Serializable
data class BookedRange(val starts_at: Instant, val ends_at: Instant)

@Serializable
data class NamedRef(val name: String? = null, val shop_name: String? = null)

@Serializable
data class BookingRow(
    val id: String,
    val customer_id: String,
    val provider_id: String,
    val service_id: String,
    val starts_at: Instant,
    val ends_at: Instant,
    val status: String,
    val services: NamedRef? = null,
    val providers: NamedRef? = null,
)

@Serializable
data class NewBooking(
    val customer_id: String,
    val provider_id: String,
    val service_id: String,
    val starts_at: Instant,
    val ends_at: Instant,
)

@Serializable
data class BookingIdRef(val booking_id: String)

@Serializable
data class Review(
    val id: String,
    val rating: Int,
    val comment: String? = null,
    val created_at: Instant? = null,
)

@Serializable
data class ReviewRef(val id: String, val rating: Int, val comment: String? = null)

@Serializable
data class ReportRow(
    val id: String,
    val reason: String? = null,
    val created_at: Instant? = null,
    val reviews: ReviewRef? = null,
)

@Serializable
data class NewReport(val review_id: String, val reporter_id: String, val reason: String? = null)

@Serializable
data class DayCount(val day: String, val count: Int)

/** Returned by the admin_stats database function. Admins only. */
@Serializable
data class AdminStats(
    val customers: Int = 0,
    val providers_pending: Int = 0,
    val providers_approved: Int = 0,
    val bookings_total: Int = 0,
    val bookings_by_status: Map<String, Int> = emptyMap(),
    val bookings_last_7_days: List<DayCount> = emptyList(),
    val reviews: Int = 0,
    val avg_rating: Double? = null,
)

@Serializable
data class NewReview(
    val booking_id: String,
    val customer_id: String,
    val provider_id: String,
    val rating: Int,
    val comment: String? = null,
)
