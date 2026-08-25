package com.autosportscarcare.app.commerce.cart

import com.autosportscarcare.app.commerce.model.Product
import com.autosportscarcare.app.commerce.model.ProductVariant
import java.math.BigDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.test.runCurrent
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CartViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() { Dispatchers.setMain(dispatcher) }
    @After fun tearDown() { Dispatchers.resetMain() }

    @Test
    fun quoteOnlyProductNeverCallsRepository() = runTest(dispatcher) {
        val repository = CartRepositorySpy()
        val storage = InMemoryCartIdStorage()
        val viewModel = CartViewModel(repository, storage)

        viewModel.add(product(price = "0.00", available = true))
        runCurrent()

        assertEquals(0, repository.createCalls)
        assertEquals(0, repository.addCalls)
    }

    @Test
    fun firstBuyCreatesCartAndPersistsCompleteId() = runTest(dispatcher) {
        val repository = CartRepositorySpy()
        val storage = InMemoryCartIdStorage()
        val viewModel = CartViewModel(repository, storage)

        viewModel.add(product(price = "75.00", available = true))
        runCurrent()

        assertEquals(1, repository.createCalls)
        assertEquals(repository.cartValue.id, storage.cartId)
        assertEquals(CartUiState.Loaded(repository.cartValue), viewModel.state.value)
    }

    @Test
    fun existingCartAddsLineInsteadOfCreatingNewCart() = runTest(dispatcher) {
        val repository = CartRepositorySpy()
        val storage = InMemoryCartIdStorage().apply { cartId = repository.cartValue.id }
        val viewModel = CartViewModel(repository, storage)

        viewModel.add(product(price = "75.00", available = true))
        runCurrent()

        assertEquals(0, repository.createCalls)
        assertEquals(1, repository.addCalls)
        assertEquals(repository.cartValue.id, repository.lastCartId)
    }

    private fun product(price: String, available: Boolean) = Product(
        id = "gid://shopify/Product/1",
        title = "Product",
        handle = "product",
        tags = emptySet(),
        imageUrl = null,
        variant = ProductVariant(
            id = "gid://shopify/ProductVariant/1",
            title = "Default",
            price = BigDecimal(price),
            currencyCode = "AED",
            availableForSale = available,
        ),
    )
}

private class InMemoryCartIdStorage : CartIdStorage {
    override var cartId: String? = null
}

private class CartRepositorySpy : CartRepository {
    var createCalls = 0
    var addCalls = 0
    var lastCartId: String? = null
    val cartValue = ShoppingCart(
        id = "gid://shopify/Cart/1?key=secret-cart-key",
        checkoutUrl = "https://example.myshopify.com/checkouts/cn/abc",
        totalQuantity = 1,
        totalAmount = BigDecimal("75.00"),
        currencyCode = "AED",
        lines = emptyList(),
    )

    override suspend fun createCart(merchandiseId: String, quantity: Int): ShoppingCart {
        createCalls += 1
        return cartValue
    }
    override suspend fun cart(id: String): ShoppingCart? = cartValue
    override suspend fun addLine(cartId: String, merchandiseId: String, quantity: Int): ShoppingCart {
        addCalls += 1
        lastCartId = cartId
        return cartValue
    }
    override suspend fun updateLine(cartId: String, lineId: String, quantity: Int): ShoppingCart = cartValue
    override suspend fun removeLine(cartId: String, lineId: String): ShoppingCart = cartValue
}
