package com.autosportscarcare.app.commerce.cart

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.autosportscarcare.app.commerce.model.Product
import com.autosportscarcare.app.commerce.policy.ProductAction
import com.autosportscarcare.app.commerce.policy.ProductActionPolicy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface CartUiState {
    data object Idle : CartUiState
    data object Loading : CartUiState
    data object Empty : CartUiState
    data class Loaded(val cart: ShoppingCart) : CartUiState
    data class Failed(val message: String) : CartUiState
}

class CartViewModel(
    private val repository: CartRepository,
    private val idStorage: CartIdStorage,
) : ViewModel() {
    private val _state = MutableStateFlow<CartUiState>(CartUiState.Idle)
    val state: StateFlow<CartUiState> = _state.asStateFlow()

    fun restore() {
        val id = idStorage.cartId
        if (id == null) {
            _state.value = CartUiState.Empty
            return
        }
        _state.value = CartUiState.Loading
        viewModelScope.launch {
            _state.value = try {
                val cart = repository.cart(id)
                if (cart == null) {
                    idStorage.cartId = null
                    CartUiState.Empty
                } else {
                    apply(cart)
                }
            } catch (_: Exception) {
                CartUiState.Failed("Unable to load your cart. Please try again.")
            }
        }
    }

    fun add(product: Product) {
        val action = ProductActionPolicy.resolve(
            price = product.variant.price,
            availableForSale = product.variant.availableForSale,
            tags = product.tags,
        )
        if (action != ProductAction.BUY) return

        _state.value = CartUiState.Loading
        viewModelScope.launch {
            _state.value = try {
                val cartId = idStorage.cartId
                val cart = if (cartId == null) {
                    repository.createCart(product.variant.id, 1)
                } else {
                    repository.addLine(cartId, product.variant.id, 1)
                }
                apply(cart)
            } catch (_: Exception) {
                CartUiState.Failed("Unable to update your cart. Please try again.")
            }
        }
    }

    fun update(line: ShoppingCartLine, quantity: Int) {
        if (quantity <= 0) {
            remove(line)
            return
        }
        val cartId = idStorage.cartId ?: run {
            _state.value = CartUiState.Empty
            return
        }
        _state.value = CartUiState.Loading
        viewModelScope.launch {
            _state.value = try {
                apply(repository.updateLine(cartId, line.id, quantity))
            } catch (_: Exception) {
                CartUiState.Failed("Unable to update the quantity. Please try again.")
            }
        }
    }

    fun remove(line: ShoppingCartLine) {
        val cartId = idStorage.cartId ?: run {
            _state.value = CartUiState.Empty
            return
        }
        _state.value = CartUiState.Loading
        viewModelScope.launch {
            _state.value = try {
                apply(repository.removeLine(cartId, line.id))
            } catch (_: Exception) {
                CartUiState.Failed("Unable to remove the item. Please try again.")
            }
        }
    }

    fun clearAfterCheckout() {
        idStorage.cartId = null
        _state.value = CartUiState.Empty
    }

    private fun apply(cart: ShoppingCart): CartUiState {
        return if (cart.totalQuantity == 0) {
            idStorage.cartId = null
            CartUiState.Empty
        } else {
            idStorage.cartId = cart.id
            CartUiState.Loaded(cart)
        }
    }
}
