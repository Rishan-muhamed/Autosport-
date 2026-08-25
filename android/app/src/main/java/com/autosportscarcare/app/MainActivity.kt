package com.autosportscarcare.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.autosportscarcare.app.catalogue.CatalogueScreen
import com.autosportscarcare.app.catalogue.CatalogueViewModel
import com.autosportscarcare.app.commerce.storefront.ShopifyStorefrontRepository
import com.autosportscarcare.app.config.AppConfig

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                val configuration = runCatching(AppConfig::fromBuildConfig).getOrNull()
                if (configuration == null) {
                    androidx.compose.material3.Text("Shopify Storefront access must be configured before products can load.")
                } else {
                    val repository = ShopifyStorefrontRepository.create(configuration)
                    val catalogueViewModel: CatalogueViewModel = viewModel(factory = CatalogueViewModelFactory(repository))
                    CatalogueScreen(viewModel = catalogueViewModel)
                }
            }
        }
    }
}

private class CatalogueViewModelFactory(
    private val repository: com.autosportscarcare.app.commerce.storefront.StorefrontRepository,
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(CatalogueViewModel::class.java))
        @Suppress("UNCHECKED_CAST")
        return CatalogueViewModel(repository) as T
    }
}
