package com.autosportscarcare.app.commerce.storefront

import com.autosportscarcare.app.commerce.model.Product
import com.autosportscarcare.app.commerce.model.ProductVariant
import com.autosportscarcare.app.config.AppConfig
import java.math.BigDecimal
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Retrofit

interface StorefrontRepository {
    suspend fun products(first: Int = 20): List<Product>
}

class ShopifyStorefrontRepository(
    private val api: StorefrontApi,
    private val token: String,
    private val json: Json = Json { ignoreUnknownKeys = false },
) : StorefrontRepository {
    override suspend fun products(first: Int): List<Product> {
        if (first <= 0) return emptyList()
        val payload = GraphQLRequest(PRODUCTS_QUERY, GraphQLRequest.Variables(first))
        val requestBody = json.encodeToString(payload).toRequestBody(JSON_MEDIA_TYPE)
        val response = try {
            api.queryProducts(token, requestBody)
        } catch (error: Exception) {
            throw StorefrontException.TransportFailed(error)
        }

        if (!response.isSuccessful) {
            throw StorefrontException.HttpStatus(response.code())
        }
        val rawBody = response.body()?.string() ?: throw StorefrontException.InvalidResponse
        val decoded = try {
            json.decodeFromString<ProductsResponse>(rawBody)
        } catch (error: SerializationException) {
            throw StorefrontException.DecodingFailed(error)
        }

        decoded.errors?.takeIf { it.isNotEmpty() }?.let {
            throw StorefrontException.GraphQLErrors(it.map(ProductsResponse.GraphQLError::message))
        }
        val nodes = decoded.data?.products?.nodes ?: throw StorefrontException.InvalidResponse
        return nodes.map(::mapProduct)
    }

    private fun mapProduct(node: ProductsResponse.ProductNode): Product {
        val variant = node.variants.nodes.firstOrNull()
            ?: throw StorefrontException.MissingUsableVariant(node.id)
        val price = try {
            BigDecimal(variant.price.amount)
        } catch (error: NumberFormatException) {
            throw StorefrontException.InvalidPrice(node.id, variant.price.amount)
        }
        return Product(
            id = node.id,
            title = node.title,
            handle = node.handle,
            tags = node.tags.toSet(),
            imageUrl = node.featuredImage?.url,
            variant = ProductVariant(
                id = variant.id,
                title = variant.title,
                price = price,
                currencyCode = variant.price.currencyCode,
                availableForSale = variant.availableForSale,
            ),
        )
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json".toMediaType()
        val PRODUCTS_QUERY = """query Products(${'$'}first: Int!) {
  products(first: ${'$'}first) {
    nodes {
      id
      title
      handle
      tags
      featuredImage { url altText }
      variants(first: 20) {
        nodes {
          id
          title
          availableForSale
          price { amount currencyCode }
        }
      }
    }
  }
}"""

        fun create(
            config: AppConfig,
            client: OkHttpClient = OkHttpClient(),
            json: Json = Json { ignoreUnknownKeys = false },
        ): StorefrontRepository {
            val api = Retrofit.Builder()
                .baseUrl(config.baseUrl)
                .client(client)
                .build()
                .create(StorefrontApi::class.java)
            return ShopifyStorefrontRepository(api, config.storefrontToken, json)
        }
    }
}

sealed class StorefrontException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class HttpStatus(val status: Int) : StorefrontException("Shopify request failed with HTTP status $status.")
    class GraphQLErrors(val messages: List<String>) : StorefrontException("Shopify returned a GraphQL error.")
    class MissingUsableVariant(val productId: String) : StorefrontException("A product has no usable variant.")
    class InvalidPrice(val productId: String, val value: String) : StorefrontException("A product has an invalid price.")
    class TransportFailed(cause: Throwable) : StorefrontException("Unable to reach Shopify.", cause)
    class DecodingFailed(cause: Throwable) : StorefrontException("Unable to read Shopify product data.", cause)
    data object InvalidResponse : StorefrontException("Shopify returned an invalid response.")
}
