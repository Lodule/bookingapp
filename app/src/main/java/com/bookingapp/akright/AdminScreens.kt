package com.bookingapp.akright

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.bookingapp.akright.data.AdminStats
import com.bookingapp.akright.data.Provider
import com.bookingapp.akright.data.ReportRow
import com.bookingapp.akright.data.Repo
import kotlinx.coroutines.launch

@Composable
fun AdminHome(onSignOut: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Admin", style = MaterialTheme.typography.titleLarge)
            AccountButtons(onSignOut)
        }
        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Analytics") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Shops") })
            Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Reports") })
        }
        Spacer(Modifier.height(12.dp))
        when (tab) {
            0 -> AnalyticsPanel()
            1 -> ShopApprovals()
            else -> ReportsPanel()
        }
    }
}

@Composable
private fun ReportsPanel() {
    val scope = rememberCoroutineScope()
    var reports by remember { mutableStateOf<List<ReportRow>>(emptyList()) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(reloadKey) {
        try {
            reports = Repo.reportsForAdmin()
            error = null
        } catch (e: Exception) {
            error = friendlyError(e)
        }
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        error?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
        item { Text("Reported reviews (${reports.size})", style = MaterialTheme.typography.titleSmall) }
        if (reports.isEmpty()) item { Text("No reports. Nice work.") }
        items(reports, key = { it.id }) { report ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val review = report.reviews
                    if (review == null) {
                        Text("This review was already removed.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text("${review.rating} ★", style = MaterialTheme.typography.titleSmall)
                        Text(review.comment ?: "(no comment)", style = MaterialTheme.typography.bodyMedium)
                    }
                    report.reason?.let { Text("Reason: $it", style = MaterialTheme.typography.bodySmall) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (review != null) {
                            Button(onClick = {
                                scope.launch {
                                    try {
                                        Repo.deleteReview(review.id)
                                        reloadKey++
                                    } catch (e: Exception) {
                                        error = friendlyError(e)
                                    }
                                }
                            }) { Text("Remove review") }
                        }
                        OutlinedButton(onClick = {
                            scope.launch {
                                try {
                                    Repo.dismissReport(report.id)
                                    reloadKey++
                                } catch (e: Exception) {
                                    error = friendlyError(e)
                                }
                            }
                        }) { Text("Keep review") }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnalyticsPanel() {
    var stats by remember { mutableStateOf<AdminStats?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(reloadKey) {
        try {
            stats = Repo.adminStats()
            error = null
        } catch (e: Exception) {
            error = friendlyError(e)
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedButton(onClick = { reloadKey++ }) { Text("Refresh") }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        val s = stats
        if (s == null) {
            if (error == null) CircularProgressIndicator()
        } else {
            AnalyticsContent(s)
        }
    }
}

@Composable
private fun AnalyticsContent(s: AdminStats) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val total = s.bookings_total
        fun pct(count: Int?): String = if (total == 0 || count == null) "-" else "${count * 100 / total}%"
        val completed = s.bookings_by_status["completed"]
        val cancelled = s.bookings_by_status["cancelled"]
        val noShow = s.bookings_by_status["no_show"]

        StatCard("Customers signed up", s.customers.toString())
        StatCard(
            "Shops",
            "${s.providers_approved} live · ${s.providers_pending} waiting for approval",
        )
        StatCard(
            "Bookings",
            "$total total · ${s.bookings_by_status["pending"] ?: 0} pending · ${s.bookings_by_status["confirmed"] ?: 0} confirmed",
        )
        StatCard(
            "Outcomes",
            "Completed ${pct(completed)} · Cancelled ${pct(cancelled)} · No-show ${pct(noShow)}",
        )
        StatCard(
            "Reviews",
            "${s.reviews} reviews · average ${s.avg_rating?.let { String.format(java.util.Locale.ENGLISH, "%.1f", it) + " of 5" } ?: "no ratings yet"}",
        )

        Text("Bookings per day, last 7 days", style = MaterialTheme.typography.titleSmall)
        if (s.bookings_last_7_days.isEmpty()) {
            Text("No bookings in the last 7 days.")
        } else {
            val max = s.bookings_last_7_days.maxOf { it.count }.coerceAtLeast(1)
            s.bookings_last_7_days.forEach { day ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(day.day.takeLast(5), modifier = Modifier.width(48.dp), style = MaterialTheme.typography.bodySmall)
                    Box(Modifier.weight(1f).height(14.dp)) {
                        Box(
                            Modifier
                                .fillMaxWidth(day.count.toFloat() / max)
                                .height(14.dp)
                                .background(MaterialTheme.colorScheme.primary),
                        )
                    }
                    Text(day.count.toString(), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun StatCard(title: String, value: String) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge)
            Text(value, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun ShopApprovals() {
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<List<Provider>>(emptyList()) }
    var approved by remember { mutableStateOf<List<Provider>>(emptyList()) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(reloadKey) {
        try {
            pending = Repo.providersWithStatus("pending")
            approved = Repo.providersWithStatus("approved")
            error = null
        } catch (e: Exception) {
            error = friendlyError(e)
        }
    }

    fun setStatus(provider: Provider, status: String) {
        scope.launch {
            try {
                Repo.setProviderStatus(provider.id, status)
                reloadKey++
            } catch (e: Exception) {
                error = friendlyError(e)
            }
        }
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        error?.let {
            item { Text(it, color = MaterialTheme.colorScheme.error) }
        }
        item { Text("Waiting for approval (${pending.size})", style = MaterialTheme.typography.titleSmall) }
        if (pending.isEmpty()) item { Text("No shops waiting.") }
        items(pending, key = { "p-${it.id}" }) { shop ->
            ShopCard(shop) {
                Button(onClick = { setStatus(shop, "approved") }) { Text("Approve") }
                OutlinedButton(onClick = { setStatus(shop, "rejected") }) { Text("Reject") }
            }
        }
        item { Text("Live shops (${approved.size})", style = MaterialTheme.typography.titleSmall) }
        items(approved, key = { "a-${it.id}" }) { shop ->
            ShopCard(shop) {
                OutlinedButton(onClick = { setStatus(shop, "rejected") }) { Text("Take down") }
            }
        }
    }
}

@Composable
private fun ShopCard(shop: Provider, actions: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(shop.shop_name, style = MaterialTheme.typography.titleMedium)
            Text(
                listOfNotNull(shop.category.replaceFirstChar { it.uppercase() }, shop.landmark, shop.area).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
            )
            Text("Phone: ${shop.phone}", style = MaterialTheme.typography.bodySmall)
            shop.description?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { actions() }
        }
    }
}
