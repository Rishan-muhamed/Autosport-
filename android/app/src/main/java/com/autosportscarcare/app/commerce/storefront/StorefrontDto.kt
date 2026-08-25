package com.autosportscarcare.app.commerce.storefront

import kotlinx.serialization.Serializable

@Serializable
data class GraphQLRequest(
    val query: String,
    val variables: Variables,
) {
    @Serializable data class Variables(val first: Int)
}

@Serializable
data class ProductsResponse(
    val data: DataContainer? = null,
    val errors: List<GraphQLError>? = null,
) {
    @Serializable data class DataContainer(val products: ProductConnection)
    @Serializable data class ProductConnection(val nodes: List<ProductNode>)
    @Serializable data class ProductNode(
        val id: String,
        val title: String,
        val handle: String,
        val tags: List<String>,
        val featuredImage: ImageNode? = null,
        val variants: VariantConnection,
    )
    @Serializable data class ImageNode(val url: String, val altText: String? = null)
    @Serializable data class VariantConnection(val nodes: List<VariantNode>)
    @Serializable data class VariantNode(
        val id: String,
        val title: String,
        val availableForSale: Boolean,
        val price: MoneyNode,
    )
    @Serializable data class MoneyNode(val amount: String, val currencyCode: String)
    @Serializable data class GraphQLError(val message: String)
}
