import Foundation

protocol CartIDStoring: AnyObject {
    var cartID: String? { get set }
}

final class UserDefaultsCartIDStore: CartIDStoring, @unchecked Sendable {
    private let defaults: UserDefaults
    private let key: String

    init(defaults: UserDefaults = .standard, key: String = "shopify.cart.id") {
        self.defaults = defaults
        self.key = key
    }

    var cartID: String? {
        get { defaults.string(forKey: key) }
        set {
            if let newValue {
                defaults.set(newValue, forKey: key)
            } else {
                defaults.removeObject(forKey: key)
            }
        }
    }
}
