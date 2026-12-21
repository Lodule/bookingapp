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
data class NewReview(
    val booking_id: String,
    val customer_id: String,
    val provider_id: String,
    val rating: Int,
    val comment: String? = null,
)
