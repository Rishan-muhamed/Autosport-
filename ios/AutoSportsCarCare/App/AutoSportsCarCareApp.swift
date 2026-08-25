import SwiftUI

@main
struct AutoSportsCarCareApp: App {
    var body: some Scene {
        WindowGroup { RootView() }
    }
}

@MainActor
private struct RootView: View {
    @State private var catalogueViewModel: CatalogueViewModel?
    @State private var cartViewModel: CartViewModel?
    @State private var configurationFailed = false

    var body: some View {
        Group {
            if let catalogueViewModel, let cartViewModel {
                CatalogueView(viewModel: catalogueViewModel, cartViewModel: cartViewModel)
            } else if configurationFailed {
                ContentUnavailableView(
                    "App configuration unavailable",
                    systemImage: "gear.badge.xmark",
                    description: Text("Shopify Storefront access must be configured before products can load.")
                )
            } else {
                ProgressView()
            }
        }
        .task {
            guard catalogueViewModel == nil, cartViewModel == nil, !configurationFailed else { return }
            do {
                let configuration = try AppConfiguration()
                catalogueViewModel = CatalogueViewModel(loader: StorefrontClient(configuration: configuration))
                cartViewModel = CartViewModel(
                    repository: StorefrontCartClient(configuration: configuration),
                    idStore: UserDefaultsCartIDStore()
                )
            } catch {
                configurationFailed = true
            }
        }
    }
}
