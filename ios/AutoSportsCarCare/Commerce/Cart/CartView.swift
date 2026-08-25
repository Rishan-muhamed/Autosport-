import SwiftUI
import ShopifyCheckoutSheetKit

struct CartView: View {
    let viewModel: CartViewModel
    @State private var checkoutPresented = false
    @State private var checkoutFailed = false

    var body: some View {
        Group {
            switch viewModel.state {
            case .idle, .loading:
                ProgressView("Loading cart…")
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            case .empty:
                ContentUnavailableView("Your cart is empty", systemImage: "cart")
            case .failed(let message):
                ContentUnavailableView {
                    Label("Unable to load cart", systemImage: "exclamationmark.triangle")
                } description: {
                    Text(message)
                } actions: {
                    Button("Retry") { Task { await viewModel.restore() } }
                }
            case .loaded(let cart):
                List {
                    Section {
                        ForEach(cart.lines) { line in
                            CartLineRow(line: line, viewModel: viewModel)
                        }
                    }
                    Section {
                        HStack {
                            Text("Total")
                            Spacer()
                            Text(money(cart.totalAmount, currency: cart.currencyCode))
                                .fontWeight(.semibold)
                        }
                        Button("Checkout") {
                            checkoutPresented = true
                        }
                        .frame(maxWidth: .infinity)
                    }
                }
            }
        }
        .navigationTitle("Cart")
        .task {
            if case .idle = viewModel.state {
                await viewModel.restore()
            }
        }
        .sheet(isPresented: $checkoutPresented) {
            if let cart = viewModel.cart {
                CheckoutSheet(checkout: cart.checkoutURL)
                    .title("Checkout")
                    .onCancel {
                        checkoutPresented = false
                    }
                    .onComplete { _ in
                        viewModel.clearAfterCheckout()
                        checkoutPresented = false
                    }
                    .onFail { _ in
                        checkoutFailed = true
                        checkoutPresented = false
                    }
                    .ignoresSafeArea()
            }
        }
        .alert("Checkout unavailable", isPresented: $checkoutFailed) {
            Button("OK", role: .cancel) {}
        } message: {
            Text("Shopify checkout could not be opened. Your cart has been kept so you can try again.")
        }
    }

    private func money(_ amount: Decimal, currency: String) -> String {
        "\(currency) \(NSDecimalNumber(decimal: amount).stringValue)"
    }
}

private struct CartLineRow: View {
    let line: ShoppingCartLine
    let viewModel: CartViewModel

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(line.productTitle)
                .font(.headline)
            if line.variantTitle != "Default Title" && line.variantTitle != "Default" {
                Text(line.variantTitle)
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
            }
            Text("\(line.currencyCode) \(NSDecimalNumber(decimal: line.amount).stringValue)")
                .font(.subheadline)
            quantityControls
        }
        .padding(.vertical, 4)
    }

    private var quantityControls: some View {
        HStack {
            Button {
                Task { await viewModel.update(line: line, quantity: line.quantity - 1) }
            } label: {
                Image(systemName: "minus.circle")
            }
            .buttonStyle(.borderless)

            Text("\(line.quantity)")
                .monospacedDigit()

            Button {
                Task { await viewModel.update(line: line, quantity: line.quantity + 1) }
            } label: {
                Image(systemName: "plus.circle")
            }
            .buttonStyle(.borderless)

            Spacer()

            Button("Remove", role: .destructive) {
                Task { await viewModel.remove(line: line) }
            }
            .buttonStyle(.borderless)
        }
    }
}
