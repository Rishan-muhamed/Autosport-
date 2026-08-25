package com.autosportscarcare.app.commerce.model

import java.math.BigDecimal

data class Product(
    val id: String,
    val title: String,
    val handle: String,
    val tags: Set<String>,
    val imageUrl: String?,
    val variant: ProductVariant,
)

data class ProductVariant(
    val id: String,
    val title: String,
    val price: BigDecimal,
    val currencyCode: String,
    val availableForSale: Boolean,
)
