import XCTest
import Foundation
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif
@testable import AutoSportsCarCare

final class StorefrontClientTests: XCTestCase {
    override func tearDown() {
        MockURLProtocol.requestHandler = nil
        super.tearDown()
    }

    func testProductsBuildsExpectedRequest() async throws {
        let session = makeSession()
        let config = try AppConfiguration(
            shopDomain: "zucrmy-sr.myshopify.com",
            apiVersion: "2026-07",
            storefrontToken: "test-token"
        )
        let client = StorefrontClient(configuration: config, session: session)

        MockURLProtocol.requestHandler = { request in
            XCTAssertEqual(request.httpMethod, "POST")
            XCTAssertEqual(request.url?.absoluteString, "https://zucrmy-sr.myshopify.com/api/2026-07/graphql.json")
            XCTAssertEqual(request.value(forHTTPHeaderField: "Content-Type"), "application/json")
            XCTAssertEqual(request.value(forHTTPHeaderField: "X-Shopify-Storefront-Access-Token"), "test-token")
            let body = try Self.bodyData(from: request)
            let json = try XCTUnwrap(JSONSerialization.jsonObject(with: body) as? [String: Any])
            let variables = try XCTUnwrap(json["variables"] as? [String: Any])
            XCTAssertEqual(variables["first"] as? Int, 20)
            return Self.successResponse()
        }

        _ = try await client.products(first: 20)
    }

    func testProductsMapsShopifyResponseToDomainModel() async throws {
        let session = makeSession()
        let config = try AppConfiguration(
            shopDomain: "zucrmy-sr.myshopify.com",
            apiVersion: "2026-07",
            storefrontToken: "test-token"
        )
        let client = StorefrontClient(configuration: config, session: session)
        MockURLProtocol.requestHandler = { _ in Self.successResponse() }

        let products = try await client.products(first: 20)

        XCTAssertEqual(products.count, 1)
        let product = try XCTUnwrap(products.first)
        XCTAssertEqual(product.id, "gid://shopify/Product/1")
        XCTAssertEqual(product.title, "Sample Product")
        XCTAssertEqual(product.handle, "sample-product")
        XCTAssertEqual(product.tags, ["APP_QUOTE_ONLY"])
        XCTAssertEqual(product.imageURL?.absoluteString, "https://cdn.shopify.com/sample.jpg")
        XCTAssertEqual(product.variant.id, "gid://shopify/ProductVariant/1")
        XCTAssertEqual(product.variant.title, "Default")
        XCTAssertEqual(product.variant.price, Decimal(string: "75.00"))
        XCTAssertEqual(product.variant.currencyCode, "AED")
        XCTAssertTrue(product.variant.availableForSale)
    }

    func testProductsThrowsWhenGraphQLReturnsErrors() async throws {
        let session = makeSession()
        let config = try AppConfiguration(shopDomain: "zucrmy-sr.myshopify.com", apiVersion: "2026-07", storefrontToken: "test-token")
        let client = StorefrontClient(configuration: config, session: session)
        MockURLProtocol.requestHandler = { _ in
            let data = #"{"errors":[{"message":"Denied"}]}"#.data(using: .utf8)!
            return (HTTPURLResponse(url: URL(string: "https://example.com")!, statusCode: 200, httpVersion: nil, headerFields: nil)!, data)
        }

        do {
            _ = try await client.products(first: 20)
            XCTFail("Expected GraphQL error")
        } catch let error as StorefrontError {
            guard case .graphQLErrors(let messages) = error else {
                return XCTFail("Unexpected StorefrontError: \(error)")
            }
            XCTAssertEqual(messages, ["Denied"])
        }
    }

    func testProductsRejectMalformedPriceInsteadOfTreatingItAsQuotePrice() async throws {
        let session = makeSession()
        let config = try AppConfiguration(
            shopDomain: "zucrmy-sr.myshopify.com",
            apiVersion: "2026-07",
            storefrontToken: "test-token"
        )
        let client = StorefrontClient(configuration: config, session: session)
        MockURLProtocol.requestHandler = { _ in
            let json = #"{"data":{"products":{"nodes":[{"id":"gid://shopify/Product/1","title":"Sample Product","handle":"sample-product","tags":[],"featuredImage":null,"variants":{"nodes":[{"id":"gid://shopify/ProductVariant/1","title":"Default","availableForSale":true,"price":{"amount":"not-a-price","currencyCode":"AED"}}]}}]}}}"#
            return (
                HTTPURLResponse(url: URL(string: "https://zucrmy-sr.myshopify.com/api/2026-07/graphql.json")!, statusCode: 200, httpVersion: nil, headerFields: ["Content-Type":"application/json"])!,
                json.data(using: .utf8)!
            )
        }

        do {
            _ = try await client.products(first: 20)
            XCTFail("Expected invalid price error")
        } catch let error as StorefrontError {
            guard case .invalidPrice = error else {
                return XCTFail("Unexpected StorefrontError: \(error)")
            }
        }
    }

    private func makeSession() -> URLSession {
        let configuration = URLSessionConfiguration.ephemeral
        configuration.protocolClasses = [MockURLProtocol.self]
        return URLSession(configuration: configuration)
    }

    private static func bodyData(from request: URLRequest) throws -> Data {
        if let body = request.httpBody {
            return body
        }

        guard let stream = request.httpBodyStream else {
            throw URLError(.zeroByteResource)
        }

        stream.open()
        defer { stream.close() }

        var body = Data()
        var buffer = [UInt8](repeating: 0, count: 4096)
        while true {
            let count = buffer.withUnsafeMutableBufferPointer { pointer in
                stream.read(pointer.baseAddress!, maxLength: pointer.count)
            }
            if count < 0 {
                throw stream.streamError ?? URLError(.cannotDecodeContentData)
            }
            if count == 0 {
                break
            }
            body.append(contentsOf: buffer.prefix(count))
        }
        return body
    }

    private static func successResponse() -> (HTTPURLResponse, Data) {
        let json = #"{"data":{"products":{"nodes":[{"id":"gid://shopify/Product/1","title":"Sample Product","handle":"sample-product","tags":["APP_QUOTE_ONLY"],"featuredImage":{"url":"https://cdn.shopify.com/sample.jpg","altText":"Sample Product"},"variants":{"nodes":[{"id":"gid://shopify/ProductVariant/1","title":"Default","availableForSale":true,"price":{"amount":"75.00","currencyCode":"AED"}}]}}]}}}"#
        return (
            HTTPURLResponse(url: URL(string: "https://zucrmy-sr.myshopify.com/api/2026-07/graphql.json")!, statusCode: 200, httpVersion: nil, headerFields: ["Content-Type":"application/json"])!,
            json.data(using: .utf8)!
        )
    }
}

final class MockURLProtocol: URLProtocol {
    nonisolated(unsafe) static var requestHandler: ((URLRequest) throws -> (HTTPURLResponse, Data))?

    override class func canInit(with request: URLRequest) -> Bool { true }
    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }

    override func startLoading() {
        do {
            let handler = try XCTUnwrap(Self.requestHandler)
            let (response, data) = try handler(request)
            client?.urlProtocol(self, didReceive: response, cacheStoragePolicy: .notAllowed)
            client?.urlProtocol(self, didLoad: data)
            client?.urlProtocolDidFinishLoading(self)
        } catch {
            client?.urlProtocol(self, didFailWithError: error)
        }
    }

    override func stopLoading() {}
}
