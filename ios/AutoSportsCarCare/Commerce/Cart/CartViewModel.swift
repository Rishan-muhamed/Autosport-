import Foundation
import Observation

@MainActor
@Observable
final class CartViewModel {
    enum State: Equatable {
        case idle
        case loading
        case empty
        case loaded(ShoppingCart)
        case failed(message: String)
    }

    private(set) var state: State = .idle
    private let repository: any CartStorefrontLoading
    private let idStore: any CartIDStoring

    init(repository: any CartStorefrontLoading, idStore: any CartIDStoring) {
        self.repository = repository
        self.idStore = idStore
    }

    var cart: ShoppingCart? {
        guard case .loaded(let cart) = state else { return nil }
        return cart
    }

    func restore() async {
        guard let id = idStore.cartID else {
            state = .empty
            return
        }
        state = .loading
        do {
            guard let cart = try await repository.cart(id: id) else {
                idStore.cartID = nil
                state = .empty
                return
            }
            apply(cart)
        } catch {
            state = .failed(message: "Unable to load your cart. Please try again.")
        }
    }

    func add(_ product: Product) async {
        let action = ProductActionPolicy.resolve(
            price: product.variant.price,
            availableForSale: product.variant.availableForSale,
            tags: product.tags
        )
        guard action == .buy else { return }

        state = .loading
        do {
            let cart: ShoppingCart
            if let id = idStore.cartID {
                cart = try await repository.addLine(
                    cartID: id,
                    merchandiseID: product.variant.id,
                    quantity: 1
                )
            } else {
                cart = try await repository.createCart(
                    merchandiseID: product.variant.id,
                    quantity: 1
                )
            }
            apply(cart)
        } catch {
            state = .failed(message: "Unable to update your cart. Please try again.")
        }
    }

    func update(line: ShoppingCartLine, quantity: Int) async {
        guard let id = idStore.cartID else {
            state = .empty
            return
        }
        if quantity <= 0 {
            await remove(line: line)
            return
        }
        state = .loading
        do {
            apply(try await repository.updateLine(cartID: id, lineID: line.id, quantity: quantity))
        } catch {
            state = .failed(message: "Unable to update the quantity. Please try again.")
        }
    }

    func remove(line: ShoppingCartLine) async {
        guard let id = idStore.cartID else {
            state = .empty
            return
        }
        state = .loading
        do {
            apply(try await repository.removeLine(cartID: id, lineID: line.id))
        } catch {
            state = .failed(message: "Unable to remove the item. Please try again.")
        }
    }

    func clearAfterCheckout() {
        idStore.cartID = nil
        state = .empty
    }

    private func apply(_ cart: ShoppingCart) {
        idStore.cartID = cart.id
        state = cart.totalQuantity == 0 ? .empty : .loaded(cart)
        if cart.totalQuantity == 0 {
            idStore.cartID = nil
        }
    }
}
