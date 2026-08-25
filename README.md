# AUTO SPORTS CAR CARE Mobile Platform

Native iOS and Android applications backed by the existing Shopify storefront, plus a FastAPI service for automotive-specific workflows.

This repository intentionally keeps Shopify as the commerce source of truth. Product catalogue, prices, variants, availability, cart, checkout, customer commerce accounts, and Shopify orders remain Shopify-owned. Custom quotation, vehicle, booking, and notification workflows are introduced through FastAPI in later implementation slices.

## Current slice

The current implementation establishes:

- FastAPI health endpoint and canonical mobile product-action policy.
- Native SwiftUI iOS foundation.
- Native Jetpack Compose Android foundation.
- Shopify Storefront API product loading using API `2026-07`.
- Strict product classification: `Add to Cart`, `Request Quotation`, or `Unavailable`.
- Explicit loading, empty, failure, and retry states.
- CI for backend, Android, and iOS.

The buttons in this slice do not claim that a cart item or quotation has been created. Transactional cart/checkout and quotation submission are separate implementation slices.

## Shopify configuration

The connected store configuration is supplied through build/runtime configuration:

```text
SHOPIFY_DOMAIN=zucrmy-sr.myshopify.com
SHOPIFY_API_VERSION=2026-07
SHOPIFY_STOREFRONT_TOKEN=<provided through local/CI configuration; never committed>
```

`APP_QUOTE_ONLY` is an internal Shopify product tag used by the mobile application to force quotation mode even when a product has a positive price.

Product action precedence is exact:

```text
APP_QUOTE_ONLY present OR price <= 0 -> Request Quotation
otherwise availableForSale == false -> Unavailable
otherwise -> Add to Cart
```

A malformed Shopify price is treated as a data error. It is never converted to `0.00` because that would incorrectly hide the problem as a quotation-only product.

## Backend

Requires Python 3.12.

```bash
python -m pip install -e 'backend[test]'
cd backend
pytest -v
```

Run locally:

```bash
cd backend
uvicorn app.main:app --reload
```

Health endpoint:

```text
GET /health
{"status":"ok"}
```

## iOS

Requirements:

- macOS with a current Xcode supporting Swift 6
- XcodeGen
- iOS 17+ simulator/device

Create local secret configuration from the example without committing it:

```bash
cp ios/Config/Secrets.example.xcconfig ios/Config/Secrets.xcconfig
```

Set the Storefront token in `ios/Config/Secrets.xcconfig`, then:

```bash
cd ios
xcodegen generate
xcodebuild \
  -project AutoSportsCarCare.xcodeproj \
  -scheme AutoSportsCarCare \
  -destination 'platform=iOS Simulator,name=iPhone 16 Pro,OS=latest' \
  test
```

The production app must use the original approved AUTO SPORTS CAR CARE logo asset when it is supplied. The current slice deliberately uses text-only identity and does not generate or substitute a logo.

## Android

Requirements:

- JDK 17
- Android SDK platform 36
- Gradle 9.5.0

Supply the Storefront token through a Gradle property or environment variable. No token is committed by default.

```bash
cd android
gradle :app:testDebugUnitTest :app:assembleDebug
```

CI pins Gradle 9.5.0 automatically. A standard Gradle wrapper can be generated with that pinned version in an environment with Gradle installed:

```bash
cd android
gradle wrapper --gradle-version 9.5.0
```

## Security boundary

Do not commit:

- Shopify Admin API credentials
- database credentials
- Storefront access tokens
- private signing keys or keystores
- production notification credentials

Mobile apps use only customer-facing Shopify functionality. Privileged business operations stay server-side.

## Not implemented in this slice

- Shopify cart mutation and checkout
- customer OAuth/account integration
- quotation submission/history
- saved vehicles
- services and booking writes
- internal admin panel
- push registration/notifications
- 3D or AR features
- internal accounting/ERP

These follow as separate tested slices after this foundation is green.
