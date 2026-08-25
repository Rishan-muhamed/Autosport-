import XCTest
@testable import AutoSportsCarCare

@MainActor
final class CartViewModelTests: XCTestCase {
    func testQuoteOnlyProductNeverCallsCartRepository() async {
        let repository = CartRepositorySpy()
        let store = CartIDStoreSpy()
        let viewModel = CartViewModel(repository: repository, idStore: store)
        let product = makeProduct(price: 0, available: true, tags: [])

        await viewModel.add(product)

        XCTAssertEqual(repository.createCalls, 0)
        XCTAssertEqual(repository.addCalls, 0)
    }

    func testFirstBuyCreatesCartAndPersistsCompleteID() async {
        let repository = CartRepositorySpy()
        let store = CartIDStoreSpy()
        let viewModel = CartViewModel(repository: repository, idStore: store)
        let product = makeProduct(price: 75, available: true, tags: [])

        await viewModel.add(product)

        XCTAssertEqual(repository.createCalls, 1)
        XCTAssertEqual(store.cartID, repository.cartValue.id)
        guard case .loaded(let cart) = viewModel.state else { return XCTFail("Expected loaded cart") }
        XCTAssertEqual(cart.id, repository.cartValue.id)
    }

    func testExistingCartAddsLineInsteadOfCreatingAnotherCart() async {
        let repository = CartRepositorySpy()
        let store = CartIDStoreSpy()
        store.cartID = repository.cartValue.id
        let viewModel = CartViewModel(repository: repository, idStore: store)
        let product = makeProduct(price: 75, available: true, tags: [])

        await viewModel.add(product)

        XCTAssertEqual(repository.createCalls, 0)
        XCTAssertEqual(repository.addCalls, 1)
        XCTAssertEqual(repository.lastCartID, repository.cartValue.id)
    }

    private func makeProduct(price: Decimal, available: Bool, tags: Set<String>) -> Product {
        Product(
            id: "gid://shopify/Product/1",
            title: "Product",
            handle: "product",
            tags: tags,
            imageURL: nil,
            variant: ProductVariant(
                id: "gid://shopify/ProductVariant/1",
                title: "Default",
                price: price,
                currencyCode: "AED",
                availableForSale: available
            )
        )
    }
}

private final class CartIDStoreSpy: CartIDStoring {
    var cartID: String?
}

private final class CartRepositorySpy: CartStorefrontLoading, @unchecked Sendable {
    var createCalls = 0
    var addCalls = 0
    var lastCartID: String?
    let cartValue = ShoppingCart(
        id: "gid://shopify/Cart/1?key=secret-cart-key",
        checkoutURL: URL(string: "https://example.myshopify.com/checkouts/cn/abc")!,
        totalQuantity: 1,
        totalAmount: 75,
        currencyCode: "AED",
        lines: []
    )

    func createCart(merchandiseID: String, quantity: Int) async throws -> ShoppingCart {
        createCalls += 1
        return cartValue
    }
    func cart(id: String) async throws -> ShoppingCart? { cartValue }
    func addLine(cartID: String, merchandiseID: String, quantity: Int) async throws -> ShoppingCart {
        addCalls += 1
        lastCartID = cartID
        return cartValue
    }
    func updateLine(cartID: String, lineID: String, quantity: Int) async throws -> ShoppingCart { cartValue }
    func removeLine(cartID: String, lineID: String) async throws -> ShoppingCart { cartValue }
}
