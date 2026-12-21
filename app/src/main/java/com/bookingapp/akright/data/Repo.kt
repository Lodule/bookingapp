package com.bookingapp.akright.data

import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.datetime.Instant
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** All reads and writes go through here. Row Level Security in Supabase enforces the rules. */
object Repo {

    private const val BOOKING_COLUMNS =
        "id,customer_id,provider_id,service_id,starts_at,ends_at,status,services(name),providers(shop_name)"

    // ---- Auth -------------------------------------------------------------

    fun userId(): String = supabase.auth.currentUserOrNull()?.id ?: error("Not signed in")

    fun isSignedIn(): Boolean = supabase.auth.currentSessionOrNull() != null

    suspend fun signIn(email: String, password: String) {
        supabase.auth.signInWith(Email) {
            this.email = email
            this.password = password
        }
    }

    /** Returns true when the account is signed in straight away (no email confirmation needed). */
    suspend fun signUp(name: String, email: String, password: String, asProvider: Boolean): Boolean {
        supabase.auth.signUpWith(Email) {
            this.email = email
            this.password = password
            data = buildJsonObject {
                put("full_name", name)
                put("role", if (asProvider) "provider" else "customer")
            }
        }
        return isSignedIn()
    }

    /** Never fails: signing out should always leave the user on the sign-in screen. */
    suspend fun signOut() {
        try {
            supabase.auth.signOut()
        } catch (_: Exception) {
            // The session may already be gone (for example after deleting the account).
        }
    }

    /** Deletes the signed-in user's account and all of their data. This cannot be undone. */
    suspend fun deleteMyAccount() {
        supabase.postgrest.rpc("delete_my_account")
    }

    suspend fun myRole(): String? = supabase.from("users")
        .select { filter { eq("id", userId()) } }
        .decodeList<UserRow>()
        .firstOrNull()
        ?.role

    // ---- Shops (providers) ------------------------------------------------

    suspend fun approvedProviders(search: String): List<Provider> = supabase.from("providers")
        .select {
            filter {
                eq("status", "approved")
                if (search.isNotBlank()) ilike("shop_name", "*${search.trim()}*")
            }
            order("shop_name", Order.ASCENDING)
        }
        .decodeList<Provider>()

    suspend fun myProvider(): Provider? = supabase.from("providers")
        .select { filter { eq("id", userId()) } }
        .decodeList<Provider>()
        .firstOrNull()

    /** Creates the shop on first save, and updates it after that. */
    suspend fun saveProvider(provider: Provider) {
        supabase.from("providers").upsert(provider)
    }

    suspend fun services(providerId: String): List<Service> = supabase.from("services")
        .select {
            filter {
                eq("provider_id", providerId)
                eq("active", true)
            }
        }
        .decodeList<Service>()

    suspend fun addService(service: NewService) {
        supabase.from("services").insert(service)
    }

    /** Soft delete: past bookings still point at the service, so the row is kept. */
    suspend fun deactivateService(serviceId: String) {
        supabase.from("services").update({ set("active", false) }) {
            filter { eq("id", serviceId) }
        }
    }

    suspend fun hours(providerId: String): List<WorkingHour> = supabase.from("working_hours")
        .select { filter { eq("provider_id", providerId) } }
        .decodeList<WorkingHour>()

    suspend fun saveHours(providerId: String, rows: List<NewWorkingHour>) {
        supabase.from("working_hours").delete { filter { eq("provider_id", providerId) } }
        if (rows.isNotEmpty()) supabase.from("working_hours").insert(rows)
    }

    // ---- Admin ------------------------------------------------------------

    suspend fun adminStats(): AdminStats = supabase.postgrest.rpc("admin_stats")
        .decodeSingle<AdminStats>()

    suspend fun providersWithStatus(status: String): List<Provider> = supabase.from("providers")
        .select {
            filter { eq("status", status) }
            order("shop_name", Order.ASCENDING)
        }
        .decodeList<Provider>()

    suspend fun setProviderStatus(providerId: String, status: String) {
        supabase.from("providers").update({ set("status", status) }) {
            filter { eq("id", providerId) }
        }
    }

    // ---- Bookings ---------------------------------------------------------

    /** Taken slots for one shop on one day. Customers can't see other people's bookings directly. */
    suspend fun bookedRanges(providerId: String, from: Instant, to: Instant): List<BookedRange> =
        supabase.postgrest.rpc(
            "booked_ranges",
            buildJsonObject {
                put("p_provider", providerId)
                put("p_from", from.toString())
                put("p_to", to.toString())
            },
        ).decodeList<BookedRange>()

    suspend fun createBooking(providerId: String, serviceId: String, startsAt: Instant, endsAt: Instant) {
        try {
            supabase.from("bookings").insert(
                NewBooking(
                    customer_id = userId(),
                    provider_id = providerId,
                    service_id = serviceId,
                    starts_at = startsAt,
                    ends_at = endsAt,
                ),
            )
        } catch (e: Exception) {
            // The exclusion constraint in the database rejects overlapping bookings.
            if (e.message?.contains("bookings_no_overlap") == true) {
                throw IllegalStateException("That time was just taken. Please pick another slot.")
            }
            throw e
        }
    }

    suspend fun myBookings(): List<BookingRow> = supabase.from("bookings")
        .select(Columns.raw(BOOKING_COLUMNS)) {
            filter { eq("customer_id", userId()) }
            order("starts_at", Order.DESCENDING)
        }
        .decodeList<BookingRow>()

    suspend fun providerBookings(from: Instant, to: Instant): List<BookingRow> = supabase.from("bookings")
        .select(Columns.raw(BOOKING_COLUMNS)) {
            filter {
                eq("provider_id", userId())
                gte("starts_at", from.toString())
                lt("starts_at", to.toString())
            }
            order("starts_at", Order.ASCENDING)
        }
        .decodeList<BookingRow>()

    /** Customers may only set "cancelled". Providers set confirmed, completed, or no_show. */
    suspend fun setBookingStatus(bookingId: String, status: String) {
        supabase.from("bookings").update({ set("status", status) }) {
            filter { eq("id", bookingId) }
        }
    }

    // ---- Reviews ----------------------------------------------------------

    suspend fun reviewedBookingIds(): Set<String> = supabase.from("reviews")
        .select { filter { eq("customer_id", userId()) } }
        .decodeList<BookingIdRef>()
        .map { it.booking_id }
        .toSet()

    suspend fun addReview(review: NewReview) {
        supabase.from("reviews").insert(review)
    }

    /** Latest reviews for one shop, visible to everyone. */
    suspend fun reviewsFor(providerId: String): List<Review> = supabase.from("reviews")
        .select {
            filter { eq("provider_id", providerId) }
            order("created_at", Order.DESCENDING)
            limit(20)
        }
        .decodeList<Review>()

    /** Reports one review. A user can report a review once. */
    suspend fun reportReview(reviewId: String, reason: String?) {
        supabase.from("review_reports").insert(NewReport(reviewId, userId(), reason))
    }

    // ---- Moderation (admins) ----------------------------------------------

    suspend fun reportsForAdmin(): List<ReportRow> = supabase.from("review_reports")
        .select(Columns.raw("id,reason,created_at,reviews(id,rating,comment)")) {
            order("created_at", Order.DESCENDING)
        }
        .decodeList<ReportRow>()

    /** Removes the review. Its reports are removed with it. */
    suspend fun deleteReview(reviewId: String) {
        supabase.from("reviews").delete { filter { eq("id", reviewId) } }
    }

    /** Keeps the review and removes the report. */
    suspend fun dismissReport(reportId: String) {
        supabase.from("review_reports").delete { filter { eq("id", reportId) } }
    }
}
