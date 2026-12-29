package com.example.wallet

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import com.google.firebase.functions.functions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.net.URI
import java.util.Locale

/**
 * Paystack payment gateway client boundary for OYA PLAY.
 *
 * Security model:
 * - PAYSTACK_SECRET_KEY lives strictly in Firebase Cloud Functions (`functions/paystack.js`).
 * - Prices and coin quantities are resolved authoritatively on the server from `packId`.
 * - This client only opens validated HTTPS Paystack hosted checkout URLs and reads
 *   server-written order receipts from `users/{uid}/paymentOrders`.
 * - Coins are credited strictly on the server after verifying with Paystack API / HMAC webhook.
 */
enum class PaymentChannel(val key: String, val label: String, val description: String) {
    CARD("card", "Card", "Debit / credit card via Paystack"),
    BANK_TRANSFER("bank_transfer", "Bank Transfer", "Pay to a one-time virtual account"),
    USSD("ussd", "USSD", "Dial a short code from your bank")
}

data class CoinPack(
    val id: String,
    val title: String,
    val coins: Long,
    val bonusCoins: Long,
    val amountKobo: Long,
    val currencyCode: String = "NGN",
    val badge: String? = null
) {
    val totalCoins: Long get() = coins + bonusCoins

    val formattedPrice: String
        get() {
            val major = amountKobo / 100.0
            val whole = major.toLong()
            val hasFraction = (amountKobo % 100L) != 0L
            return when (currencyCode.uppercase(Locale.US)) {
                "NGN" -> if (hasFraction) {
                    String.format(Locale.US, "₦%,.2f", major)
                } else {
                    String.format(Locale.US, "₦%,d", whole)
                }
                else -> if (hasFraction) {
                    String.format(Locale.US, "%s %,.2f", currencyCode, major)
                } else {
                    String.format(Locale.US, "%s %,d", currencyCode, whole)
                }
            }
        }
}

enum class PaystackOrderStatus(val raw: String, val label: String) {
    PENDING("pending", "Pending"),
    CREDITED("credited", "Credited"),
    FAILED("failed", "Failed"),
    ABANDONED("abandoned", "Cancelled");

    companion object {
        fun fromRaw(value: String?): PaystackOrderStatus =
            entries.firstOrNull { it.raw.equals(value, ignoreCase = true) } ?: PENDING
    }
}

data class PaystackCheckoutSession(
    val reference: String,
    val authorizationUrl: String,
    val amountKobo: Long,
    val coinsToCredit: Long,
    val currencyCode: String,
    val status: PaystackOrderStatus
)

data class PaystackVerifyResult(
    val status: PaystackOrderStatus,
    val alreadyCredited: Boolean,
    val coinsCredited: Long,
    val newBalance: Long,
    val message: String
)

data class PaystackOrderRecord(
    val reference: String,
    val packTitle: String,
    val coinsToCredit: Long,
    val amountKobo: Long,
    val currencyCode: String,
    val channel: String,
    val status: PaystackOrderStatus,
    val authorizationUrl: String,
    val createdAtMillis: Long,
    val userId: String = "",
    val email: String = "",
    val paystackStatus: String = "",
    val paystackTransactionId: String = ""
) {
    val formattedPrice: String
        get() = CoinPack(
            id = "",
            title = packTitle,
            coins = coinsToCredit,
            bonusCoins = 0L,
            amountKobo = amountKobo,
            currencyCode = currencyCode
        ).formattedPrice
}

object PaystackSecurity {
    private val ALLOWED_HOSTS = setOf("checkout.paystack.com", "standard.paystack.co")

    /**
     * Strictly restricts checkout redirects to HTTPS Paystack-hosted domains.
     */
    fun isSafePaystackCheckoutUrl(rawUrl: String): Boolean {
        if (rawUrl.isBlank()) return false
        return try {
            val uri = URI(rawUrl.trim())
            val scheme = uri.scheme?.lowercase(Locale.US) ?: return false
            val host = uri.host?.lowercase(Locale.US) ?: return false
            scheme == "https" && ALLOWED_HOSTS.contains(host)
        } catch (_: Exception) {
            false
        }
    }
}

interface PaymentGatewayService {
    val providerLabel: String
    val availablePacks: List<CoinPack>

    suspend fun initializeCheckout(
        pack: CoinPack,
        channel: PaymentChannel
    ): Result<PaystackCheckoutSession>

    suspend fun verifyPayment(reference: String): Result<PaystackVerifyResult>

    suspend fun fetchRecentOrders(userId: String, limit: Long = 10): Result<List<PaystackOrderRecord>>

    suspend fun fetchAllOrdersForAdmin(limit: Long = 60): Result<List<PaystackOrderRecord>> =
        Result.success(emptyList())

    suspend fun lookupOrderByReference(reference: String): Result<PaystackOrderRecord?> =
        Result.success(null)
}

class FirebasePaystackGatewayService(
    private val db: FirebaseFirestore,
    private val functions: FirebaseFunctions = Firebase.functions
) : PaymentGatewayService {
    override val providerLabel: String = "Paystack"

    override val availablePacks: List<CoinPack> = listOf(
        CoinPack(
            id = "starter_100",
            title = "Starter Pack",
            coins = 100L,
            bonusCoins = 0L,
            amountKobo = 50_000L
        ),
        CoinPack(
            id = "popular_300",
            title = "Player Pack",
            coins = 250L,
            bonusCoins = 50L,
            amountKobo = 120_000L,
            badge = "POPULAR"
        ),
        CoinPack(
            id = "pro_650",
            title = "Pro Pack",
            coins = 550L,
            bonusCoins = 100L,
            amountKobo = 250_000L,
            badge = "+100 BONUS"
        ),
        CoinPack(
            id = "champ_1500",
            title = "Champion Pack",
            coins = 1_200L,
            bonusCoins = 300L,
            amountKobo = 500_000L,
            badge = "BEST VALUE"
        )
    )

    override suspend fun initializeCheckout(
        pack: CoinPack,
        channel: PaymentChannel
    ): Result<PaystackCheckoutSession> {
        return try {
            val response = functions
                .getHttpsCallable("initPaystackTopUp")
                .call(
                    mapOf(
                        "packId" to pack.id,
                        "channel" to channel.key
                    )
                )
                .await()
            val map = response.data as? Map<*, *>
                ?: return Result.failure(IllegalStateException("Unexpected response from Paystack server."))
            val reference = map["reference"]?.toString().orEmpty()
            val authorizationUrl = map["authorizationUrl"]?.toString().orEmpty()
            val amountKobo = (map["amountKobo"] as? Number)?.toLong() ?: pack.amountKobo
            val coinsToCredit = (map["coinsToCredit"] as? Number)?.toLong() ?: pack.totalCoins
            val currencyCode = map["currencyCode"]?.toString() ?: pack.currencyCode

            if (reference.isBlank() || !PaystackSecurity.isSafePaystackCheckoutUrl(authorizationUrl)) {
                return Result.failure(IllegalStateException("Received an invalid Paystack checkout link."))
            }

            Result.success(
                PaystackCheckoutSession(
                    reference = reference,
                    authorizationUrl = authorizationUrl,
                    amountKobo = amountKobo,
                    coinsToCredit = coinsToCredit,
                    currencyCode = currencyCode,
                    status = PaystackOrderStatus.fromRaw(map["status"]?.toString())
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatPaystackError(e)))
        }
    }

    override suspend fun verifyPayment(reference: String): Result<PaystackVerifyResult> {
        return try {
            val response = functions
                .getHttpsCallable("verifyPaystackTopUp")
                .call(mapOf("reference" to reference.trim().uppercase(Locale.US)))
                .await()
            val map = response.data as? Map<*, *>
                ?: return Result.failure(IllegalStateException("Unexpected verification response."))
            Result.success(
                PaystackVerifyResult(
                    status = PaystackOrderStatus.fromRaw(map["status"]?.toString()),
                    alreadyCredited = map["alreadyCredited"] == true,
                    coinsCredited = (map["coinsCredited"] as? Number)?.toLong() ?: 0L,
                    newBalance = (map["newBalance"] as? Number)?.toLong() ?: 0L,
                    message = map["message"]?.toString().orEmpty().ifBlank { "Payment status updated." }
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatPaystackError(e)))
        }
    }

    override suspend fun fetchRecentOrders(userId: String, limit: Long): Result<List<PaystackOrderRecord>> {
        if (userId.isBlank()) return Result.success(emptyList())
        return try {
            val snap = db.collection("users")
                .document(userId)
                .collection("paymentOrders")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(limit)
                .get(Source.SERVER)
                .await()
            val records = snap.documents.mapNotNull(::docToOrderRecord)
            Result.success(records)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun fetchAllOrdersForAdmin(limit: Long): Result<List<PaystackOrderRecord>> {
        return try {
            val snap = db.collectionGroup("paymentOrders")
                .limit(limit)
                .get(Source.SERVER)
                .await()
            val records = snap.documents
                .mapNotNull(::docToOrderRecord)
                .sortedByDescending { it.createdAtMillis }
            Result.success(records)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun lookupOrderByReference(reference: String): Result<PaystackOrderRecord?> {
        val cleaned = reference.trim().uppercase(Locale.US)
        if (cleaned.isBlank()) return Result.success(null)
        return try {
            val lookupSnap = db.collection("paymentRefs")
                .document(cleaned)
                .get(Source.SERVER)
                .await()
            val ownerUid = lookupSnap.getString("userId").orEmpty()
            if (ownerUid.isBlank()) return Result.success(null)
            val orderSnap = db.collection("users")
                .document(ownerUid)
                .collection("paymentOrders")
                .document(cleaned)
                .get(Source.SERVER)
                .await()
            if (!orderSnap.exists()) return Result.success(null)
            Result.success(docToOrderRecord(orderSnap))
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun docToOrderRecord(doc: com.google.firebase.firestore.DocumentSnapshot): PaystackOrderRecord? {
        val ref = doc.getString("reference").orEmpty().ifBlank { doc.id }
        if (ref.isBlank()) return null
        return PaystackOrderRecord(
            reference = ref,
            packTitle = doc.getString("packTitle").orEmpty().ifBlank { "OYA Pack" },
            coinsToCredit = doc.getLong("coinsToCredit") ?: 0L,
            amountKobo = doc.getLong("amountKobo") ?: 0L,
            currencyCode = doc.getString("currencyCode").orEmpty().ifBlank { "NGN" },
            channel = doc.getString("channel").orEmpty().ifBlank { "card" },
            status = PaystackOrderStatus.fromRaw(doc.getString("status")),
            authorizationUrl = doc.getString("authorizationUrl").orEmpty(),
            createdAtMillis = doc.getTimestamp("createdAt")?.toDate()?.time ?: 0L,
            userId = doc.getString("userId").orEmpty(),
            email = doc.getString("email").orEmpty(),
            paystackStatus = doc.getString("paystackStatus").orEmpty(),
            paystackTransactionId = doc.getString("paystackTransactionId").orEmpty()
        )
    }

    private fun formatPaystackError(error: Throwable): String {
        if (error is FirebaseFunctionsException) {
            return when (error.code) {
                FirebaseFunctionsException.Code.NOT_FOUND,
                FirebaseFunctionsException.Code.UNIMPLEMENTED ->
                    "Paystack server functions aren't deployed yet. Set PAYSTACK_SECRET_KEY and run 'firebase deploy --only functions'."
                FirebaseFunctionsException.Code.FAILED_PRECONDITION ->
                    error.message?.takeIf { it.isNotBlank() }
                        ?: "Paystack server secret is not configured yet."
                FirebaseFunctionsException.Code.UNAUTHENTICATED ->
                    "Please sign in with Google to top up coins."
                else -> error.message?.takeIf { it.isNotBlank() }
                    ?: "Could not reach Paystack server. Please try again."
            }
        }
        return error.message?.takeIf { it.isNotBlank() }
            ?: "Could not reach Paystack server. Check your internet connection."
    }
}

object OyaPaymentGatewayModule {
    fun create(context: Context): PaymentGatewayService {
        val db = FirebaseFirestore.getInstance(context.applicationContext.getString(R.string.firestore_database_id))
        return FirebasePaystackGatewayService(db = db)
    }

    val defaultPacks: List<CoinPack> = listOf(
        CoinPack("starter_100", "Starter Pack", 100L, 0L, 50_000L),
        CoinPack("popular_300", "Player Pack", 250L, 50L, 120_000L, badge = "POPULAR"),
        CoinPack("pro_650", "Pro Pack", 550L, 100L, 250_000L, badge = "+100 BONUS"),
        CoinPack("champ_1500", "Champion Pack", 1_200L, 300L, 500_000L, badge = "BEST VALUE")
    )
}
