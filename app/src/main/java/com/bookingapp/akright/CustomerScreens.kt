package com.bookingapp.akright

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.bookingapp.akright.data.BookingRow
import com.bookingapp.akright.data.KAMPALA
import com.bookingapp.akright.data.NewReview
import com.bookingapp.akright.data.Provider
import com.bookingapp.akright.data.Repo
import com.bookingapp.akright.data.Service
import com.bookingapp.akright.data.WorkingHour
import com.bookingapp.akright.data.slotStarts
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.Instant
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn
import kotlin.time.Duration.Companion.minutes

@Composable
fun CustomerHome(onSignOut: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    var openShop by remember { mutableStateOf<Provider?>(null) }
    var bookingsVersion by remember { mutableIntStateOf(0) }

    Scaffold(
        bottomBar = {
            if (openShop == null) {
                NavigationBar {
                    NavigationBarItem(
                        selected = tab == 0,
                        onClick = { tab = 0 },
                        icon = {},
                        label = { Text("Shops") },
                    )
                    NavigationBarItem(
                        selected = tab == 1,
                        onClick = { tab = 1 },
                        icon = {},
                        label = { Text("My bookings") },
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            val shop = openShop
            when {
                shop != null -> ShopDetail(
                    shop = shop,
                    onBack = { openShop = null },
                    onBooked = {
                        openShop = null
                        tab = 1
                        bookingsVersion++
                    },
                )
                tab == 0 -> ShopList(onOpen = { openShop = it }, onSignOut = onSignOut)
                else -> MyBookings(refreshKey = bookingsVersion, onSignOut = onSignOut)
            }
        }
    }
}

@Composable
fun ShopList(onOpen: (Provider) -> Unit, onSignOut: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var shops by remember { mutableStateOf<List<Provider>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(query) {
        loading = true
        try {
            shops = Repo.approvedProviders(query)
            error = null
        } catch (e: Exception) {
            error = friendlyError(e)
        } finally {
            loading = false
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Akright City", style = MaterialTheme.typography.titleLarge)
            AccountButtons(onSignOut)
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Search salons and barbers") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))

        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (loading) CircularProgressIndicator()
        if (!loading && shops.isEmpty() && error == null) {
            Text("No shops match yet. New shops are added as they are approved.")
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(shops, key = { it.id }) { shop ->
                Card(onClick = { onOpen(shop) }, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(shop.shop_name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            listOfNotNull(shop.category.replaceFirstChar { it.uppercase() }, shop.landmark, shop.area)
                                .joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShopDetail(shop: Provider, onBack: () -> Unit, onBooked: () -> Unit) {
    val scope = rememberCoroutineScope()
    val today = remember { Clock.System.todayIn(KAMPALA) }
    val days = remember { (0..6).map { today.plus(it, DateTimeUnit.DAY) } }

    var services by remember { mutableStateOf<List<Service>>(emptyList()) }
    var hours by remember { mutableStateOf<List<WorkingHour>>(emptyList()) }
    var chosenService by remember { mutableStateOf<Service?>(null) }
    var day by remember { mutableStateOf(days.first()) }
    var slots by remember { mutableStateOf<List<Instant>>(emptyList()) }
    var pickedSlot by remember { mutableStateOf<Instant?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(shop.id) {
        try {
            services = Repo.services(shop.id)
            hours = Repo.hours(shop.id)
            chosenService = services.firstOrNull()
        } catch (e: Exception) {
            message = friendlyError(e)
        }
    }

    LaunchedEffect(day, chosenService, hours) {
        val service = chosenService ?: return@LaunchedEffect
        pickedSlot = null
        try {
            val dayStart = day.atStartOfDayIn(KAMPALA)
            val dayEnd = day.plus(1, DateTimeUnit.DAY).atStartOfDayIn(KAMPALA)
            val booked = Repo.bookedRanges(shop.id, dayStart, dayEnd)
            slots = slotStarts(day, hours, service.duration_minutes, booked, Clock.System.now())
        } catch (e: Exception) {
            message = friendlyError(e)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = onBack) { Text("Back to shops") }
        Text(shop.shop_name, style = MaterialTheme.typography.headlineSmall)
        Text(listOfNotNull(shop.landmark, shop.area).joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
        shop.description?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        Text("Phone: ${shop.phone}", style = MaterialTheme.typography.bodySmall)

        Text("1. Choose a service", style = MaterialTheme.typography.titleSmall)
        if (services.isEmpty()) Text("This shop has not added services yet.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            services.forEach { service ->
                FilterChip(
                    selected = chosenService?.id == service.id,
                    onClick = { chosenService = service },
                    label = { Text("${service.name} · ${ugx(service.price_ugx)} · ${service.duration_minutes} min") },
                )
            }
        }

        Text("2. Choose a day", style = MaterialTheme.typography.titleSmall)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            days.forEach { d ->
                FilterChip(
                    selected = d == day,
                    onClick = { day = d },
                    label = { Text(fmtDay(d)) },
                )
            }
        }

        Text("3. Choose a time", style = MaterialTheme.typography.titleSmall)
        if (chosenService != null && slots.isEmpty()) {
            Text("No free times on this day. Try another day.")
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            slots.forEach { slot ->
                FilterChip(
                    selected = pickedSlot == slot,
                    onClick = { pickedSlot = slot },
                    label = { Text(fmtTime(slot)) },
                )
            }
        }

        message?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        val service = chosenService
        val slot = pickedSlot
        Button(
            enabled = !busy && service != null && slot != null,
            onClick = {
                if (service == null || slot == null) return@Button
                scope.launch {
                    busy = true
                    message = null
                    try {
                        Repo.createBooking(
                            providerId = shop.id,
                            serviceId = service.id,
                            startsAt = slot,
                            endsAt = slot + service.duration_minutes.minutes,
                        )
                        onBooked()
                    } catch (e: Exception) {
                        message = friendlyError(e)
                    } finally {
                        busy = false
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                if (service != null && slot != null) "Request ${fmtDateTime(slot)} for ${service.name}"
                else "Pick a service and a time",
            )
        }
        Text(
            "The shop confirms your request. Pay the shop when you visit.",
            style = MaterialTheme.typography.bodySmall,
        )

        ReviewsSection(providerId = shop.id)
    }
}

@Composable
fun ReviewsSection(providerId: String) {
    val scope = rememberCoroutineScope()
    var reviews by remember { mutableStateOf<List<com.bookingapp.akright.data.Review>>(emptyList()) }
    var reportedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var message by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(providerId, reloadKey) {
        try {
            reviews = Repo.reviewsFor(providerId)
        } catch (e: Exception) {
            message = friendlyError(e)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Reviews", style = MaterialTheme.typography.titleSmall)
        if (reviews.isEmpty()) Text("No reviews yet. Reviews appear after a completed visit.")
        reviews.forEach { review ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${review.rating} ★", style = MaterialTheme.typography.titleSmall)
                    review.comment?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    if (review.id in reportedIds) {
                        Text("Reported. Thank you.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        TextButton(onClick = {
                            scope.launch {
                                try {
                                    Repo.reportReview(review.id, reason = null)
                                    reportedIds = reportedIds + review.id
                                    message = "Thanks. We will review it."
                                } catch (e: Exception) {
                                    // A review can only be reported once per user.
                                    message = if (e.message?.contains("duplicate") == true) "You already reported this review." else friendlyError(e)
                                }
                            }
                        }) { Text("Report review") }
                    }
                }
            }
        }
        message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
fun MyBookings(refreshKey: Int, onSignOut: () -> Unit) {
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf<List<BookingRow>>(emptyList()) }
    var reviewed by remember { mutableStateOf<Set<String>>(emptySet()) }
    var loading by remember { mutableStateOf(true) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var reviewing by remember { mutableStateOf<BookingRow?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(refreshKey, reloadKey) {
        loading = true
        try {
            rows = Repo.myBookings()
            reviewed = Repo.reviewedBookingIds()
            error = null
        } catch (e: Exception) {
            error = friendlyError(e)
        } finally {
            loading = false
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("My bookings", style = MaterialTheme.typography.titleLarge)
            AccountButtons(onSignOut)
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (loading) CircularProgressIndicator()
        if (!loading && rows.isEmpty()) Text("No bookings yet. Find a shop to book your first visit.")

        val now = Clock.System.now()
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(rows, key = { it.id }) { booking ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(booking.providers?.shop_name ?: "Shop", style = MaterialTheme.typography.titleMedium)
                        Text(booking.services?.name ?: "Service", style = MaterialTheme.typography.bodyMedium)
                        Text(fmtDateTime(booking.starts_at), style = MaterialTheme.typography.bodyMedium)
                        Text(statusLabels[booking.status] ?: booking.status, style = MaterialTheme.typography.bodySmall)

                        val cancellable = (booking.status == "pending" || booking.status == "confirmed") && booking.starts_at > now
                        if (cancellable) {
                            OutlinedButton(onClick = {
                                scope.launch {
                                    try {
                                        Repo.setBookingStatus(booking.id, "cancelled")
                                        reloadKey++
                                    } catch (e: Exception) {
                                        error = friendlyError(e)
                                    }
                                }
                            }) { Text("Cancel booking") }
                        }
                        if (booking.status == "completed" && booking.id !in reviewed) {
                            OutlinedButton(onClick = { reviewing = booking }) { Text("Leave a review") }
                        }
                    }
                }
            }
        }
    }

    reviewing?.let { booking ->
        ReviewDialog(
            booking = booking,
            onDismiss = { reviewing = null },
            onSaved = {
                reviewing = null
                reloadKey++
            },
        )
    }
}

@Composable
fun ReviewDialog(booking: BookingRow, onDismiss: () -> Unit, onSaved: () -> Unit) {
    val scope = rememberCoroutineScope()
    var rating by remember { mutableIntStateOf(5) }
    var comment by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rate your visit") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..5).forEach { n ->
                        FilterChip(selected = rating == n, onClick = { rating = n }, label = { Text("$n ★") })
                    }
                }
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    label = { Text("Comment (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(enabled = !busy, onClick = {
                scope.launch {
                    busy = true
                    try {
                        Repo.addReview(
                            NewReview(
                                booking_id = booking.id,
                                customer_id = Repo.userId(),
                                provider_id = booking.provider_id,
                                rating = rating,
                                comment = comment.trim().ifBlank { null },
                            ),
                        )
                        onSaved()
                    } catch (e: Exception) {
                        error = friendlyError(e)
                    } finally {
                        busy = false
                    }
                }
            }) { Text("Submit") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
