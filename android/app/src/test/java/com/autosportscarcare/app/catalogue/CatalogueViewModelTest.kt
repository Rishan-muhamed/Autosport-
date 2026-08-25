package com.autosportscarcare.app.catalogue

import com.autosportscarcare.app.commerce.model.Product
import com.autosportscarcare.app.commerce.model.ProductVariant
import com.autosportscarcare.app.commerce.storefront.StorefrontRepository
import java.math.BigDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CatalogueViewModelTest {
    private val dispatcher: TestDispatcher = StandardTestDispatcher()

    @Before fun setUp() { Dispatchers.setMain(dispatcher) }
    @After fun tearDown() { Dispatchers.resetMain() }

    @Test
    fun repositoryProductsTransitionToLoaded() = runTest(dispatcher) {
        val product = sampleProduct()
        val model = CatalogueViewModel(FakeRepository(Result.success(listOf(product))))
        model.load()
        advanceUntilIdle()
        assertEquals(CatalogueUiState.Loaded(listOf(product)), model.state.value)
    }

    @Test
    fun emptyRepositoryTransitionsToEmpty() = runTest(dispatcher) {
        val model = CatalogueViewModel(FakeRepository(Result.success(emptyList())))
        model.load()
        advanceUntilIdle()
        assertEquals(CatalogueUiState.Empty, model.state.value)
    }

    @Test
    fun repositoryErrorTransitionsToFailed() = runTest(dispatcher) {
        val model = CatalogueViewModel(FakeRepository(Result.failure(IllegalStateException("secret detail"))))
        model.load()
        advanceUntilIdle()
        val state = model.state.value
        assertTrue(state is CatalogueUiState.Failed)
        val failed = state as CatalogueUiState.Failed
        assertTrue(failed.message.isNotBlank())
        assertTrue(!failed.message.contains("secret detail"))
    }

    private fun sampleProduct() = Product(
        id = "p1",
        title = "Product",
        handle = "product",
        tags = emptySet(),
        imageUrl = null,
        variant = ProductVariant("v1", "Default", BigDecimal("10.00"), "AED", true),
    )

    private class FakeRepository(private val result: Result<List<Product>>) : StorefrontRepository {
        override suspend fun products(first: Int): List<Product> = result.getOrThrow()
    }
}
