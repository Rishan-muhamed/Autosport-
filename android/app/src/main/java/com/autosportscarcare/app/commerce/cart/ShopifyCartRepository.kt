package com.autosportscarcare.app.commerce.cart

import com.autosportscarcare.app.commerce.storefront.StorefrontApi
import com.autosportscarcare.app.config.AppConfig
import java.math.BigDecimal
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Retrofit

interface CartRepository {
    suspend fun createCart(merchandiseId: String, quantity: Int = 1): ShoppingCart
    suspend fun cart(id: String): ShoppingCart?
    suspend fun addLine(cartId: String, merchandiseId: String, quantity: Int = 1): ShoppingCart
    suspend fun updateLine(cartId: String, lineId: String, quantity: Int): ShoppingCart
    suspend fun removeLine(cartId: String, lineId: String): ShoppingCart
}

class ShopifyCartRepository(
    private val api: StorefrontApi,
    private val token: String,
    private val json: Json = Json { ignoreUnknownKeys = false },
) : CartRepository {
    override suspend fun createCart(merchandiseId: String, quantity: Int): ShoppingCart {
        requireQuantity(quantity)
        val variables = buildJsonObject {
            put("input", buildJsonObject {
                put("lines", buildJsonArray {
                    add(buildJsonObject {
                        put("merchandiseId", merchandiseId)
                        put("quantity", quantity)
                    })
                })
            })
        }
        val response = execute(CART_CREATE, variables)
        val mutation = response.data?.cartCreate ?: throw CartStorefrontException.InvalidResponse
        validate(mutation.userErrors)
        return map(mutation.cart ?: throw CartStorefrontException.InvalidResponse)
    }

    override suspend fun cart(id: String): ShoppingCart? {
        val response = execute(CART_QUERY, buildJsonObject { put("id", id) })
        response.errors?.takeIf { it.isNotEmpty() }?.let {
            throw CartStorefrontException.GraphQLErrors(it.map(GraphQLError::message))
        }
        return response.data?.cart?.let(::map)
    }

    override suspend fun addLine(cartId: String, merchandiseId: String, quantity: Int): ShoppingCart {
        requireQuantity(quantity)
        val variables = buildJsonObject {
            put("cartId", cartId)
            put("lines", buildJsonArray {
                add(buildJsonObject {
                    put("merchandiseId", merchandiseId)
                    put("quantity", quantity)
                })
            })
        }
        return mutation(execute(CART_LINES_ADD, variables).data?.cartLinesAdd)
    }

    override suspend fun updateLine(cartId: String, lineId: String, quantity: Int): ShoppingCart {
        requireQuantity(quantity)
        val variables = buildJsonObject {
            put("cartId", cartId)
            put("lines", buildJsonArray {
                add(buildJsonObject {
                    put("id", lineId)
                    put("quantity", quantity)
                })
            })
        }
        return mutation(execute(CART_LINES_UPDATE, variables).data?.cartLinesUpdate)
    }

    override suspend fun removeLine(cartId: String, lineId: String): ShoppingCart {
        val variables = buildJsonObject {
            put("cartId", cartId)
            put("lineIds", buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive(lineId)) })
        }
        return mutation(execute(CART_LINES_REMOVE, variables).data?.cartLinesRemove)
    }

    private suspend fun execute(query: String, variables: JsonObject): CartResponse {
        val payload = CartGraphQLRequest(query, variables)
        val body = json.encodeToString(payload).toRequestBody(JSON_MEDIA_TYPE)
        val response = try {
            api.queryCart(token, body)
        } catch (error: Exception) {
            throw CartStorefrontException.TransportFailed(error)
        }
        if (!response.isSuccessful) throw CartStorefrontException.HttpStatus(response.code())
        val rawBody = response.body()?.string() ?: throw CartStorefrontException.InvalidResponse
        val decoded = try {
            json.decodeFromString<CartResponse>(rawBody)
        } catch (error: SerializationException) {
            throw CartStorefrontException.DecodingFailed(error)
        }
        decoded.errors?.takeIf { it.isNotEmpty() }?.let {
            throw CartStorefrontException.GraphQLErrors(it.map(GraphQLError::message))
        }
        return decoded
    }

    private fun mutation(result: CartMutation?): ShoppingCart {
        val resolved = result ?: throw CartStorefrontException.InvalidResponse
        validate(resolved.userErrors)
        return map(resolved.cart ?: throw CartStorefrontException.InvalidResponse)
    }

    private fun validate(errors: List<UserError>) {
        if (errors.isNotEmpty()) throw CartStorefrontException.UserErrors(errors.map(UserError::message))
    }

    private fun requireQuantity(quantity: Int) {
        if (quantity <= 0) throw CartStorefrontException.InvalidQuantity
    }

    private fun map(node: CartNode): ShoppingCart {
        val totalAmount = node.cost.totalAmount.amount.toBigDecimalOrNull()
            ?: throw CartStorefrontException.InvalidMoney(node.cost.totalAmount.amount)
        return ShoppingCart(
            id = node.id,
            checkoutUrl = node.checkoutUrl,
            totalQuantity = node.totalQuantity,
            totalAmount = totalAmount,
            currencyCode = node.cost.totalAmount.currencyCode,
            lines = node.lines.nodes.map { line ->
                val amount = line.cost.totalAmount.amount.toBigDecimalOrNull()
                    ?: throw CartStorefrontException.InvalidMoney(line.cost.totalAmount.amount)
                ShoppingCartLine(
                    id = line.id,
                    quantity = line.quantity,
                    merchandiseId = line.merchandise.id,
                    productTitle = line.merchandise.product.title,
                    variantTitle = line.merchandise.title,
                    amount = amount,
                    currencyCode = line.cost.totalAmount.currencyCode,
                )
            },
        )
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json".toMediaType()
        private val CART_FIELDS = """
          id
          checkoutUrl
          totalQuantity
          cost { totalAmount { amount currencyCode } }
          lines(first: 100) {
            nodes {
              id
              quantity
              merchandise {
                ... on ProductVariant { id title product { title } }
              }
              cost { totalAmount { amount currencyCode } }
            }
          }
        """.trimIndent()

        val CART_CREATE = """
            mutation CartCreate(${'$'}input: CartInput!) {
              cartCreate(input: ${'$'}input) {
                cart { $CART_FIELDS }
                userErrors { field message }
                warnings { code message }
              }
            }
        """.trimIndent()
        val CART_QUERY = """
            query Cart(${'$'}id: ID!) { cart(id: ${'$'}id) { $CART_FIELDS } }
        """.trimIndent()
        val CART_LINES_ADD = """
            mutation CartLinesAdd(${'$'}cartId: ID!, ${'$'}lines: [CartLineInput!]!) {
              cartLinesAdd(cartId: ${'$'}cartId, lines: ${'$'}lines) {
                cart { $CART_FIELDS }
                userErrors { field message }
                warnings { code message }
              }
            }
        """.trimIndent()
        val CART_LINES_UPDATE = """
            mutation CartLinesUpdate(${'$'}cartId: ID!, ${'$'}lines: [CartLineUpdateInput!]!) {
              cartLinesUpdate(cartId: ${'$'}cartId, lines: ${'$'}lines) {
                cart { $CART_FIELDS }
                userErrors { field message }
                warnings { code message }
              }
            }
        """.trimIndent()
        val CART_LINES_REMOVE = """
            mutation CartLinesRemove(${'$'}cartId: ID!, ${'$'}lineIds: [ID!]!) {
              cartLinesRemove(cartId: ${'$'}cartId, lineIds: ${'$'}lineIds) {
                cart { $CART_FIELDS }
                userErrors { field message }
                warnings { code message }
              }
            }
        """.trimIndent()

        fun create(
            config: AppConfig,
            client: OkHttpClient = OkHttpClient(),
            json: Json = Json { ignoreUnknownKeys = false },
        ): CartRepository {
            val api = Retrofit.Builder()
                .baseUrl(config.baseUrl)
                .client(client)
                .build()
                .create(StorefrontApi::class.java)
            return ShopifyCartRepository(api, config.storefrontToken, json)
        }
    }
}

@Serializable
private data class CartGraphQLRequest(val query: String, val variables: JsonObject)

@Serializable
private data class CartResponse(
    val data: CartData? = null,
    val errors: List<GraphQLError>? = null,
)

@Serializable
private data class CartData(
    val cart: CartNode? = null,
    val cartCreate: CartMutation? = null,
    val cartLinesAdd: CartMutation? = null,
    val cartLinesUpdate: CartMutation? = null,
    val cartLinesRemove: CartMutation? = null,
)

@Serializable
private data class CartMutation(
    val cart: CartNode? = null,
    val userErrors: List<UserError> = emptyList(),
    val warnings: List<CartWarning> = emptyList(),
)

@Serializable private data class UserError(val field: List<String>? = null, val message: String)
@Serializable private data class CartWarning(val code: String? = null, val message: String)
@Serializable private data class GraphQLError(val message: String)
@Serializable private data class CartNode(
    val id: String,
    val checkoutUrl: String,
    val totalQuantity: Int,
    val cost: CartCost,
    val lines: CartLineConnection,
)
@Serializable private data class CartLineConnection(val nodes: List<CartLineNode>)
@Serializable private data class CartLineNode(
    val id: String,
    val quantity: Int,
    val merchandise: MerchandiseNode,
    val cost: CartCost,
)
@Serializable private data class MerchandiseNode(val id: String, val title: String, val product: ProductNode)
@Serializable private data class ProductNode(val title: String)
@Serializable private data class CartCost(val totalAmount: MoneyNode)
@Serializable private data class MoneyNode(val amount: String, val currencyCode: String)

sealed class CartStorefrontException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    data object InvalidQuantity : CartStorefrontException("Cart quantity must be greater than zero.")
    data class HttpStatus(val status: Int) : CartStorefrontException("Shopify cart request failed with HTTP status $status.")
    data class GraphQLErrors(val messages: List<String>) : CartStorefrontException("Shopify returned a GraphQL error.")
    data class UserErrors(val messages: List<String>) : CartStorefrontException("Shopify could not update the cart.")
    data class InvalidMoney(val value: String) : CartStorefrontException("Shopify returned an invalid cart amount.")
    class TransportFailed(cause: Throwable) : CartStorefrontException("Unable to reach Shopify.", cause)
    class DecodingFailed(cause: Throwable) : CartStorefrontException("Unable to read Shopify cart data.", cause)
    data object InvalidResponse : CartStorefrontException("Shopify returned an invalid cart response.")
}
