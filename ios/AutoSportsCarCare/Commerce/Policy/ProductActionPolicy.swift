import Foundation

enum ProductActionPolicy {
    static let quoteOnlyTag = "APP_QUOTE_ONLY"

    static func resolve(
        price: Decimal,
        availableForSale: Bool,
        tags: Set<String>
    ) -> ProductAction {
        if tags.contains(quoteOnlyTag) || price <= .zero {
            return .quote
        }
        if !availableForSale {
            return .unavailable
        }
        return .buy
    }
}
