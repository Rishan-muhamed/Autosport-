package com.autosportscarcare.app.commerce.policy

import java.math.BigDecimal

object ProductActionPolicy {
    private const val QUOTE_ONLY_TAG = "APP_QUOTE_ONLY"

    fun resolve(
        price: BigDecimal,
        availableForSale: Boolean,
        tags: Set<String>,
    ): ProductAction = when {
        QUOTE_ONLY_TAG in tags || price <= BigDecimal.ZERO -> ProductAction.QUOTE
        !availableForSale -> ProductAction.UNAVAILABLE
        else -> ProductAction.BUY
    }
}
