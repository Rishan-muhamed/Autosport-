package com.autosportscarcare.app.commerce.storefront

import java.math.BigDecimal
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit

class StorefrontRepositoryTest {
    private lateinit var server: MockWebServer

    @Before fun setUp() { server = MockWebServer(); server.start() }
    @After fun tearDown() { server.shutdown() }

    @Test
    fun productsBuildsExpectedRequest() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json").setBody(successBody))
        val repository = makeRepository()
        repository.products(20)
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/2026-07/graphql.json", request.path)
        assertEquals("application/json; charset=utf-8", request.getHeader("Content-Type"))
        assertEquals("test-token", request.getHeader("X-Shopify-Storefront-Access-Token"))
        assertTrue(request.body.readUtf8().contains("\"first\":20"))
    }

    @Test
    fun productsMapsShopifyResponse() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json").setBody(successBody))
        val product = makeRepository().products(20).single()
        assertEquals("gid://shopify/Product/1", product.id)
        assertEquals("Sample Product", product.title)
        assertEquals("sample-product", product.handle)
        assertEquals(setOf("APP_QUOTE_ONLY"), product.tags)
        assertEquals("https://cdn.shopify.com/sample.jpg", product.imageUrl)
        assertEquals(BigDecimal("75.00"), product.variant.price)
        assertEquals("AED", product.variant.currencyCode)
        assertTrue(product.variant.availableForSale)
    }

    @Test(expected = StorefrontException.GraphQLErrors::class)
    fun productsRejectsGraphQLErrors() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json").setBody("""{"errors":[{"message":"Denied"}]}"""))
        makeRepository().products(20)
    }

    @Test(expected = StorefrontException.InvalidPrice::class)
    fun productsRejectsMalformedPrice() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json").setBody(successBody.replace("75.00", "not-a-price")))
        makeRepository().products(20)
    }

    private fun makeRepository(): StorefrontRepository {
        val retrofit = Retrofit.Builder().baseUrl(server.url("/api/2026-07/")).client(OkHttpClient()).build()
        return ShopifyStorefrontRepository(
            api = retrofit.create(StorefrontApi::class.java),
            token = "test-token",
            json = Json { ignoreUnknownKeys = false },
        )
    }

    private val successBody = """
        {"data":{"products":{"nodes":[{"id":"gid://shopify/Product/1","title":"Sample Product","handle":"sample-product","tags":["APP_QUOTE_ONLY"],"featuredImage":{"url":"https://cdn.shopify.com/sample.jpg","altText":"Sample Product"},"variants":{"nodes":[{"id":"gid://shopify/ProductVariant/1","title":"Default","availableForSale":true,"price":{"amount":"75.00","currencyCode":"AED"}}]}}]}}}
    """.trimIndent()
}
