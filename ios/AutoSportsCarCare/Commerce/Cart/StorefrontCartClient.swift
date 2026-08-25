import Foundation
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif

protocol CartStorefrontLoading: Sendable {
    func createCart(merchandiseID: String, quantity: Int) async throws -> ShoppingCart
    func cart(id: String) async throws -> ShoppingCart?
    func addLine(cartID: String, merchandiseID: String, quantity: Int) async throws -> ShoppingCart
    func updateLine(cartID: String, lineID: String, quantity: Int) async throws -> ShoppingCart
    func removeLine(cartID: String, lineID: String) async throws -> ShoppingCart
}

struct StorefrontCartClient: CartStorefrontLoading, @unchecked Sendable {
    private let configuration: AppConfiguration
    private let session: URLSession

    init(configuration: AppConfiguration, session: URLSession = .shared) {
        self.configuration = configuration
        self.session = session
    }

    func createCart(merchandiseID: String, quantity: Int = 1) async throws -> ShoppingCart {
        guard quantity > 0 else { throw CartStorefrontError.invalidQuantity }
        let variables = CreateVariables(input: .init(lines: [.init(merchandiseId: merchandiseID, quantity: quantity)]))
        let payload: MutationEnvelope = try await execute(query: Self.cartCreateMutation, variables: variables)
        guard let result = payload.data?.cartCreate else { throw CartStorefrontError.invalidResponse }
        try validate(result.userErrors)
        guard let cart = result.cart else { throw CartStorefrontError.invalidResponse }
        return try Self.map(cart)
    }

    func cart(id: String) async throws -> ShoppingCart? {
        let payload: CartEnvelope = try await execute(query: Self.cartQuery, variables: IDVariables(id: id))
        if let errors = payload.errors, !errors.isEmpty {
            throw CartStorefrontError.graphQLErrors(errors.map(\.message))
        }
        guard let cart = payload.data?.cart else { return nil }
        return try Self.map(cart)
    }

    func addLine(cartID: String, merchandiseID: String, quantity: Int = 1) async throws -> ShoppingCart {
        guard quantity > 0 else { throw CartStorefrontError.invalidQuantity }
        let variables = AddVariables(cartId: cartID, lines: [.init(merchandiseId: merchandiseID, quantity: quantity)])
        let payload: MutationEnvelope = try await execute(query: Self.cartLinesAddMutation, variables: variables)
        guard let result = payload.data?.cartLinesAdd else { throw CartStorefrontError.invalidResponse }
        try validate(result.userErrors)
        guard let cart = result.cart else { throw CartStorefrontError.invalidResponse }
        return try Self.map(cart)
    }

    func updateLine(cartID: String, lineID: String, quantity: Int) async throws -> ShoppingCart {
        guard quantity > 0 else { throw CartStorefrontError.invalidQuantity }
        let variables = UpdateVariables(cartId: cartID, lines: [.init(id: lineID, quantity: quantity)])
        let payload: MutationEnvelope = try await execute(query: Self.cartLinesUpdateMutation, variables: variables)
        guard let result = payload.data?.cartLinesUpdate else { throw CartStorefrontError.invalidResponse }
        try validate(result.userErrors)
        guard let cart = result.cart else { throw CartStorefrontError.invalidResponse }
        return try Self.map(cart)
    }

    func removeLine(cartID: String, lineID: String) async throws -> ShoppingCart {
        let variables = RemoveVariables(cartId: cartID, lineIds: [lineID])
        let payload: MutationEnvelope = try await execute(query: Self.cartLinesRemoveMutation, variables: variables)
        guard let result = payload.data?.cartLinesRemove else { throw CartStorefrontError.invalidResponse }
        try validate(result.userErrors)
        guard let cart = result.cart else { throw CartStorefrontError.invalidResponse }
        return try Self.map(cart)
    }

    private func execute<Variables: Encodable, Response: Decodable>(query: String, variables: Variables) async throws -> Response {
        guard let url = configuration.endpointURL else { throw CartStorefrontError.invalidURL }
        var request = URLRequest(url: url)
        request.httpMethod = "POST"
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.setValue(configuration.storefrontToken, forHTTPHeaderField: "X-Shopify-Storefront-Access-Token")
        do {
            request.httpBody = try JSONEncoder().encode(GraphQLRequest(query: query, variables: variables))
        } catch {
            throw CartStorefrontError.encodingFailed
        }

        let data: Data
        let response: URLResponse
        do {
            (data, response) = try await session.data(for: request)
        } catch {
            throw CartStorefrontError.transportFailed
        }
        guard let http = response as? HTTPURLResponse else { throw CartStorefrontError.invalidResponse }
        guard (200...299).contains(http.statusCode) else { throw CartStorefrontError.httpStatus(http.statusCode) }
        do {
            return try JSONDecoder().decode(Response.self, from: data)
        } catch {
            throw CartStorefrontError.decodingFailed
        }
    }

    private func validate(_ errors: [UserError]) throws {
        guard errors.isEmpty else { throw CartStorefrontError.userErrors(errors.map(\.message)) }
    }

    private static func map(_ cart: CartNode) throws -> ShoppingCart {
        guard let checkoutURL = URL(string: cart.checkoutUrl) else { throw CartStorefrontError.invalidCheckoutURL }
        guard let total = Decimal(string: cart.cost.totalAmount.amount) else {
            throw CartStorefrontError.invalidMoney(value: cart.cost.totalAmount.amount)
        }
        let lines = try cart.lines.nodes.map { line in
            guard let amount = Decimal(string: line.cost.totalAmount.amount) else {
                throw CartStorefrontError.invalidMoney(value: line.cost.totalAmount.amount)
            }
            return ShoppingCartLine(
                id: line.id,
                quantity: line.quantity,
                merchandiseID: line.merchandise.id,
                productTitle: line.merchandise.product.title,
                variantTitle: line.merchandise.title,
                amount: amount,
                currencyCode: line.cost.totalAmount.currencyCode
            )
        }
        return ShoppingCart(
            id: cart.id,
            checkoutURL: checkoutURL,
            totalQuantity: cart.totalQuantity,
            totalAmount: total,
            currencyCode: cart.cost.totalAmount.currencyCode,
            lines: lines
        )
    }

    private struct GraphQLRequest<Variables: Encodable>: Encodable {
        let query: String
        let variables: Variables
    }
    private struct IDVariables: Codable { let id: String }
    private struct CreateVariables: Codable { let input: CartInput }
    private struct AddVariables: Codable { let cartId: String; let lines: [CartLineInput] }
    private struct UpdateVariables: Codable { let cartId: String; let lines: [CartLineUpdateInput] }
    private struct RemoveVariables: Codable { let cartId: String; let lineIds: [String] }
    private struct CartInput: Codable { let lines: [CartLineInput] }
    private struct CartLineInput: Codable { let merchandiseId: String; let quantity: Int }
    private struct CartLineUpdateInput: Codable { let id: String; let quantity: Int }

    private struct GraphQLError: Decodable { let message: String }
    private struct UserError: Decodable { let field: [String]?; let message: String }
    private struct CartEnvelope: Decodable { let data: DataContainer?; let errors: [GraphQLError]?; struct DataContainer: Decodable { let cart: CartNode? } }
    private struct MutationEnvelope: Decodable {
        let data: MutationData?
        let errors: [GraphQLError]?
        struct MutationData: Decodable {
            let cartCreate: MutationResult?
            let cartLinesAdd: MutationResult?
            let cartLinesUpdate: MutationResult?
            let cartLinesRemove: MutationResult?
        }
    }
    private struct MutationResult: Decodable { let cart: CartNode?; let userErrors: [UserError]; let warnings: [Warning]? }
    private struct Warning: Decodable { let code: String?; let message: String }
    private struct CartNode: Decodable {
        let id: String
        let checkoutUrl: String
        let totalQuantity: Int
        let cost: CostNode
        let lines: LineConnection
    }
    private struct LineConnection: Decodable { let nodes: [LineNode] }
    private struct LineNode: Decodable {
        let id: String
        let quantity: Int
        let merchandise: MerchandiseNode
        let cost: CostNode
    }
    private struct MerchandiseNode: Decodable { let id: String; let title: String; let product: ProductNode }
    private struct ProductNode: Decodable { let title: String }
    private struct CostNode: Decodable { let totalAmount: MoneyNode }
    private struct MoneyNode: Decodable { let amount: String; let currencyCode: String }

    private static let cartFields = """
      id
      checkoutUrl
      totalQuantity
      cost { totalAmount { amount currencyCode } }
      lines(first: 100) {
        nodes {
          id
          quantity
          merchandise {
            ... on ProductVariant { id title product { title } }
          }
          cost { totalAmount { amount currencyCode } }
        }
      }
    """

    static let cartCreateMutation = """
    mutation CartCreate($input: CartInput!) {
      cartCreate(input: $input) {
        cart { \(cartFields) }
        userErrors { field message }
        warnings { code message }
      }
    }
    """
    static let cartQuery = """
    query Cart($id: ID!) { cart(id: $id) { \(cartFields) } }
    """
    static let cartLinesAddMutation = """
    mutation CartLinesAdd($cartId: ID!, $lines: [CartLineInput!]!) {
      cartLinesAdd(cartId: $cartId, lines: $lines) {
        cart { \(cartFields) }
        userErrors { field message }
        warnings { code message }
      }
    }
    """
    static let cartLinesUpdateMutation = """
    mutation CartLinesUpdate($cartId: ID!, $lines: [CartLineUpdateInput!]!) {
      cartLinesUpdate(cartId: $cartId, lines: $lines) {
        cart { \(cartFields) }
        userErrors { field message }
        warnings { code message }
      }
    }
    """
    static let cartLinesRemoveMutation = """
    mutation CartLinesRemove($cartId: ID!, $lineIds: [ID!]!) {
      cartLinesRemove(cartId: $cartId, lineIds: $lineIds) {
        cart { \(cartFields) }
        userErrors { field message }
        warnings { code message }
      }
    }
    """
}

enum CartStorefrontError: Error, LocalizedError, Equatable {
    case invalidURL
    case invalidQuantity
    case encodingFailed
    case transportFailed
    case invalidResponse
    case httpStatus(Int)
    case graphQLErrors([String])
    case userErrors([String])
    case decodingFailed
    case invalidCheckoutURL
    case invalidMoney(value: String)

    var errorDescription: String? {
        switch self {
        case .invalidURL: "Shopify cart endpoint is invalid."
        case .invalidQuantity: "Cart quantity must be greater than zero."
        case .encodingFailed: "Unable to prepare the cart request."
        case .transportFailed: "Unable to reach Shopify."
        case .invalidResponse: "Shopify returned an invalid cart response."
        case .httpStatus(let status): "Shopify cart request failed with HTTP status \(status)."
        case .graphQLErrors, .userErrors: "Shopify could not update the cart."
        case .decodingFailed: "Unable to read Shopify cart data."
        case .invalidCheckoutURL: "Shopify checkout URL is invalid."
        case .invalidMoney: "Shopify returned an invalid cart amount."
        }
    }
}
