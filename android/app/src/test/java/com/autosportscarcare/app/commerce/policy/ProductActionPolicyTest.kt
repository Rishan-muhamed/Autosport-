package com.autosportscarcare.app.commerce.policy

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Test

class ProductActionPolicyTest {
    @Test fun positiveAvailableProductIsBuyable() {
        assertEquals(ProductAction.BUY, ProductActionPolicy.resolve(BigDecimal("75.00"), true, emptySet()))
    }
    @Test fun zeroPriceRoutesToQuote() {
        assertEquals(ProductAction.QUOTE, ProductActionPolicy.resolve(BigDecimal.ZERO, true, emptySet()))
    }
    @Test fun quoteOnlyTagOverridesPositivePrice() {
        assertEquals(ProductAction.QUOTE, ProductActionPolicy.resolve(BigDecimal("350.00"), true, setOf("APP_QUOTE_ONLY")))
    }
    @Test fun soldOutPositivePriceIsUnavailable() {
        assertEquals(ProductAction.UNAVAILABLE, ProductActionPolicy.resolve(BigDecimal("65.00"), false, emptySet()))
    }
}
