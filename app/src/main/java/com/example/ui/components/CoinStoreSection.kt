package com.example.ui.components

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.PendingActions
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.LocalOyaColors
import com.example.ui.theme.OyaBackground
import com.example.ui.theme.OyaCard
import com.example.ui.theme.OyaCardElevated
import com.example.wallet.CoinPack
import com.example.wallet.OyaPaymentGatewayModule
import com.example.wallet.PaymentChannel
import com.example.wallet.PaystackCheckoutSession
import com.example.wallet.PaystackOrderRecord
import com.example.wallet.PaystackOrderStatus
import com.example.wallet.PaystackSecurity
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CoinStoreSection(
    userId: String,
    accountEmail: String,
    modifier: Modifier = Modifier
) {
    val accents = LocalOyaColors.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val gateway = remember(context) { OyaPaymentGatewayModule.create(context) }

    var selectedPack by remember { mutableStateOf<CoinPack?>(null) }
    var selectedChannel by remember { mutableStateOf(PaymentChannel.CARD) }
    var activeSession by remember { mutableStateOf<PaystackCheckoutSession?>(null) }
    var isWorking by remember { mutableStateOf(false) }
    var dialogMessage by remember { mutableStateOf<String?>(null) }
    var dialogIsError by remember { mutableStateOf(false) }
    var recentOrders by remember { mutableStateOf<List<PaystackOrderRecord>>(emptyList()) }
    var verifyingOrderRef by remember { mutableStateOf<String?>(null) }
    var isVerifyingAll by remember { mutableStateOf(false) }
    var inlineBannerMessage by remember { mutableStateOf<String?>(null) }
    var inlineBannerIsError by remember { mutableStateOf(false) }
    var receiptOrder by remember { mutableStateOf<PaystackOrderRecord?>(null) }
    var copiedRefHint by remember { mutableStateOf<String?>(null) }

    val pendingOrders = remember(recentOrders) {
        recentOrders.filter { it.status == PaystackOrderStatus.PENDING }
    }

    fun refreshOrders() {
        if (userId.isBlank()) return
        scope.launch {
            gateway.fetchRecentOrders(userId, limit = 10).onSuccess { list ->
                recentOrders = list
                receiptOrder?.let { current ->
                    receiptOrder = list.firstOrNull { it.reference == current.reference } ?: current
                }
            }
        }
    }

    fun launchCheckoutUrl(url: String): Boolean {
        if (!PaystackSecurity.isSafePaystackCheckoutUrl(url)) return false
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    fun copyReference(reference: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText("Paystack Reference", reference))
        copiedRefHint = "Reference copied"
    }

    fun verifySingleOrder(reference: String) {
        if (verifyingOrderRef != null || isVerifyingAll) return
        verifyingOrderRef = reference
        inlineBannerMessage = null
        scope.launch {
            val result = gateway.verifyPayment(reference)
            verifyingOrderRef = null
            result.onSuccess { res ->
                inlineBannerMessage = res.message
                inlineBannerIsError = res.status != PaystackOrderStatus.CREDITED && res.status != PaystackOrderStatus.PENDING
                refreshOrders()
            }.onFailure { err ->
                inlineBannerMessage = err.message ?: "Verification failed."
                inlineBannerIsError = true
            }
        }
    }

    fun verifyAllPendingOrders() {
        if (pendingOrders.isEmpty() || isVerifyingAll || verifyingOrderRef != null) return
        isVerifyingAll = true
        inlineBannerMessage = null
        val targets = pendingOrders.map { it.reference }
        scope.launch {
            var creditedCount = 0
            var totalCoins = 0L
            var stillPendingCount = 0
            var failedCount = 0
            var lastError: String? = null

            for (ref in targets) {
                verifyingOrderRef = ref
                gateway.verifyPayment(ref)
                    .onSuccess { res ->
                        when (res.status) {
                            PaystackOrderStatus.CREDITED -> {
                                creditedCount += 1
                                totalCoins += res.coinsCredited
                            }
                            PaystackOrderStatus.PENDING -> stillPendingCount += 1
                            PaystackOrderStatus.FAILED,
                            PaystackOrderStatus.ABANDONED -> failedCount += 1
                        }
                    }
                    .onFailure { err ->
                        failedCount += 1
                        lastError = err.message
                    }
            }
            verifyingOrderRef = null
            isVerifyingAll = false
            inlineBannerMessage = when {
                creditedCount > 0 -> "Credited $creditedCount order${if (creditedCount > 1) "s" else ""} (+$totalCoins OYA Coins)."
                stillPendingCount > 0 && failedCount == 0 -> "$stillPendingCount order${if (stillPendingCount > 1) "s are" else " is"} still awaiting confirmation from Paystack."
                lastError != null -> lastError
                else -> "Order statuses updated ($failedCount closed/failed)."
            }
            inlineBannerIsError = creditedCount == 0 && failedCount > 0
            refreshOrders()
        }
    }

    LaunchedEffect(userId) {
        refreshOrders()
    }

    DisposableEffect(lifecycleOwner, userId) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshOrders()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Storefront,
                    contentDescription = "Buy OYA Coins",
                    tint = accents.lime,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Buy OYA Coins",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = accents.lime
                )
            }
            Surface(
                color = accents.lime.copy(alpha = 0.16f),
                shape = RoundedCornerShape(999.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = accents.lime,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "PAYSTACK",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accents.lime
                    )
                }
            }
        }

        // Prominent Pending Paystack Orders Retry Banner
        if (pendingOrders.isNotEmpty()) {
            val singlePending = pendingOrders.singleOrNull()
            val pendingCoins = pendingOrders.sumOf { it.coinsToCredit }
            val pendingAmount = CoinPack(
                id = "",
                title = "",
                coins = pendingCoins,
                bonusCoins = 0L,
                amountKobo = pendingOrders.sumOf { it.amountKobo },
                currencyCode = pendingOrders.first().currencyCode
            ).formattedPrice
            Surface(
                color = accents.orange.copy(alpha = 0.14f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accents.orange.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                    .testTag("pending_paystack_banner")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PendingActions,
                            contentDescription = "Pending payment",
                            tint = accents.orange,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (pendingOrders.size == 1) {
                                    "1 Pending Payment • $pendingCoins OYA"
                                } else {
                                    "${pendingOrders.size} Pending Payments • $pendingCoins OYA"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = accents.orange
                            )
                            Text(
                                text = "Total $pendingAmount awaiting Paystack confirmation. Tap verify after completing payment.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { verifyAllPendingOrders() },
                            enabled = !isVerifyingAll && verifyingOrderRef == null,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accents.orange,
                                contentColor = OyaBackground
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("pending_paystack_verify_all_button")
                        ) {
                            if (isVerifyingAll) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = OyaBackground
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Checking...", fontWeight = FontWeight.Bold)
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (pendingOrders.size == 1) "Verify Now" else "Verify All",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        if (singlePending != null && PaystackSecurity.isSafePaystackCheckoutUrl(singlePending.authorizationUrl)) {
                            OutlinedButton(
                                onClick = {
                                    if (!launchCheckoutUrl(singlePending.authorizationUrl)) {
                                        inlineBannerMessage = "Could not open Paystack checkout link."
                                        inlineBannerIsError = true
                                    }
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("pending_paystack_reopen_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = "Re-open checkout",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Re-open", color = Color.White)
                            }
                        }
                    }
                }
            }
        }

        Surface(
            color = OyaCard,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, accents.border, RoundedCornerShape(18.dp))
                .testTag("coin_store_card")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Instant top-up with Card, Bank Transfer, or USSD via Paystack hosted checkout. Coins are credited only after server verification.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                inlineBannerMessage?.let { msg ->
                    val color = if (inlineBannerIsError) accents.coral else accents.lime
                    Surface(
                        color = color.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = color,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                gateway.availablePacks.chunked(2).forEach { rowPacks ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowPacks.forEach { pack ->
                            CoinPackCard(
                                pack = pack,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    selectedPack = pack
                                    selectedChannel = PaymentChannel.CARD
                                    activeSession = null
                                    dialogMessage = null
                                    dialogIsError = false
                                }
                            )
                        }
                        if (rowPacks.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }

                if (recentOrders.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Recent Paystack Orders",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(
                            onClick = { refreshOrders() },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("refresh_paystack_orders_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh orders",
                                tint = accents.lime,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Refresh", color = accents.lime, style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    recentOrders.take(6).forEach { order ->
                        val statusColor = when (order.status) {
                            PaystackOrderStatus.CREDITED -> accents.lime
                            PaystackOrderStatus.PENDING -> accents.orange
                            PaystackOrderStatus.FAILED,
                            PaystackOrderStatus.ABANDONED -> accents.coral
                        }
                        val formattedDate = remember(order.createdAtMillis) {
                            formatOrderTimestamp(order.createdAtMillis)
                        }
                        val channelLabel = remember(order.channel) {
                            formatChannelLabel(order.channel)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(OyaCardElevated)
                                .border(
                                    1.dp,
                                    if (order.status == PaystackOrderStatus.PENDING) accents.orange.copy(alpha = 0.35f)
                                    else Color.Transparent,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable {
                                    copiedRefHint = null
                                    receiptOrder = order
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                .testTag("order_row_${order.reference}"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = when (order.status) {
                                        PaystackOrderStatus.CREDITED -> Icons.Rounded.CheckCircle
                                        PaystackOrderStatus.PENDING -> Icons.Rounded.PendingActions
                                        PaystackOrderStatus.FAILED,
                                        PaystackOrderStatus.ABANDONED -> Icons.Rounded.ErrorOutline
                                    },
                                    contentDescription = order.status.label,
                                    tint = statusColor,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "${order.coinsToCredit} OYA • ${order.formattedPrice}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        PaystackStatusPill(status = order.status)
                                    }
                                    Text(
                                        text = buildString {
                                            append(order.reference)
                                            append(" • ")
                                            append(channelLabel)
                                            if (formattedDate.isNotBlank()) {
                                                append(" • ")
                                                append(formattedDate)
                                            }
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (order.status == PaystackOrderStatus.PENDING) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (PaystackSecurity.isSafePaystackCheckoutUrl(order.authorizationUrl)) {
                                        IconButton(
                                            onClick = {
                                                if (!launchCheckoutUrl(order.authorizationUrl)) {
                                                    inlineBannerMessage = "Could not open Paystack checkout link."
                                                    inlineBannerIsError = true
                                                }
                                            },
                                            modifier = Modifier.testTag("reopen_order_${order.reference}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                                contentDescription = "Re-open checkout",
                                                tint = accents.orange,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    TextButton(
                                        onClick = { verifySingleOrder(order.reference) },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("verify_order_${order.reference}")
                                    ) {
                                        if (verifyingOrderRef == order.reference) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                                color = accents.lime
                                            )
                                        } else {
                                            Text("Verify", color = accents.lime, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    receiptOrder?.let { order ->
        PaystackReceiptDialog(
            order = order,
            isVerifying = verifyingOrderRef == order.reference,
            copiedHint = copiedRefHint,
            onCopyRef = { copyReference(order.reference) },
            onReopen = {
                if (!launchCheckoutUrl(order.authorizationUrl)) {
                    inlineBannerMessage = "Could not open Paystack checkout link."
                    inlineBannerIsError = true
                }
            },
            onVerify = { verifySingleOrder(order.reference) },
            onDismiss = {
                receiptOrder = null
                copiedRefHint = null
            }
        )
    }

    selectedPack?.let { pack ->
        PaystackCheckoutDialog(
            pack = pack,
            email = accountEmail,
            selectedChannel = selectedChannel,
            session = activeSession,
            isWorking = isWorking,
            message = dialogMessage,
            isError = dialogIsError,
            onSelectChannel = { selectedChannel = it },
            onStartCheckout = {
                if (isWorking) return@PaystackCheckoutDialog
                isWorking = true
                dialogMessage = null
                dialogIsError = false
                scope.launch {
                    val result = gateway.initializeCheckout(pack, selectedChannel)
                    isWorking = false
                    result.onSuccess { session ->
                        activeSession = session
                        refreshOrders()
                        val opened = launchCheckoutUrl(session.authorizationUrl)
                        if (opened) {
                            dialogMessage = "Paystack checkout opened in your browser. Complete payment there, then tap 'I've Paid — Verify'."
                            dialogIsError = false
                        } else {
                            dialogMessage = "No browser app found to open Paystack checkout."
                            dialogIsError = true
                        }
                    }.onFailure { err ->
                        dialogMessage = err.message ?: "Could not start Paystack checkout."
                        dialogIsError = true
                    }
                }
            },
            onReopenCheckout = {
                val url = activeSession?.authorizationUrl.orEmpty()
                if (!launchCheckoutUrl(url)) {
                    dialogMessage = "Could not open Paystack checkout link."
                    dialogIsError = true
                }
            },
            onVerifyPayment = {
                val ref = activeSession?.reference ?: return@PaystackCheckoutDialog
                if (isWorking) return@PaystackCheckoutDialog
                isWorking = true
                dialogMessage = null
                dialogIsError = false
                scope.launch {
                    val result = gateway.verifyPayment(ref)
                    isWorking = false
                    result.onSuccess { verify ->
                        activeSession = activeSession?.copy(status = verify.status)
                        dialogMessage = verify.message
                        dialogIsError = verify.status == PaystackOrderStatus.FAILED || verify.status == PaystackOrderStatus.ABANDONED
                        inlineBannerMessage = verify.message
                        inlineBannerIsError = dialogIsError
                        refreshOrders()
                    }.onFailure { err ->
                        dialogMessage = err.message ?: "Verification failed."
                        dialogIsError = true
                    }
                }
            },
            onDismiss = {
                selectedPack = null
                activeSession = null
                dialogMessage = null
                dialogIsError = false
            }
        )
    }
}

@Composable
internal fun PaystackStatusPill(status: PaystackOrderStatus) {
    val accents = LocalOyaColors.current
    val color = when (status) {
        PaystackOrderStatus.CREDITED -> accents.lime
        PaystackOrderStatus.PENDING -> accents.orange
        PaystackOrderStatus.FAILED,
        PaystackOrderStatus.ABANDONED -> accents.coral
    }
    Surface(
        color = color.copy(alpha = 0.16f),
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = status.label.uppercase(Locale.US),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = color,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            maxLines = 1
        )
    }
}

@Composable
private fun PaystackReceiptDialog(
    order: PaystackOrderRecord,
    isVerifying: Boolean,
    copiedHint: String?,
    onCopyRef: () -> Unit,
    onReopen: () -> Unit,
    onVerify: () -> Unit,
    onDismiss: () -> Unit
) {
    val accents = LocalOyaColors.current
    val statusColor = when (order.status) {
        PaystackOrderStatus.CREDITED -> accents.lime
        PaystackOrderStatus.PENDING -> accents.orange
        PaystackOrderStatus.FAILED,
        PaystackOrderStatus.ABANDONED -> accents.coral
    }
    val dateText = remember(order.createdAtMillis) {
        formatOrderTimestamp(order.createdAtMillis).ifBlank { "Just now" }
    }
    val canReopen = order.status == PaystackOrderStatus.PENDING &&
        PaystackSecurity.isSafePaystackCheckoutUrl(order.authorizationUrl)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OyaCard,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ReceiptLong,
                    contentDescription = "Order receipt",
                    tint = statusColor
                )
                Text(
                    text = "Paystack Receipt",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    color = OyaCardElevated,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OrderDetailRow("Pack", order.packTitle, MaterialTheme.colorScheme.onSurface)
                        OrderDetailRow("Coins", "${order.coinsToCredit} OYA", accents.gold)
                        OrderDetailRow("Amount", order.formattedPrice, MaterialTheme.colorScheme.onSurface)
                        OrderDetailRow("Channel", formatChannelLabel(order.channel), MaterialTheme.colorScheme.onSurfaceVariant)
                        OrderDetailRow("Status", order.status.label, statusColor)
                        OrderDetailRow("Date", dateText, MaterialTheme.colorScheme.onSurfaceVariant)
                        if (order.paystackTransactionId.isNotBlank()) {
                            OrderDetailRow("Paystack Tx ID", order.paystackTransactionId, MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (order.paystackStatus.isNotBlank()) {
                            OrderDetailRow("Gateway Note", order.paystackStatus, MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(OyaCardElevated)
                        .clickable(onClick = onCopyRef)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("receipt_copy_ref_button"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Reference (tap to copy)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = order.reference,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = accents.lime,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Copy reference",
                        tint = accents.lime,
                        modifier = Modifier.size(18.dp)
                    )
                }

                copiedHint?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelSmall,
                        color = accents.lime
                    )
                }

                if (canReopen) {
                    TextButton(
                        onClick = onReopen,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = accents.orange,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Re-open Paystack Checkout", color = accents.orange)
                    }
                }
            }
        },
        confirmButton = {
            if (order.status == PaystackOrderStatus.PENDING) {
                Button(
                    onClick = onVerify,
                    enabled = !isVerifying,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accents.lime,
                        contentColor = OyaBackground
                    ),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    if (isVerifying) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = OyaBackground
                        )
                    } else {
                        Text("Verify Status", fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accents.lime,
                        contentColor = OyaBackground
                    ),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Done", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            if (order.status == PaystackOrderStatus.PENDING) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Close", color = Color.White)
                }
            }
        }
    )
}

internal fun formatChannelLabel(channel: String): String = when (channel.lowercase(Locale.US)) {
    "card" -> "Card"
    "bank_transfer" -> "Bank Transfer"
    "ussd" -> "USSD"
    else -> channel.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
}

internal fun formatOrderTimestamp(millis: Long): String {
    if (millis <= 0L) return ""
    val formatter = SimpleDateFormat("MMM d, HH:mm", Locale.US)
    return formatter.format(Date(millis))
}

@Composable
private fun CoinPackCard(
    pack: CoinPack,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val accents = LocalOyaColors.current
    val highlight = pack.badge != null
    val borderColor = if (highlight) accents.lime.copy(alpha = 0.6f) else accents.border

    Surface(
        color = OyaCardElevated,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .heightIn(min = 122.dp)
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("coin_pack_${pack.id}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.MonetizationOn,
                    contentDescription = null,
                    tint = accents.gold,
                    modifier = Modifier.size(20.dp)
                )
                pack.badge?.let { badgeText ->
                    Surface(
                        color = accents.lime.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = accents.lime,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "${pack.totalCoins} OYA",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = accents.gold
            )
            Text(
                text = if (pack.bonusCoins > 0L) {
                    "${pack.coins} + ${pack.bonusCoins} bonus"
                } else {
                    pack.title
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(8.dp))

            Surface(
                color = OyaCard,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = pack.formattedPrice,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun PaystackCheckoutDialog(
    pack: CoinPack,
    email: String,
    selectedChannel: PaymentChannel,
    session: PaystackCheckoutSession?,
    isWorking: Boolean,
    message: String?,
    isError: Boolean,
    onSelectChannel: (PaymentChannel) -> Unit,
    onStartCheckout: () -> Unit,
    onReopenCheckout: () -> Unit,
    onVerifyPayment: () -> Unit,
    onDismiss: () -> Unit
) {
    val accents = LocalOyaColors.current
    val isCredited = session?.status == PaystackOrderStatus.CREDITED

    AlertDialog(
        onDismissRequest = { if (!isWorking) onDismiss() },
        containerColor = OyaCard,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = when {
                        isCredited -> Icons.Rounded.CheckCircle
                        isError -> Icons.Rounded.ErrorOutline
                        else -> Icons.Rounded.Shield
                    },
                    contentDescription = null,
                    tint = when {
                        isCredited -> accents.lime
                        isError -> accents.coral
                        else -> accents.gold
                    }
                )
                Text(
                    text = when {
                        isCredited -> "Payment Credited"
                        session != null -> "Verify Payment"
                        else -> "Paystack Checkout"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    color = OyaCardElevated,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        OrderDetailRow("Bundle", "${pack.totalCoins} OYA Coins", accents.gold)
                        OrderDetailRow("Total", pack.formattedPrice, MaterialTheme.colorScheme.onSurface)
                        OrderDetailRow("Account", email.ifBlank { "Google account" }, MaterialTheme.colorScheme.onSurfaceVariant)
                        session?.let {
                            OrderDetailRow("Order Ref", it.reference, accents.lime)
                            OrderDetailRow("Status", it.status.label, if (isCredited) accents.lime else accents.orange)
                        }
                    }
                }

                if (session == null) {
                    Text(
                        text = "Choose payment method",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PaymentChannel.entries.forEach { channel ->
                            val selected = selectedChannel == channel
                            val icon: ImageVector = when (channel) {
                                PaymentChannel.CARD -> Icons.Rounded.CreditCard
                                PaymentChannel.BANK_TRANSFER -> Icons.Rounded.AccountBalance
                                PaymentChannel.USSD -> Icons.Rounded.Dialpad
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) accents.lime.copy(alpha = 0.14f) else OyaCardElevated)
                                    .border(
                                        1.dp,
                                        if (selected) accents.lime else accents.border,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable(enabled = !isWorking) { onSelectChannel(channel) }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .testTag("payment_channel_${channel.key}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = channel.label,
                                    tint = if (selected) accents.lime else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(
                                        text = channel.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) accents.lime else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = channel.description,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                if (session != null && !isCredited) {
                    TextButton(
                        onClick = onReopenCheckout,
                        enabled = !isWorking,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("paystack_reopen_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = accents.orange,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Re-open Paystack Checkout Page", color = accents.orange)
                    }
                }

                message?.let { msg ->
                    val color = if (isError) accents.coral else accents.lime
                    Surface(
                        color = color.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = color,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            when {
                isCredited -> {
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = accents.lime, contentColor = OyaBackground),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Done", fontWeight = FontWeight.Bold)
                    }
                }
                session != null -> {
                    Button(
                        onClick = onVerifyPayment,
                        enabled = !isWorking,
                        colors = ButtonDefaults.buttonColors(containerColor = accents.lime, contentColor = OyaBackground),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("paystack_verify_button")
                    ) {
                        if (isWorking) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = OyaBackground
                            )
                        } else {
                            Text("I've Paid — Verify", fontWeight = FontWeight.Bold)
                        }
                    }
                }
                else -> {
                    Button(
                        onClick = onStartCheckout,
                        enabled = !isWorking,
                        colors = ButtonDefaults.buttonColors(containerColor = accents.lime, contentColor = OyaBackground),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("paystack_pay_button")
                    ) {
                        if (isWorking) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = OyaBackground
                            )
                        } else {
                            Text("Pay ${pack.formattedPrice}", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        },
        dismissButton = {
            if (!isCredited) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isWorking,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Close", color = Color.White)
                }
            }
        }
    )
}

@Composable
private fun OrderDetailRow(label: String, value: String, valueColor: Color) {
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
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
