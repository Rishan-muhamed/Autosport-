import Foundation

protocol StorefrontLoading: Sendable {
    func products(first: Int) async throws -> [Product]
}

enum StorefrontRepository {
    static func map(_ node: StorefrontProductsResponse.ProductNode) throws -> Product {
        guard let variantNode = node.variants.nodes.first else {
            throw StorefrontError.missingUsableVariant(productID: node.id)
        }
        guard let price = Decimal(string: variantNode.price.amount, locale: Locale(identifier: "en_US_POSIX")) else {
            throw StorefrontError.invalidPrice(productID: node.id, value: variantNode.price.amount)
        }

        return Product(
            id: node.id,
            title: node.title,
            handle: node.handle,
            tags: Set(node.tags),
            imageURL: node.featuredImage.flatMap { URL(string: $0.url) },
            variant: ProductVariant(
                id: variantNode.id,
                title: variantNode.title,
                price: price,
                currencyCode: variantNode.price.currencyCode,
                availableForSale: variantNode.availableForSale
            )
        )
    }
}
