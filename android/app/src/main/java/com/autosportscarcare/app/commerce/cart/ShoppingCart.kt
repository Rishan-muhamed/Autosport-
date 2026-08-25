package com.autosportscarcare.app.commerce.cart

import java.math.BigDecimal

data class ShoppingCart(
    val id: String,
    val checkoutUrl: String,
    val totalQuantity: Int,
    val totalAmount: BigDecimal,
    val currencyCode: String,
    val lines: List<ShoppingCartLine>,
)

data class ShoppingCartLine(
    val id: String,
    val quantity: Int,
    val merchandiseId: String,
    val productTitle: String,
    val variantTitle: String,
    val amount: BigDecimal,
    val currencyCode: String,
)
