import SwiftUI

struct CatalogueView: View {
    let viewModel: CatalogueViewModel
    let cartViewModel: CartViewModel
    @State private var notice: Notice?

    var body: some View {
        NavigationStack {
            Group {
                switch viewModel.state {
                case .idle, .loading:
                    ProgressView("Loading products…").frame(maxWidth: .infinity, maxHeight: .infinity)
                case .empty:
                    ContentUnavailableView("No products available", systemImage: "shippingbox")
                case .failed(let message):
                    ContentUnavailableView {
                        Label("Unable to load products", systemImage: "exclamationmark.triangle")
                    } description: {
                        Text(message)
                    } actions: {
                        Button("Retry") { Task { await viewModel.load() } }
                    }
                case .loaded(let products):
                    List(products) { product in
                        ProductRowView(
                            product: product,
                            onBuy: { Task { await cartViewModel.add(product) } },
                            onQuote: { notice = .quotation }
                        )
                    }
                    .listStyle(.plain)
                }
            }
            .navigationTitle("AUTO SPORTS CAR CARE")
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    NavigationLink {
                        CartView(viewModel: cartViewModel)
                    } label: {
                        Image(systemName: "cart")
                            .accessibilityLabel("Cart")
                    }
                }
            }
        }
        .task {
            if case .idle = viewModel.state { await viewModel.load() }
        }
        .alert(item: $notice) { notice in
            Alert(title: Text(notice.title), message: Text(notice.message), dismissButton: .default(Text("OK")))
        }
    }
}

private enum Notice: String, Identifiable {
    case quotation
    var id: String { rawValue }
    var title: String { "Quotation" }
    var message: String { "Quotation submission is not enabled in this build yet." }
}
