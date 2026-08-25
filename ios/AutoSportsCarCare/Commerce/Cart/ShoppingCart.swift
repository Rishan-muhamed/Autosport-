import Foundation

struct ShoppingCart: Equatable, Sendable {
    let id: String
    let checkoutURL: URL
    let totalQuantity: Int
    let totalAmount: Decimal
    let currencyCode: String
    let lines: [ShoppingCartLine]
}

struct ShoppingCartLine: Identifiable, Equatable, Sendable {
    let id: String
    let quantity: Int
    let merchandiseID: String
    let productTitle: String
    let variantTitle: String
    let amount: Decimal
    let currencyCode: String
}
