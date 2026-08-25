import Foundation

struct StorefrontGraphQLRequest: Encodable {
    let query: String
    let variables: Variables

    struct Variables: Encodable {
        let first: Int
    }
}

struct StorefrontProductsResponse: Decodable {
    let data: DataContainer?
    let errors: [GraphQLError]?

    struct DataContainer: Decodable {
        let products: ProductConnection
    }

    struct ProductConnection: Decodable {
        let nodes: [ProductNode]
    }

    struct ProductNode: Decodable {
        let id: String
        let title: String
        let handle: String
        let tags: [String]
        let featuredImage: ImageNode?
        let variants: VariantConnection
    }

    struct ImageNode: Decodable {
        let url: String
        let altText: String?
    }

    struct VariantConnection: Decodable {
        let nodes: [VariantNode]
    }

    struct VariantNode: Decodable {
        let id: String
        let title: String
        let availableForSale: Bool
        let price: MoneyNode
    }

    struct MoneyNode: Decodable {
        let amount: String
        let currencyCode: String
    }

    struct GraphQLError: Decodable {
        let message: String
    }
}
