package com.autosportscarcare.app.catalogue

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.autosportscarcare.app.commerce.model.Product
import com.autosportscarcare.app.commerce.storefront.StorefrontRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface CatalogueUiState {
    data object Loading : CatalogueUiState
    data class Loaded(val products: List<Product>) : CatalogueUiState
    data object Empty : CatalogueUiState
    data class Failed(val message: String) : CatalogueUiState
}

class CatalogueViewModel(private val repository: StorefrontRepository) : ViewModel() {
    private val _state = MutableStateFlow<CatalogueUiState>(CatalogueUiState.Loading)
    val state: StateFlow<CatalogueUiState> = _state.asStateFlow()

    fun load() {
        _state.value = CatalogueUiState.Loading
        viewModelScope.launch {
            _state.value = try {
                val products = repository.products(20)
                if (products.isEmpty()) CatalogueUiState.Empty else CatalogueUiState.Loaded(products)
            } catch (_: Exception) {
                CatalogueUiState.Failed("Unable to load products. Please try again.")
            }
        }
    }
}
