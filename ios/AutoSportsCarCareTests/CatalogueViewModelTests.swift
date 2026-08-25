import XCTest
@testable import AutoSportsCarCare

@MainActor
final class CatalogueViewModelTests: XCTestCase {
    func testLoadTransitionsToLoaded() async {
        let product = Self.sampleProduct()
        let model = CatalogueViewModel(loader: FakeStorefront(result: .success([product])))
        await model.load()
        XCTAssertEqual(model.state, .loaded([product]))
    }

    func testLoadTransitionsToEmpty() async {
        let model = CatalogueViewModel(loader: FakeStorefront(result: .success([])))
        await model.load()
        XCTAssertEqual(model.state, .empty)
    }

    func testLoadTransitionsToFailedWithSafeMessage() async {
        let model = CatalogueViewModel(loader: FakeStorefront(result: .failure(TestError.failed)))
        await model.load()
        guard case .failed(let message) = model.state else { return XCTFail("Expected failed state") }
        XCTAssertFalse(message.isEmpty)
    }

    func testLoadBeginsInLoadingState() async {
        let loader = SuspendedStorefront()
        let model = CatalogueViewModel(loader: loader)
        let task = Task { await model.load() }
        await loader.waitUntilStarted()
        XCTAssertEqual(model.state, .loading)
        await loader.finish(with: [])
        await task.value
    }

    private static func sampleProduct() -> Product {
        Product(id: "p1", title: "Product", handle: "product", tags: [], imageURL: nil,
                variant: ProductVariant(id: "v1", title: "Default", price: Decimal(string: "10")!, currencyCode: "AED", availableForSale: true))
    }
}

private enum TestError: Error { case failed }

private struct FakeStorefront: StorefrontLoading {
    let result: Result<[Product], Error>
    func products(first: Int) async throws -> [Product] { try result.get() }
}

private actor SuspendedStorefront: StorefrontLoading {
    private var continuation: CheckedContinuation<[Product], Never>?
    private var started = false
    private var startedContinuation: CheckedContinuation<Void, Never>?

    func products(first: Int) async throws -> [Product] {
        started = true
        startedContinuation?.resume()
        startedContinuation = nil
        return await withCheckedContinuation { continuation = $0 }
    }

    func waitUntilStarted() async {
        guard !started else { return }
        await withCheckedContinuation { startedContinuation = $0 }
    }

    func finish(with products: [Product]) {
        continuation?.resume(returning: products)
        continuation = nil
    }
}
