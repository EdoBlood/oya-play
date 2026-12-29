package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.components.OyaEmptyStateCard
import com.example.ui.components.OyaErrorCard
import com.example.ui.components.OyaLoadingCard
import com.example.ui.components.PaystackStatusPill
import com.example.ui.components.formatChannelLabel
import com.example.ui.components.formatOrderTimestamp
import com.example.ui.theme.LocalOyaColors
import com.example.ui.theme.OyaBackground
import com.example.ui.theme.OyaCard
import com.example.ui.theme.OyaCardElevated
import com.example.wallet.CoinPack
import com.example.wallet.OyaPaymentGatewayModule
import com.example.wallet.PaystackOrderRecord
import com.example.wallet.PaystackOrderStatus
import kotlinx.coroutines.launch
import java.util.Locale

private enum class AdminPaymentFilter(val label: String) {
    ALL("All"),
    PENDING("Pending"),
    CREDITED("Credited"),
    FAILED("Failed")
}

@Composable
internal fun AdminPaymentsTabContent(
    emailsByUid: Map<String, String>
) {
    val accents = LocalOyaColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val gateway = remember(context) { OyaPaymentGatewayModule.create(context) }

    var orders by remember { mutableStateOf<List<PaystackOrderRecord>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(AdminPaymentFilter.ALL) }
    var verifyingRef by remember { mutableStateOf<String?>(null) }
    var isSearchingExact by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var statusBannerIsError by remember { mutableStateOf(false) }
    var inspectedOrder by remember { mutableStateOf<PaystackOrderRecord?>(null) }
    var copiedHint by remember { mutableStateOf<String?>(null) }

    fun reloadOrders() {
        isLoading = true
        loadError = null
        scope.launch {
            gateway.fetchAllOrdersForAdmin(limit = 60)
                .onSuccess { list ->
                    orders = list
                    isLoading = false
                    inspectedOrder?.let { cur ->
                        inspectedOrder = list.firstOrNull { it.reference == cur.reference } ?: cur
                    }
                }
                .onFailure { err ->
                    loadError = err.message ?: "Failed to load Paystack orders."
                    isLoading = false
                }
        }
    }

    fun lookupExactReference() {
        val cleaned = searchQuery.trim().uppercase(Locale.US)
        if (cleaned.isBlank() || isSearchingExact) return
        isSearchingExact = true
        statusBanner = null
        scope.launch {
            gateway.lookupOrderByReference(cleaned)
                .onSuccess { found ->
                    isSearchingExact = false
                    if (found == null) {
                        statusBanner = "No Paystack order found for '$cleaned'."
                        statusBannerIsError = true
                    } else {
                        if (orders.none { it.reference == found.reference }) {
                            orders = listOf(found) + orders
                        }
                        inspectedOrder = found
                        statusBanner = "Loaded order ${found.reference}."
                        statusBannerIsError = false
                    }
                }
                .onFailure { err ->
                    isSearchingExact = false
                    statusBanner = err.message ?: "Reference lookup failed."
                    statusBannerIsError = true
                }
        }
    }

    fun manualVerifyOrder(reference: String) {
        if (verifyingRef != null) return
        verifyingRef = reference
        statusBanner = null
        scope.launch {
            gateway.verifyPayment(reference)
                .onSuccess { res ->
                    verifyingRef = null
                    statusBanner = "${reference}: ${res.message}"
                    statusBannerIsError = res.status != PaystackOrderStatus.CREDITED && res.status != PaystackOrderStatus.PENDING
                    reloadOrders()
                }
                .onFailure { err ->
                    verifyingRef = null
                    statusBanner = "${reference}: ${err.message ?: "Verification failed."}"
                    statusBannerIsError = true
                }
        }
    }

    fun copyRef(ref: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText("Paystack Reference", ref))
        copiedHint = "Reference copied"
    }

    LaunchedEffect(Unit) {
        reloadOrders()
    }

    val pendingCount = remember(orders) { orders.count { it.status == PaystackOrderStatus.PENDING } }
    val creditedCount = remember(orders) { orders.count { it.status == PaystackOrderStatus.CREDITED } }
    val grossCreditedFormatted = remember(orders) {
        val totalKobo = orders.filter { it.status == PaystackOrderStatus.CREDITED }.sumOf { it.amountKobo }
        CoinPack("", "", 0L, 0L, totalKobo, "NGN").formattedPrice
    }

    val filteredOrders = remember(orders, selectedFilter, searchQuery, emailsByUid) {
        val q = searchQuery.trim()
        orders.filter { order ->
            val matchesFilter = when (selectedFilter) {
                AdminPaymentFilter.ALL -> true
                AdminPaymentFilter.PENDING -> order.status == PaystackOrderStatus.PENDING
                AdminPaymentFilter.CREDITED -> order.status == PaystackOrderStatus.CREDITED
                AdminPaymentFilter.FAILED -> order.status == PaystackOrderStatus.FAILED || order.status == PaystackOrderStatus.ABANDONED
            }
            if (!matchesFilter) return@filter false
            if (q.isBlank()) return@filter true
            val resolvedEmail = order.email.ifBlank { emailsByUid[order.userId].orEmpty() }
            order.reference.contains(q, ignoreCase = true) ||
                resolvedEmail.contains(q, ignoreCase = true) ||
                order.userId.contains(q, ignoreCase = true) ||
                order.packTitle.contains(q, ignoreCase = true)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Paystack Order Lookup",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = accents.lime
                    )
                    Text(
                        text = "Search references and manually refresh status from Paystack.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = { reloadOrders() },
                    enabled = !isLoading,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("admin_payments_refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh orders",
                        tint = accents.lime,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Refresh", color = accents.lime)
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AdminPaymentMetric("Pending", "$pendingCount", accents.orange, Modifier.weight(1f))
                AdminPaymentMetric("Credited", "$creditedCount", accents.lime, Modifier.weight(1f))
                AdminPaymentMetric("Revenue", grossCreditedFormatted, accents.gold, Modifier.weight(1.25f))
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Reference (OYA-PS-...), email, or UID") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_payments_search_input")
                )
                Button(
                    onClick = { lookupExactReference() },
                    enabled = searchQuery.isNotBlank() && !isSearchingExact,
                    colors = ButtonDefaults.buttonColors(containerColor = accents.lime, contentColor = OyaBackground),
                    modifier = Modifier
                        .heightIn(min = 52.dp)
                        .testTag("admin_payments_lookup_button")
                ) {
                    if (isSearchingExact) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = OyaBackground
                        )
                    } else {
                        Icon(Icons.Rounded.Search, contentDescription = "Find reference", modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Find", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AdminPaymentFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        label = { Text(filter.label, style = MaterialTheme.typography.bodySmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accents.lime,
                            selectedLabelColor = OyaBackground,
                            containerColor = OyaCard
                        ),
                        modifier = Modifier.testTag("admin_payments_filter_${filter.name.lowercase(Locale.US)}")
                    )
                }
            }
        }

        statusBanner?.let { banner ->
            item {
                val color = if (statusBannerIsError) accents.coral else accents.lime
                Surface(
                    color = color.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = banner,
                        style = MaterialTheme.typography.bodySmall,
                        color = color,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        when {
            isLoading -> item { OyaLoadingCard("Loading Paystack orders...") }
            loadError != null -> item { OyaErrorCard(loadError.orEmpty()) }
            filteredOrders.isEmpty() -> item {
                OyaEmptyStateCard(
                    title = "No matching orders",
                    subtitle = "Try clearing filters or enter an exact OYA-PS reference and tap Find."
                )
            }
            else -> {
                items(filteredOrders, key = { it.reference }) { order ->
                    val displayEmail = order.email.ifBlank { emailsByUid[order.userId].orEmpty() }.ifBlank { order.userId.take(12) }
                    Surface(
                        color = OyaCardElevated,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, accents.border, RoundedCornerShape(14.dp))
                            .clickable {
                                copiedHint = null
                                inspectedOrder = order
                            }
                            .testTag("admin_order_${order.reference}")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${order.coinsToCredit} OYA • ${order.formattedPrice}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = accents.gold
                                )
                                PaystackStatusPill(status = order.status)
                            }
                            Text(
                                text = order.reference,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = accents.lime,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "$displayEmail • ${formatChannelLabel(order.channel)} • ${formatOrderTimestamp(order.createdAtMillis).ifBlank { "Recent" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = {
                                        copiedHint = null
                                        inspectedOrder = order
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Inspect", color = Color.White)
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                Button(
                                    onClick = { manualVerifyOrder(order.reference) },
                                    enabled = verifyingRef == null,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (order.status == PaystackOrderStatus.PENDING) accents.orange else accents.lime,
                                        contentColor = OyaBackground
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("admin_verify_order_${order.reference}")
                                ) {
                                    if (verifyingRef == order.reference) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = OyaBackground
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (order.status == PaystackOrderStatus.PENDING) "Verify" else "Re-check",
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    inspectedOrder?.let { order ->
        val displayEmail = order.email.ifBlank { emailsByUid[order.userId].orEmpty() }
        AlertDialog(
            onDismissRequest = {
                inspectedOrder = null
                copiedHint = null
            },
            containerColor = OyaCard,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ReceiptLong, contentDescription = null, tint = accents.lime)
                    Text("Order Details", style = MaterialTheme.typography.titleLarge, color = Color.White)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        color = OyaCardElevated,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            AdminOrderMetaRow("Pack", order.packTitle)
                            AdminOrderMetaRow("Coins", "${order.coinsToCredit} OYA")
                            AdminOrderMetaRow("Amount", order.formattedPrice)
                            AdminOrderMetaRow("Status", order.status.label)
                            AdminOrderMetaRow("Channel", formatChannelLabel(order.channel))
                            AdminOrderMetaRow("Email", displayEmail.ifBlank { "—" })
                            AdminOrderMetaRow("UID", order.userId.ifBlank { "—" })
                            AdminOrderMetaRow("Date", formatOrderTimestamp(order.createdAtMillis).ifBlank { "—" })
                            AdminOrderMetaRow("Paystack Note", order.paystackStatus.ifBlank { "—" })
                            AdminOrderMetaRow("Tx ID", order.paystackTransactionId.ifBlank { "—" })
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(OyaCardElevated)
                            .clickable { copyRef(order.reference) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = order.reference,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = accents.lime,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Copy reference",
                            tint = accents.lime,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    copiedHint?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = accents.lime)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { manualVerifyOrder(order.reference) },
                    enabled = verifyingRef == null,
                    colors = ButtonDefaults.buttonColors(containerColor = accents.lime, contentColor = OyaBackground),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    if (verifyingRef == order.reference) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = OyaBackground)
                    } else {
                        Text("Refresh Status", fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        inspectedOrder = null
                        copiedHint = null
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Close", color = Color.White)
                }
            }
        )
    }
}

@Composable
private fun AdminPaymentMetric(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = OyaCard,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AdminOrderMetaRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
