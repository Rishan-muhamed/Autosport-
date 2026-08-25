package com.autosportscarcare.app.config

import com.autosportscarcare.app.BuildConfig

class AppConfig(
    val shopDomain: String,
    val apiVersion: String,
    val storefrontToken: String,
) {
    init {
        require(shopDomain.isNotBlank() && "://" !in shopDomain && "/" !in shopDomain) {
            "Shopify store domain is not configured correctly."
        }
        require(apiVersion.isNotBlank()) { "Shopify API version is not configured." }
        require(storefrontToken.isNotBlank()) { "Shopify Storefront access is not configured." }
    }

    val baseUrl: String get() = "https://$shopDomain/api/$apiVersion/"

    companion object {
        fun fromBuildConfig(): AppConfig = AppConfig(
            shopDomain = BuildConfig.SHOPIFY_DOMAIN,
            apiVersion = BuildConfig.SHOPIFY_API_VERSION,
            storefrontToken = BuildConfig.SHOPIFY_STOREFRONT_TOKEN,
        )
    }
}
