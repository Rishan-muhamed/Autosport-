import Foundation

struct AppConfiguration: Sendable, Equatable {
    let shopDomain: String
    let apiVersion: String
    let storefrontToken: String

    init(bundle: Bundle = .main) throws {
        try self.init(
            shopDomain: Self.bundleValue("SHOPIFY_DOMAIN", from: bundle),
            apiVersion: Self.bundleValue("SHOPIFY_API_VERSION", from: bundle),
            storefrontToken: Self.bundleValue("SHOPIFY_STOREFRONT_TOKEN", from: bundle)
        )
    }

    init(shopDomain: String, apiVersion: String, storefrontToken: String) throws {
        let domain = shopDomain.trimmingCharacters(in: .whitespacesAndNewlines)
        let version = apiVersion.trimmingCharacters(in: .whitespacesAndNewlines)
        let token = storefrontToken.trimmingCharacters(in: .whitespacesAndNewlines)

        guard !domain.isEmpty, !domain.contains("://"), !domain.contains("/") else {
            throw AppConfigurationError.invalidShopDomain
        }
        guard !version.isEmpty else { throw AppConfigurationError.missingAPIVersion }
        guard !token.isEmpty else { throw AppConfigurationError.missingStorefrontToken }

        self.shopDomain = domain
        self.apiVersion = version
        self.storefrontToken = token
    }

    var endpointURL: URL? {
        URL(string: "https://\(shopDomain)/api/\(apiVersion)/graphql.json")
    }

    private static func bundleValue(_ key: String, from bundle: Bundle) -> String {
        (bundle.object(forInfoDictionaryKey: key) as? String) ?? ""
    }
}

enum AppConfigurationError: Error, LocalizedError, Equatable {
    case invalidShopDomain
    case missingAPIVersion
    case missingStorefrontToken

    var errorDescription: String? {
        switch self {
        case .invalidShopDomain: "Shopify store domain is not configured correctly."
        case .missingAPIVersion: "Shopify API version is not configured."
        case .missingStorefrontToken: "Shopify Storefront access is not configured."
        }
    }
}
