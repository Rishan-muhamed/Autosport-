package com.autosportscarcare.app.catalogue

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.autosportscarcare.app.commerce.model.Product
import com.autosportscarcare.app.commerce.policy.ProductAction
import com.autosportscarcare.app.commerce.policy.ProductActionPolicy

@Composable
fun CatalogueScreen(
    viewModel: CatalogueViewModel,
    onBuy: (Product) -> Unit = {},
    onQuote: (Product) -> Unit = {},
    onOpenCart: () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.load() }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("AUTO SPORTS CAR CARE", style = MaterialTheme.typography.headlineSmall)
            Spacer(modifier = Modifier.weight(1f))
            OutlinedButton(onClick = onOpenCart) { Text("Cart") }
        }
        Spacer(Modifier.height(8.dp))
        when (val current = state) {
            CatalogueUiState.Loading -> Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) { CircularProgressIndicator() }
            CatalogueUiState.Empty -> Text("No products available.", modifier = Modifier.padding(top = 24.dp))
            is CatalogueUiState.Failed -> Column(modifier = Modifier.padding(top = 24.dp)) {
                Text(current.message)
                Button(onClick = viewModel::load, modifier = Modifier.padding(top = 12.dp)) { Text("Retry") }
            }
            is CatalogueUiState.Loaded -> LazyColumn(modifier = Modifier.fillMaxSize().padding(top = 12.dp)) {
                items(current.products, key = Product::id) { product ->
                    ProductRow(product = product, onBuy = { onBuy(product) }, onQuote = { onQuote(product) })
                }
            }
        }
    }
}

@Composable
private fun ProductRow(product: Product, onBuy: () -> Unit, onQuote: () -> Unit) {
    val action = ProductActionPolicy.resolve(product.variant.price, product.variant.availableForSale, product.tags)
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(product.title, style = MaterialTheme.typography.titleMedium)
            Text("${product.variant.currencyCode} ${product.variant.price.toPlainString()}", style = MaterialTheme.typography.bodyMedium)
        }
        when (action) {
            ProductAction.BUY -> Button(onClick = onBuy) { Text("Add to Cart") }
            ProductAction.QUOTE -> OutlinedButton(onClick = onQuote) { Text("Request Quotation") }
            ProductAction.UNAVAILABLE -> OutlinedButton(onClick = {}, enabled = false) { Text("Unavailable") }
        }
    }
}
