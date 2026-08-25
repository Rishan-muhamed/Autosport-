import Foundation
import Observation

@MainActor
@Observable
final class CatalogueViewModel {
    enum State: Equatable {
        case idle
        case loading
        case loaded([Product])
        case empty
        case failed(message: String)
    }

    private(set) var state: State = .idle
    private let loader: any StorefrontLoading

    init(loader: any StorefrontLoading) {
        self.loader = loader
    }

    func load() async {
        state = .loading
        do {
            let products = try await loader.products(first: 20)
            state = products.isEmpty ? .empty : .loaded(products)
        } catch {
            state = .failed(message: "Unable to load products. Please try again.")
        }
    }
}
