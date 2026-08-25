import XCTest
import Foundation
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif
@testable import AutoSportsCarCare

final class StorefrontCartClientTests: XCTestCase {
    override func tearDown() {
        MockURLProtocol.requestHandler = nil
        super.tearDown()
    }

    func testCreateCartSendsVariantAndPreservesSecretCartID() async throws {
        let client = try makeClient()
        MockURLProtocol.requestHandler = { request in
            let json = try Self.requestJSON(request)
            let variables = try XCTUnwrap(json["variables"] as? [String: Any])
            let input = try XCTUnwrap(variables["input"] as? [String: Any])
            let lines = try XCTUnwrap(input["lines"] as? [[String: Any]])
            XCTAssertEqual(lines.first?["merchandiseId"] as? String, "gid://shopify/ProductVariant/1")
            XCTAssertEqual(lines.first?["quantity"] as? Int, 2)
            return Self.response(body: Self.cartCreateBody)
        }

        let cart = try await client.createCart(merchandiseID: "gid://shopify/ProductVariant/1", quantity: 2)
        XCTAssertEqual(cart.id, "gid://shopify/Cart/1?key=secret-cart-key")
        XCTAssertEqual(cart.checkoutURL.absoluteString, "https://example.myshopify.com/checkouts/cn/abc")
        XCTAssertEqual(cart.totalQuantity, 2)
    }

    func testCartQuerySendsCompleteIDIncludingKey() async throws {
        let client = try makeClient()
        let fullID = "gid://shopify/Cart/1?key=secret-cart-key"
        MockURLProtocol.requestHandler = { request in
            let json = try Self.requestJSON(request)
            let variables = try XCTUnwrap(json["variables"] as? [String: Any])
            XCTAssertEqual(variables["id"] as? String, fullID)
            return Self.response(body: Self.cartQueryBody)
        }

        let cart = try await client.cart(id: fullID)
        XCTAssertEqual(cart?.id, fullID)
    }

    func testCartCreateRejectsShopifyUserErrors() async throws {
        let client = try makeClient()
        MockURLProtocol.requestHandler = { _ in
            Self.response(body: #"{"data":{"cartCreate":{"cart":null,"userErrors":[{"field":["input","lines"],"message":"Invalid merchandise"}],"warnings":[]}}}"#)
        }

        do {
            _ = try await client.createCart(merchandiseID: "bad", quantity: 1)
            XCTFail("Expected Shopify user error")
        } catch let error as CartStorefrontError {
            guard case .userErrors(let messages) = error else {
                return XCTFail("Unexpected error: \(error)")
            }
            XCTAssertEqual(messages, ["Invalid merchandise"])
        }
    }

    func testUserDefaultsCartStorePreservesCompleteCartID() {
        let suite = "StorefrontCartClientTests.\(UUID().uuidString)"
        let defaults = UserDefaults(suiteName: suite)!
        defer { defaults.removePersistentDomain(forName: suite) }
        let store = UserDefaultsCartIDStore(defaults: defaults)
        let fullID = "gid://shopify/Cart/1?key=secret-cart-key"

        store.cartID = fullID

        XCTAssertEqual(store.cartID, fullID)
        store.cartID = nil
        XCTAssertNil(store.cartID)
    }

    private func makeClient() throws -> StorefrontCartClient {
        let configuration = URLSessionConfiguration.ephemeral
        configuration.protocolClasses = [MockURLProtocol.self]
        let session = URLSession(configuration: configuration)
        let appConfiguration = try AppConfiguration(
            shopDomain: "zucrmy-sr.myshopify.com",
            apiVersion: "2026-07",
            storefrontToken: "test-token"
        )
        return StorefrontCartClient(configuration: appConfiguration, session: session)
    }

    private static func requestJSON(_ request: URLRequest) throws -> [String: Any] {
        let body: Data
        if let data = request.httpBody {
            body = data
        } else if let stream = request.httpBodyStream {
            stream.open()
            defer { stream.close() }
            var result = Data()
            var buffer = [UInt8](repeating: 0, count: 4096)
            while true {
                let count = buffer.withUnsafeMutableBufferPointer { pointer in
                    stream.read(pointer.baseAddress!, maxLength: pointer.count)
                }
                if count < 0 { throw stream.streamError ?? URLError(.cannotDecodeContentData) }
                if count == 0 { break }
                result.append(contentsOf: buffer.prefix(count))
            }
            body = result
        } else {
            throw URLError(.zeroByteResource)
        }
        return try XCTUnwrap(JSONSerialization.jsonObject(with: body) as? [String: Any])
    }

    private static func response(body: String) -> (HTTPURLResponse, Data) {
        (
            HTTPURLResponse(url: URL(string: "https://zucrmy-sr.myshopify.com/api/2026-07/graphql.json")!, statusCode: 200, httpVersion: nil, headerFields: ["Content-Type": "application/json"])!,
            body.data(using: .utf8)!
        )
    }

    private static let cartCreateBody = #"{"data":{"cartCreate":{"cart":{"id":"gid://shopify/Cart/1?key=secret-cart-key","checkoutUrl":"https://example.myshopify.com/checkouts/cn/abc","totalQuantity":2,"cost":{"totalAmount":{"amount":"150.00","currencyCode":"AED"}},"lines":{"nodes":[]}},"userErrors":[],"warnings":[]}}}"#
    private static let cartQueryBody = #"{"data":{"cart":{"id":"gid://shopify/Cart/1?key=secret-cart-key","checkoutUrl":"https://example.myshopify.com/checkouts/cn/abc","totalQuantity":0,"cost":{"totalAmount":{"amount":"0.00","currencyCode":"AED"}},"lines":{"nodes":[]}}}}"#
}
