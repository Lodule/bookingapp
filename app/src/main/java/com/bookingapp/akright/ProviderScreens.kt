package com.bookingapp.akright

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import com.bookingapp.akright.data.NewService
import com.bookingapp.akright.data.NewWorkingHour
import com.bookingapp.akright.data.Provider
import com.bookingapp.akright.data.Repo
import com.bookingapp.akright.data.Service
import com.bookingapp.akright.data.WorkingHour
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn
import kotlinx.datetime.LocalTime

@Composable
fun ProviderHome(onSignOut: () -> Unit) {
    var provider by remember { mutableStateOf<Provider?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }
    LaunchedEffect(reloadKey) {
        try {
            provider = Repo.myProvider()
            error = null
        } catch (e: Exception) {
            error = friendlyError(e)
        } finally {
            loaded = true
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Shop dashboard", style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = onSignOut) { Text("Sign out") }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        val current = provider
        when {
            !loaded -> CircularProgressIndicator()
            current == null -> {
                Text("Tell us about your shop. An admin approves it before customers can see it.")
                ShopProfileForm(initial = null, onSaved = { reloadKey++ })
            }
            current.status == "pending" -> {
                Text("${current.shop_name} is waiting for approval.", style = MaterialTheme.typography.titleMedium)
                Text("We check every shop by phone and in person. You will get a message when it is live.")
                OutlinedButton(onClick = { reloadKey++ }) { Text("Check again") }
                // Sign-out is still available from the header above.
            }
            current.status == "rejected" -> {
                Text("This shop was not approved. Contact us to find out why.")
            }
            else -> ApprovedProvider(provider = current)
        }
    }
}

@Composable
private fun ApprovedProvider(provider: Provider) {
    var tab by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Today") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Shop and services") })
        }
        Spacer(Modifier.height(12.dp))
        if (tab == 0) TodayBookings() else ShopSettings(provider)
    }
}

@Composable
fun ShopProfileForm(initial: Provider?, onSaved: () -> Unit) {
    val scope = rememberCoroutineScope()
    var shopName by remember { mutableStateOf(initial?.shop_name ?: "") }
    var phone by remember { mutableStateOf(initial?.phone ?: "") }
    var landmark by remember { mutableStateOf(initial?.landmark ?: "") }
    var description by remember { mutableStateOf(initial?.description ?: "") }
    var category by remember { mutableStateOf(initial?.category ?: "salon") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var saved by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(shopName, { shopName = it }, label = { Text("Shop name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(phone, { phone = it }, label = { Text("Phone or WhatsApp") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(landmark, { landmark = it }, label = { Text("Street or landmark in Akright City") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(description, { description = it }, label = { Text("About the shop") }, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("salon" to "Salon", "barber" to "Barber").forEach { (value, label) ->
                FilterChip(selected = category == value, onClick = { category = value }, label = { Text(label) })
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (saved) Text("Saved.")
        Button(
            enabled = !busy && shopName.isNotBlank() && phone.isNotBlank(),
            onClick = {
                scope.launch {
                    busy = true
                    error = null
                    saved = false
                    try {
                        Repo.saveProvider(
                            Provider(
                                id = Repo.userId(),
                                shop_name = shopName.trim(),
                                phone = phone.trim(),
                                landmark = landmark.trim().ifBlank { null },
                                description = description.trim().ifBlank { null },
                                category = category,
                                // Keep the current status. Only admins can change it.
                                status = initial?.status ?: "pending",
                            ),
                        )
                        saved = true
                        onSaved()
                    } catch (e: Exception) {
                        error = friendlyError(e)
                    } finally {
                        busy = false
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (initial == null) "Send for approval" else "Save shop details") }
    }
}

@Composable
private fun TodayBookings() {
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf<List<BookingRow>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(reloadKey) {
        loading = true
        try {
            val today = Clock.System.todayIn(KAMPALA)
            val start = today.atStartOfDayIn(KAMPALA)
            val end = today.plus(1, DateTimeUnit.DAY).atStartOfDayIn(KAMPALA)
            rows = Repo.providerBookings(start, end)
            error = null
        } catch (e: Exception) {
            error = friendlyError(e)
        } finally {
            loading = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (loading) CircularProgressIndicator()
        if (!loading && rows.isEmpty()) Text("No bookings for today.")

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(rows, key = { it.id }) { booking ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(fmtTime(booking.starts_at) + " · " + (booking.services?.name ?: "Service"), style = MaterialTheme.typography.titleMedium)
                        Text(statusLabels[booking.status] ?: booking.status, style = MaterialTheme.typography.bodySmall)

                        fun act(status: String) {
                            scope.launch {
                                try {
                                    Repo.setBookingStatus(booking.id, status)
                                    reloadKey++
                                } catch (e: Exception) {
                                    error = friendlyError(e)
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            when (booking.status) {
                                "pending" -> {
                                    Button(onClick = { act("confirmed") }) { Text("Confirm") }
                                    OutlinedButton(onClick = { act("cancelled") }) { Text("Decline") }
                                }
                                "confirmed" -> {
                                    Button(onClick = { act("completed") }) { Text("Completed") }
                                    OutlinedButton(onClick = { act("no_show") }) { Text("No-show") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShopSettings(provider: Provider) {
    var reloadKey by remember { mutableIntStateOf(0) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text("Shop details", style = MaterialTheme.typography.titleMedium)
        ShopProfileForm(initial = provider, onSaved = { reloadKey++ })
        ServicesEditor(providerId = provider.id)
        HoursEditor(providerId = provider.id)
    }
}

@Composable
private fun ServicesEditor(providerId: String) {
    val scope = rememberCoroutineScope()
    var services by remember { mutableStateOf<List<Service>>(emptyList()) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var name by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var minutes by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(reloadKey) {
        try {
            services = Repo.services(providerId)
        } catch (e: Exception) {
            error = friendlyError(e)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Services and prices", style = MaterialTheme.typography.titleMedium)
        services.forEach { service ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${service.name} · ${ugx(service.price_ugx)} · ${service.duration_minutes} min",
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = {
                    scope.launch {
                        try {
                            Repo.deactivateService(service.id)
                            reloadKey++
                        } catch (e: Exception) {
                            error = friendlyError(e)
                        }
                    }
                }) { Text("Remove") }
            }
        }
        OutlinedTextField(name, { name = it }, label = { Text("Service, e.g. Men's haircut") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(price, { price = it }, label = { Text("Price (UGX)") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(minutes, { minutes = it }, label = { Text("Minutes") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            enabled = name.isNotBlank() && price.toIntOrNull() != null && minutes.toIntOrNull() in 5..480,
            onClick = {
                scope.launch {
                    try {
                        Repo.addService(
                            NewService(
                                provider_id = providerId,
                                name = name.trim(),
                                price_ugx = price.toInt(),
                                duration_minutes = minutes.toInt(),
                            ),
                        )
                        name = ""
                        price = ""
                        minutes = ""
                        error = null
                        reloadKey++
                    } catch (e: Exception) {
                        error = friendlyError(e)
                    }
                }
            },
        ) { Text("Add service") }
    }
}

private data class HourDraft(val weekday: Int, val label: String, val open: Boolean, val opens: String, val closes: String)

// Monday first. Weekday numbers match the database: Sunday = 0.
private val weekOrder = listOf(1 to "Mon", 2 to "Tue", 3 to "Wed", 4 to "Thu", 5 to "Fri", 6 to "Sat", 0 to "Sun")

@Composable
private fun HoursEditor(providerId: String) {
    val scope = rememberCoroutineScope()
    var drafts by remember { mutableStateOf<List<HourDraft>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(providerId) {
        try {
            val existing: List<WorkingHour> = Repo.hours(providerId)
            drafts = weekOrder.map { (day, label) ->
                val row = existing.firstOrNull { it.weekday == day }
                HourDraft(
                    weekday = day,
                    label = label,
                    open = row != null || day != 0,
                    opens = row?.opens_at?.take(5) ?: "09:00",
                    closes = row?.closes_at?.take(5) ?: "18:00",
                )
            }
        } catch (e: Exception) {
            message = friendlyError(e)
        } finally {
            loaded = true
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Opening hours", style = MaterialTheme.typography.titleMedium)
        if (!loaded) CircularProgressIndicator()
        drafts.forEachIndexed { index, draft ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(draft.label, modifier = Modifier.weight(0.6f))
                Switch(
                    checked = draft.open,
                    onCheckedChange = { drafts = drafts.toMutableList().also { list -> list[index] = draft.copy(open = it) } },
                )
                if (draft.open) {
                    OutlinedTextField(
                        draft.opens,
                        { v -> drafts = drafts.toMutableList().also { list -> list[index] = draft.copy(opens = v) } },
                        label = { Text("Opens") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        draft.closes,
                        { v -> drafts = drafts.toMutableList().also { list -> list[index] = draft.copy(closes = v) } },
                        label = { Text("Closes") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            enabled = loaded,
            onClick = {
                scope.launch {
                    try {
                        val rows = drafts.filter { it.open }.map { d ->
                            // Validate each time. Throws if the text is not HH:mm.
                            val opens = LocalTime.parse(d.opens.trim().let { if (it.length == 5) "$it:00" else it })
                            val closes = LocalTime.parse(d.closes.trim().let { if (it.length == 5) "$it:00" else it })
                            require(closes > opens) { "${d.label}: closing time must be after opening time" }
                            NewWorkingHour(providerId, d.weekday, opens.toString(), closes.toString())
                        }
                        Repo.saveHours(providerId, rows)
                        message = "Hours saved."
                    } catch (e: Exception) {
                        message = if (e is IllegalArgumentException || e is IllegalStateException) e.message else "Check the times use HH:mm, e.g. 09:00"
                    }
                }
            },
        ) { Text("Save hours") }
    }
}
