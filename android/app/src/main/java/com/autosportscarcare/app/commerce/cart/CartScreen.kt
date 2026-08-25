package com.autosportscarcare.app.commerce.cart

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

@Composable
fun CartScreen(
    viewModel: CartViewModel,
    onBack: () -> Unit,
    onCheckout: (String) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        if (state is CartUiState.Idle) viewModel.restore()
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(onClick = onBack) { Text("Back") }
            Text(
                "Cart",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
        Spacer(Modifier.height(12.dp))

        when (val current = state) {
            CartUiState.Idle, CartUiState.Loading -> Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) { CircularProgressIndicator() }
            CartUiState.Empty -> Text("Your cart is empty.", modifier = Modifier.padding(top = 24.dp))
            is CartUiState.Failed -> Column(modifier = Modifier.padding(top = 24.dp)) {
                Text(current.message)
                Button(onClick = viewModel::restore, modifier = Modifier.padding(top = 12.dp)) { Text("Retry") }
            }
            is CartUiState.Loaded -> CartContents(
                cart = current.cart,
                onDecrease = { viewModel.update(it, it.quantity - 1) },
                onIncrease = { viewModel.update(it, it.quantity + 1) },
                onRemove = viewModel::remove,
                onCheckout = { onCheckout(current.cart.checkoutUrl) },
            )
        }
    }
}

@Composable
private fun CartContents(
    cart: ShoppingCart,
    onDecrease: (ShoppingCartLine) -> Unit,
    onIncrease: (ShoppingCartLine) -> Unit,
    onRemove: (ShoppingCartLine) -> Unit,
    onCheckout: () -> Unit,
) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(cart.lines, key = ShoppingCartLine::id) { line ->
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                Text(line.productTitle, style = MaterialTheme.typography.titleMedium)
                if (line.variantTitle != "Default Title" && line.variantTitle != "Default") {
                    Text(line.variantTitle, style = MaterialTheme.typography.bodyMedium)
                }
                Text("${line.currencyCode} ${line.amount.toPlainString()}")
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(onClick = { onDecrease(line) }) { Text("−") }
                    Text("${line.quantity}", modifier = Modifier.padding(horizontal = 12.dp))
                    OutlinedButton(onClick = { onIncrease(line) }) { Text("+") }
                    Spacer(modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = { onRemove(line) }) { Text("Remove") }
                }
            }
        }
        item {
            Spacer(Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                Text("Total", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    "${cart.currencyCode} ${cart.totalAmount.toPlainString()}",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Button(
                onClick = onCheckout,
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            ) { Text("Checkout") }
        }
    }
}
