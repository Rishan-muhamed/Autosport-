import Foundation

struct Product: Identifiable, Equatable, Sendable {
    let id: String
    let title: String
    let handle: String
    let tags: Set<String>
    let imageURL: URL?
    let variant: ProductVariant
}

struct ProductVariant: Identifiable, Equatable, Sendable {
    let id: String
    let title: String
    let price: Decimal
    let currencyCode: String
    let availableForSale: Bool
}
