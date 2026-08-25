import XCTest
@testable import AutoSportsCarCare

final class ProductActionPolicyTests: XCTestCase {
    func testPositiveAvailableProductIsBuyable() {
        XCTAssertEqual(ProductActionPolicy.resolve(price: Decimal(string: "75.00")!, availableForSale: true, tags: []), .buy)
    }

    func testZeroPriceRoutesToQuote() {
        XCTAssertEqual(ProductActionPolicy.resolve(price: .zero, availableForSale: true, tags: []), .quote)
    }

    func testQuoteOnlyTagOverridesPositivePrice() {
        XCTAssertEqual(ProductActionPolicy.resolve(price: Decimal(string: "350.00")!, availableForSale: true, tags: ["APP_QUOTE_ONLY"]), .quote)
    }

    func testSoldOutPositivePriceIsUnavailable() {
        XCTAssertEqual(ProductActionPolicy.resolve(price: Decimal(string: "65.00")!, availableForSale: false, tags: []), .unavailable)
    }
}
