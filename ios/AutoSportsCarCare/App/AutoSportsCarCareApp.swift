import SwiftUI

@main
struct AutoSportsCarCareApp: App {
    var body: some Scene {
        WindowGroup { RootView() }
    }
}

@MainActor
private struct RootView: View {
    @State private var viewModel: CatalogueViewModel?
    @State private var configurationFailed = false

    var body: some View {
        Group {
            if let viewModel {
                CatalogueView(viewModel: viewModel)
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
            guard viewModel == nil, !configurationFailed else { return }
            do {
                let configuration = try AppConfiguration()
                viewModel = CatalogueViewModel(loader: StorefrontClient(configuration: configuration))
            } catch {
                configurationFailed = true
            }
        }
    }
}
