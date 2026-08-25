package com.autosportscarcare.app.commerce.cart

import com.autosportscarcare.app.commerce.storefront.StorefrontApi
import java.util.UUID
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit

class ShopifyCartRepositoryTest {
    private lateinit var server: MockWebServer

    @Before fun setUp() { server = MockWebServer(); server.start() }
    @After fun tearDown() { server.shutdown() }

    @Test
    fun createCartSendsVariantAndPreservesSecretCartId() = runTest {
        server.enqueue(jsonResponse(cartCreateBody))
        val cart = repository().createCart("gid://shopify/ProductVariant/1", 2)
        val request = server.takeRequest()
        val body = request.body.readUtf8()
        assert(body.contains("gid://shopify/ProductVariant/1"))
        assert(body.contains("\"quantity\":2"))
        assertEquals("gid://shopify/Cart/1?key=secret-cart-key", cart.id)
        assertEquals("https://example.myshopify.com/checkouts/cn/abc", cart.checkoutUrl)
        assertEquals(2, cart.totalQuantity)
    }

    @Test
    fun cartQuerySendsCompleteIdIncludingKey() = runTest {
        val fullId = "gid://shopify/Cart/1?key=secret-cart-key"
        server.enqueue(jsonResponse(cartQueryBody))
        val cart = repository().cart(fullId)
        val body = server.takeRequest().body.readUtf8()
        assert(body.contains(fullId.replace("?", "?")))
        assertEquals(fullId, cart?.id)
    }

    @Test(expected = CartStorefrontException.UserErrors::class)
    fun createCartRejectsShopifyUserErrors() = runTest {
        server.enqueue(jsonResponse("""{"data":{"cartCreate":{"cart":null,"userErrors":[{"field":["input","lines"],"message":"Invalid merchandise"}],"warnings":[]}}}"""))
        repository().createCart("bad", 1)
    }

    @Test
    fun cartIdStorePreservesCompleteId() {
        val storage = InMemoryCartIdStorage()
        val fullId = "gid://shopify/Cart/1?key=secret-cart-key"
        storage.cartId = fullId
        assertEquals(fullId, storage.cartId)
        storage.cartId = null
        assertNull(storage.cartId)
    }

    private fun repository(): ShopifyCartRepository {
        val api = Retrofit.Builder()
            .baseUrl(server.url("/api/2026-07/"))
            .client(OkHttpClient())
            .build()
            .create(StorefrontApi::class.java)
        return ShopifyCartRepository(api, "test-token", Json { ignoreUnknownKeys = false })
    }

    private fun jsonResponse(body: String) = MockResponse()
        .setResponseCode(200)
        .setHeader("Content-Type", "application/json")
        .setBody(body)

    private class InMemoryCartIdStorage : CartIdStorage {
        override var cartId: String? = null
    }

    private val cartCreateBody = """{"data":{"cartCreate":{"cart":{"id":"gid://shopify/Cart/1?key=secret-cart-key","checkoutUrl":"https://example.myshopify.com/checkouts/cn/abc","totalQuantity":2,"cost":{"totalAmount":{"amount":"150.00","currencyCode":"AED"}},"lines":{"nodes":[]}},"userErrors":[],"warnings":[]}}}"""
    private val cartQueryBody = """{"data":{"cart":{"id":"gid://shopify/Cart/1?key=secret-cart-key","checkoutUrl":"https://example.myshopify.com/checkouts/cn/abc","totalQuantity":0,"cost":{"totalAmount":{"amount":"0.00","currencyCode":"AED"}},"lines":{"nodes":[]}}}}"""
}
