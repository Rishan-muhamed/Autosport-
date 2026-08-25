import SwiftUI

struct ProductRowView: View {
    let product: Product
    let onBuy: () -> Void
    let onQuote: () -> Void

    private var action: ProductAction {
        ProductActionPolicy.resolve(price: product.variant.price, availableForSale: product.variant.availableForSale, tags: product.tags)
    }

    var body: some View {
        HStack(alignment: .top, spacing: 12) {
            AsyncImage(url: product.imageURL) { image in
                image.resizable().scaledToFit()
            } placeholder: {
                Rectangle().fill(.quaternary)
            }
            .frame(width: 88, height: 88)
            .clipShape(RoundedRectangle(cornerRadius: 10))

            VStack(alignment: .leading, spacing: 6) {
                Text(product.title).font(.headline).multilineTextAlignment(.leading)
                Text("\(product.variant.currencyCode) \(NSDecimalNumber(decimal: product.variant.price).stringValue)")
                    .font(.subheadline).foregroundStyle(.secondary)
                switch action {
                case .buy:
                    Button("Add to Cart", action: onBuy).buttonStyle(.borderedProminent)
                case .quote:
                    Button("Request Quotation", action: onQuote).buttonStyle(.bordered)
                case .unavailable:
                    Button("Unavailable") {}.buttonStyle(.bordered).disabled(true)
                }
            }
            Spacer(minLength: 0)
        }
        .padding(.vertical, 6)
    }
}
