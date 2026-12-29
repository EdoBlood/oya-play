package com.example

import com.example.wallet.OyaPaymentGatewayModule
import com.example.wallet.PaymentChannel
import com.example.wallet.PaystackOrderStatus
import com.example.wallet.PaystackSecurity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentGatewayModuleTest {

    @Test
    fun paystackUrlAllowlistAcceptsOnlyHttpsPaystackHosts() {
        assertTrue(PaystackSecurity.isSafePaystackCheckoutUrl("https://checkout.paystack.com/abc123"))
        assertTrue(PaystackSecurity.isSafePaystackCheckoutUrl("https://standard.paystack.co/close"))

        assertFalse(PaystackSecurity.isSafePaystackCheckoutUrl("http://checkout.paystack.com/abc123"))
        assertFalse(PaystackSecurity.isSafePaystackCheckoutUrl("javascript:alert(1)"))
        assertFalse(PaystackSecurity.isSafePaystackCheckoutUrl("https://checkout.paystack.com.evil.example/pay"))
        assertFalse(PaystackSecurity.isSafePaystackCheckoutUrl("https://example.com/pay"))
        assertFalse(PaystackSecurity.isSafePaystackCheckoutUrl(""))
    }

    @Test
    fun coinPacksAndChannelsMatchServerCatalog() {
        val packs = OyaPaymentGatewayModule.defaultPacks
        assertEquals(4, packs.size)
        assertEquals(50_000L, packs[0].amountKobo)
        assertEquals(100L, packs[0].totalCoins)
        assertEquals("₦500", packs[0].formattedPrice)
        assertEquals(1_500L, packs[3].totalCoins)
        assertEquals("₦5,000", packs[3].formattedPrice)

        assertEquals(listOf("card", "bank_transfer", "ussd"), PaymentChannel.entries.map { it.key })
        assertEquals(PaystackOrderStatus.CREDITED, PaystackOrderStatus.fromRaw("credited"))
        assertEquals(PaystackOrderStatus.PENDING, PaystackOrderStatus.fromRaw("unknown"))
    }
}
