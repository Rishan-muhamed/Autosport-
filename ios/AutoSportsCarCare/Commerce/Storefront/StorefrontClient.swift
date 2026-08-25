import Foundation
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif

struct StorefrontClient: StorefrontLoading, @unchecked Sendable {
    static let productsQuery = """
    query Products($first: Int!) {
      products(first: $first) {
        nodes {
          id
          title
          handle
          tags
          featuredImage { url altText }
          variants(first: 20) {
            nodes {
              id
              title
              availableForSale
              price { amount currencyCode }
            }
          }
        }
      }
    }
    """

    private let configuration: AppConfiguration
    private let session: URLSession

    init(configuration: AppConfiguration, session: URLSession = .shared) {
        self.configuration = configuration
        self.session = session
    }

    func products(first: Int = 20) async throws -> [Product] {
        guard first > 0 else { return [] }
        guard let url = configuration.endpointURL else { throw StorefrontError.invalidURL }

        var request = URLRequest(url: url)
        request.httpMethod = "POST"
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.setValue(configuration.storefrontToken, forHTTPHeaderField: "X-Shopify-Storefront-Access-Token")

        do {
            request.httpBody = try JSONEncoder().encode(
                StorefrontGraphQLRequest(
                    query: Self.productsQuery,
                    variables: .init(first: first)
                )
            )
        } catch {
            throw StorefrontError.encodingFailed
        }

        let data: Data
        let response: URLResponse
        do {
            (data, response) = try await session.data(for: request)
        } catch {
            throw StorefrontError.transportFailed
        }

        guard let http = response as? HTTPURLResponse else {
            throw StorefrontError.invalidResponse
        }
        guard (200...299).contains(http.statusCode) else {
            throw StorefrontError.httpStatus(http.statusCode)
        }

        let payload: StorefrontProductsResponse
        do {
            payload = try JSONDecoder().decode(StorefrontProductsResponse.self, from: data)
        } catch {
            throw StorefrontError.decodingFailed
        }

        if let errors = payload.errors, !errors.isEmpty {
            throw StorefrontError.graphQLErrors(errors.map(\.message))
        }
        guard let productNodes = payload.data?.products.nodes else {
            throw StorefrontError.decodingFailed
        }

        return try productNodes.map(StorefrontRepository.map)
    }
}

enum StorefrontError: Error, LocalizedError, Equatable {
    case invalidURL
    case encodingFailed
    case transportFailed
    case invalidResponse
    case httpStatus(Int)
    case graphQLErrors([String])
    case missingUsableVariant(productID: String)
    case invalidPrice(productID: String, value: String)
    case decodingFailed

    var errorDescription: String? {
        switch self {
        case .invalidURL: "Shopify endpoint is invalid."
        case .encodingFailed: "Unable to prepare the Shopify request."
        case .transportFailed: "Unable to reach Shopify."
        case .invalidResponse: "Shopify returned an invalid response."
        case .httpStatus(let status): "Shopify request failed with HTTP status \(status)."
        case .graphQLErrors: "Shopify returned a GraphQL error."
        case .missingUsableVariant: "A product has no usable variant."
        case .invalidPrice: "A product has an invalid price."
        case .decodingFailed: "Unable to read Shopify product data."
        }
    }
}
