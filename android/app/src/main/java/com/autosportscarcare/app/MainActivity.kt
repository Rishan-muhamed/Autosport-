package com.autosportscarcare.app

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.autosportscarcare.app.catalogue.CatalogueScreen
import com.autosportscarcare.app.catalogue.CatalogueViewModel
import com.autosportscarcare.app.commerce.cart.CartRepository
import com.autosportscarcare.app.commerce.cart.CartScreen
import com.autosportscarcare.app.commerce.cart.CartViewModel
import com.autosportscarcare.app.commerce.cart.SharedPreferencesCartIdStorage
import com.autosportscarcare.app.commerce.cart.ShopifyCartRepository
import com.autosportscarcare.app.commerce.storefront.ShopifyStorefrontRepository
import com.autosportscarcare.app.config.AppConfig
import com.shopify.checkoutsheetkit.CheckoutException
import com.shopify.checkoutsheetkit.DefaultCheckoutEventProcessor
import com.shopify.checkoutsheetkit.ShopifyCheckoutSheetKit
import com.shopify.checkoutsheetkit.lifecycleevents.CheckoutCompletedEvent

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                val configuration = runCatching(AppConfig::fromBuildConfig).getOrNull()
                if (configuration == null) {
                    androidx.compose.material3.Text("Shopify Storefront access must be configured before products can load.")
                } else {
                    val productRepository = remember(configuration) { ShopifyStorefrontRepository.create(configuration) }
                    val cartRepository = remember(configuration) { ShopifyCartRepository.create(configuration) }
                    val cartIdStorage = remember {
                        SharedPreferencesCartIdStorage(getSharedPreferences("commerce", MODE_PRIVATE))
                    }
                    val catalogueViewModel: CatalogueViewModel = viewModel(
                        factory = CatalogueViewModelFactory(productRepository),
                    )
                    val cartViewModel: CartViewModel = viewModel(
                        factory = CartViewModelFactory(cartRepository, cartIdStorage),
                    )
                    var screen by rememberSaveable { mutableStateOf(Screen.CATALOGUE) }
                    val checkoutProcessor = remember(cartViewModel) {
                        object : DefaultCheckoutEventProcessor(this@MainActivity) {
                            override fun onCheckoutCompleted(checkoutCompletedEvent: CheckoutCompletedEvent) {
                                runOnUiThread { cartViewModel.clearAfterCheckout() }
                            }

                            override fun onCheckoutCanceled() {
                                // Keep the Shopify cart so the buyer can continue later.
                            }

                            override fun onCheckoutFailed(error: CheckoutException) {
                                runOnUiThread {
                                    Toast.makeText(
                                        this@MainActivity,
                                        "Shopify checkout could not be opened. Your cart has been kept.",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            }
                        }
                    }

                    when (screen) {
                        Screen.CATALOGUE -> CatalogueScreen(
                            viewModel = catalogueViewModel,
                            onBuy = cartViewModel::add,
                            onQuote = {
                                Toast.makeText(
                                    this@MainActivity,
                                    "Quotation submission is not enabled in this build yet.",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            },
                            onOpenCart = { screen = Screen.CART },
                        )
                        Screen.CART -> CartScreen(
                            viewModel = cartViewModel,
                            onBack = { screen = Screen.CATALOGUE },
                            onCheckout = { checkoutUrl ->
                                ShopifyCheckoutSheetKit.present(
                                    checkoutUrl,
                                    this@MainActivity,
                                    checkoutProcessor,
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

private enum class Screen { CATALOGUE, CART }

private class CatalogueViewModelFactory(
    private val repository: com.autosportscarcare.app.commerce.storefront.StorefrontRepository,
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(CatalogueViewModel::class.java))
        @Suppress("UNCHECKED_CAST")
        return CatalogueViewModel(repository) as T
    }
}

private class CartViewModelFactory(
    private val repository: CartRepository,
    private val storage: com.autosportscarcare.app.commerce.cart.CartIdStorage,
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(CartViewModel::class.java))
        @Suppress("UNCHECKED_CAST")
        return CartViewModel(repository, storage) as T
    }
}
