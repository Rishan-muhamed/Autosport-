# Mobile Foundation & Catalogue Action Slice Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Establish the production repository foundation for AUTO SPORTS CAR CARE and deliver the first cross-platform vertical slice: load live Shopify catalogue data, classify each product as Buy / Request Quotation / Unavailable, and render the same behavior in native iOS and Android apps with automated tests and CI.

**Architecture:** Shopify remains the commerce source of truth. iOS and Android read product data directly from the Shopify Storefront API and apply one deterministic mobile action policy. FastAPI is established in the same repository for custom automotive workflows, but this first slice exposes only health/configuration foundations; quotation submission, customer authentication, checkout, bookings, admin, push notifications, and order history are separate follow-on plans.

**Tech Stack:** Shopify Storefront API 2026-07; Swift 6 + SwiftUI + Observation + Swift Concurrency; iOS 17+; Kotlin 2.3.21; Jetpack Compose BOM 2026.08.00; Android compileSdk 37, targetSdk 36, minSdk 23; AGP 9.3.1; Gradle 9.5.0; JDK 17; Python 3.12; FastAPI; pytest; GitHub Actions.

**Spec:** `docs/superpowers/specs/2026-08-23-shopify-native-mobile-app-design.md`

## Global Constraints

- Shopify owns products, collections, variants, prices, cart, checkout, customer commerce accounts, and Shopify order history.
- FastAPI owns only custom automotive workflows; do not duplicate Shopify catalogue data into the FastAPI database.
- Never embed Shopify Admin API credentials or database credentials in either mobile app.
- Use Shopify Storefront API version `2026-07` for this slice.
- The connected Shopify API shop domain is `zucrmy-sr.myshopify.com`; keep it configurable per environment.
- Use internal Shopify product tag `APP_QUOTE_ONLY` as the V1 implementation of the approved explicit quotation-only mobile sales mode.
- Product action precedence is exact: `APP_QUOTE_ONLY` or price `<= 0` => `quote`; otherwise `availableForSale == false` => `unavailable`; otherwise => `buy`.
- A positive price is necessary but never overrides Shopify availability.
- Do not invent product information, warranties, prices, reviews, availability, completion dates, or business claims.
- Do not generate, redraw, recolour, or substitute the AUTO SPORTS CAR CARE logo. This slice uses text-only app identity until the original approved logo asset is supplied to the implementation workspace.
- No checkout, quote submission, booking submission, customer authentication, or push notification writes are introduced in this slice.
- All network-backed screens expose explicit `loading`, `loaded`, `empty`, and `requestFailed` states; offline-specific caching is deferred to its dedicated plan.
- All secrets/configuration that should not be committed are read from environment/build configuration and are excluded from Git.

---

## File Structure Locked by This Plan

```text
/
├── .github/workflows/
│   ├── backend-ci.yml
│   ├── android-ci.yml
│   └── ios-ci.yml
├── .gitignore
├── README.md
├── contracts/
│   └── product-action-cases.json
├── backend/
│   ├── pyproject.toml
│   ├── app/
│   │   ├── __init__.py
│   │   ├── main.py
│   │   └── domain/
│   │       ├── __init__.py
│   │       └── product_action.py
│   └── tests/
│       ├── test_health.py
│       └── test_product_action.py
├── ios/
│   ├── project.yml
│   ├── Config/
│   │   ├── Base.xcconfig
│   │   └── Secrets.example.xcconfig
│   ├── AutoSportsCarCare/
│   │   ├── App/
│   │   │   ├── AutoSportsCarCareApp.swift
│   │   │   └── AppConfiguration.swift
│   │   ├── Commerce/
│   │   │   ├── Models/Product.swift
│   │   │   ├── Policy/ProductAction.swift
│   │   │   ├── Policy/ProductActionPolicy.swift
│   │   │   ├── Storefront/StorefrontClient.swift
│   │   │   ├── Storefront/StorefrontDTO.swift
│   │   │   └── Storefront/StorefrontRepository.swift
│   │   └── Catalogue/
│   │       ├── CatalogueView.swift
│   │       ├── CatalogueViewModel.swift
│   │       └── ProductRowView.swift
│   └── AutoSportsCarCareTests/
│       ├── ProductActionPolicyTests.swift
│       ├── StorefrontClientTests.swift
│       └── CatalogueViewModelTests.swift
└── android/
    ├── settings.gradle.kts
    ├── build.gradle.kts
    ├── gradle.properties
    ├── gradle/libs.versions.toml
    ├── gradle/wrapper/gradle-wrapper.properties
    └── app/
        ├── build.gradle.kts
        └── src/
            ├── main/java/com/autosportscarcare/app/
            │   ├── AutoSportsApplication.kt
            │   ├── MainActivity.kt
            │   ├── config/AppConfig.kt
            │   ├── commerce/model/Product.kt
            │   ├── commerce/policy/ProductAction.kt
            │   ├── commerce/policy/ProductActionPolicy.kt
            │   ├── commerce/storefront/StorefrontApi.kt
            │   ├── commerce/storefront/StorefrontDto.kt
            │   ├── commerce/storefront/StorefrontRepository.kt
            │   └── catalogue/
            │       ├── CatalogueScreen.kt
            │       └── CatalogueViewModel.kt
            └── test/java/com/autosportscarcare/app/
                ├── commerce/policy/ProductActionPolicyTest.kt
                ├── commerce/storefront/StorefrontRepositoryTest.kt
                └── catalogue/CatalogueViewModelTest.kt
```

---

### Task 1: Establish the Shared Product Action Contract and FastAPI Foundation

**Files:**
- Create: `.gitignore`
- Create: `contracts/product-action-cases.json`
- Create: `backend/pyproject.toml`
- Create: `backend/app/__init__.py`
- Create: `backend/app/main.py`
- Create: `backend/app/domain/__init__.py`
- Create: `backend/app/domain/product_action.py`
- Create: `backend/tests/test_health.py`
- Create: `backend/tests/test_product_action.py`

**Interfaces:**
- Produces: `ProductAction = BUY | QUOTE | UNAVAILABLE`
- Produces: `resolve_product_action(price: Decimal, available_for_sale: bool, tags: set[str]) -> ProductAction`
- Produces: `GET /health -> {"status":"ok"}`
- Produces shared contract cases consumed conceptually by iOS and Android tests.

- [ ] **Step 1: Create the shared behavior fixture**

Create `contracts/product-action-cases.json`:

```json
[
  {
    "name": "positive_available_product_is_buyable",
    "price": "75.00",
    "availableForSale": true,
    "tags": [],
    "expected": "buy"
  },
  {
    "name": "zero_price_routes_to_quote",
    "price": "0.00",
    "availableForSale": true,
    "tags": [],
    "expected": "quote"
  },
  {
    "name": "negative_price_routes_to_quote",
    "price": "-1.00",
    "availableForSale": true,
    "tags": [],
    "expected": "quote"
  },
  {
    "name": "explicit_quote_tag_overrides_positive_price",
    "price": "350.00",
    "availableForSale": true,
    "tags": ["APP_QUOTE_ONLY"],
    "expected": "quote"
  },
  {
    "name": "sold_out_positive_price_is_unavailable",
    "price": "65.00",
    "availableForSale": false,
    "tags": [],
    "expected": "unavailable"
  },
  {
    "name": "quote_precedence_over_sold_out",
    "price": "0.00",
    "availableForSale": false,
    "tags": [],
    "expected": "quote"
  }
]
```

- [ ] **Step 2: Create the backend dependency manifest**

Create `backend/pyproject.toml` with Python 3.12, FastAPI, Uvicorn, pytest, and httpx test dependencies. Keep runtime dependencies minimal.

```toml
[project]
name = "autosports-mobile-api"
version = "0.1.0"
requires-python = ">=3.12,<3.13"
dependencies = [
  "fastapi>=0.116,<1",
  "uvicorn[standard]>=0.35,<1"
]

[project.optional-dependencies]
test = [
  "pytest>=8.4,<9",
  "httpx>=0.28,<1"
]

[tool.pytest.ini_options]
testpaths = ["tests"]
pythonpath = ["."]
```

- [ ] **Step 3: Write failing backend policy tests**

Create `backend/tests/test_product_action.py`:

```python
import json
from decimal import Decimal
from pathlib import Path

from app.domain.product_action import ProductAction, resolve_product_action

CASES = Path(__file__).parents[2] / "contracts" / "product-action-cases.json"


def test_product_action_contract_cases():
    cases = json.loads(CASES.read_text())

    for case in cases:
        actual = resolve_product_action(
            price=Decimal(case["price"]),
            available_for_sale=case["availableForSale"],
            tags=set(case["tags"]),
        )
        assert actual.value == case["expected"], case["name"]
```

- [ ] **Step 4: Run the policy test and verify it fails**

Run:

```bash
cd backend
python -m pip install -e '.[test]'
pytest tests/test_product_action.py -v
```

Expected: FAIL because `app.domain.product_action` does not yet define the required symbols.

- [ ] **Step 5: Implement the backend policy minimally**

Create `backend/app/domain/product_action.py`:

```python
from decimal import Decimal
from enum import Enum

QUOTE_ONLY_TAG = "APP_QUOTE_ONLY"


class ProductAction(str, Enum):
    BUY = "buy"
    QUOTE = "quote"
    UNAVAILABLE = "unavailable"


def resolve_product_action(
    *,
    price: Decimal,
    available_for_sale: bool,
    tags: set[str],
) -> ProductAction:
    if QUOTE_ONLY_TAG in tags or price <= Decimal("0"):
        return ProductAction.QUOTE
    if not available_for_sale:
        return ProductAction.UNAVAILABLE
    return ProductAction.BUY
```

- [ ] **Step 6: Run the policy test and verify it passes**

```bash
cd backend
pytest tests/test_product_action.py -v
```

Expected: PASS for all six contract cases.

- [ ] **Step 7: Write the failing health endpoint test**

Create `backend/tests/test_health.py`:

```python
from fastapi.testclient import TestClient
from app.main import app


def test_health_returns_ok():
    response = TestClient(app).get("/health")
    assert response.status_code == 200
    assert response.json() == {"status": "ok"}
```

- [ ] **Step 8: Run the health test and verify it fails**

```bash
cd backend
pytest tests/test_health.py -v
```

Expected: FAIL because `app.main` does not yet expose the application.

- [ ] **Step 9: Implement the health endpoint**

Create `backend/app/main.py`:

```python
from fastapi import FastAPI

app = FastAPI(title="AUTO SPORTS CAR CARE Mobile API", version="0.1.0")


@app.get("/health")
def health() -> dict[str, str]:
    return {"status": "ok"}
```

- [ ] **Step 10: Run all backend tests**

```bash
cd backend
pytest -v
```

Expected: PASS.

- [ ] **Step 11: Commit**

```bash
git add .gitignore contracts backend
git commit -m "feat: establish mobile API and product action contract"
```

---

### Task 2: Scaffold the Native iOS App and Lock Product Action Semantics

**Files:**
- Create: `ios/project.yml`
- Create: `ios/Config/Base.xcconfig`
- Create: `ios/Config/Secrets.example.xcconfig`
- Create: `ios/AutoSportsCarCare/App/AutoSportsCarCareApp.swift`
- Create: `ios/AutoSportsCarCare/App/AppConfiguration.swift`
- Create: `ios/AutoSportsCarCare/Commerce/Models/Product.swift`
- Create: `ios/AutoSportsCarCare/Commerce/Policy/ProductAction.swift`
- Create: `ios/AutoSportsCarCare/Commerce/Policy/ProductActionPolicy.swift`
- Create: `ios/AutoSportsCarCareTests/ProductActionPolicyTests.swift`

**Interfaces:**
- Produces: `enum ProductAction: Equatable { case buy; case quote; case unavailable }`
- Produces: `ProductActionPolicy.resolve(price: Decimal, availableForSale: Bool, tags: Set<String>) -> ProductAction`
- Produces: `AppConfiguration.shopDomain` and `AppConfiguration.storefrontToken`.

- [ ] **Step 1: Define deterministic Xcode project generation**

Use XcodeGen so the project is reproducible from source. `ios/project.yml` must define one iOS application target and one unit-test target with iOS deployment target 17.0 and Swift 6 language mode.

- [ ] **Step 2: Configure non-secret and secret build values**

Create `ios/Config/Base.xcconfig`:

```text
SHOPIFY_DOMAIN = zucrmy-sr.myshopify.com
SHOPIFY_API_VERSION = 2026-07
#include? "Secrets.xcconfig"
```

Create `ios/Config/Secrets.example.xcconfig`:

```text
SHOPIFY_STOREFRONT_TOKEN =
```

Add `ios/Config/Secrets.xcconfig` to `.gitignore`.

- [ ] **Step 3: Write failing iOS policy tests**

Create `ios/AutoSportsCarCareTests/ProductActionPolicyTests.swift`:

```swift
import XCTest
@testable import AutoSportsCarCare

final class ProductActionPolicyTests: XCTestCase {
    func testPositiveAvailableProductIsBuyable() {
        XCTAssertEqual(
            ProductActionPolicy.resolve(
                price: Decimal(string: "75.00")!,
                availableForSale: true,
                tags: []
            ),
            .buy
        )
    }

    func testZeroPriceRoutesToQuote() {
        XCTAssertEqual(
            ProductActionPolicy.resolve(
                price: .zero,
                availableForSale: true,
                tags: []
            ),
            .quote
        )
    }

    func testQuoteOnlyTagOverridesPositivePrice() {
        XCTAssertEqual(
            ProductActionPolicy.resolve(
                price: Decimal(string: "350.00")!,
                availableForSale: true,
                tags: ["APP_QUOTE_ONLY"]
            ),
            .quote
        )
    }

    func testSoldOutPositivePriceIsUnavailable() {
        XCTAssertEqual(
            ProductActionPolicy.resolve(
                price: Decimal(string: "65.00")!,
                availableForSale: false,
                tags: []
            ),
            .unavailable
        )
    }
}
```

- [ ] **Step 4: Generate the project and verify the tests fail**

```bash
cd ios
xcodegen generate
xcodebuild -project AutoSportsCarCare.xcodeproj \
  -scheme AutoSportsCarCare \
  -destination 'platform=iOS Simulator,name=iPhone 16 Pro' \
  test
```

Expected: FAIL because the policy types do not yet exist.

- [ ] **Step 5: Implement iOS product policy**

Create `ProductAction.swift` and `ProductActionPolicy.swift`:

```swift
enum ProductAction: Equatable {
    case buy
    case quote
    case unavailable
}

enum ProductActionPolicy {
    static let quoteOnlyTag = "APP_QUOTE_ONLY"

    static func resolve(
        price: Decimal,
        availableForSale: Bool,
        tags: Set<String>
    ) -> ProductAction {
        if tags.contains(quoteOnlyTag) || price <= .zero {
            return .quote
        }
        if !availableForSale {
            return .unavailable
        }
        return .buy
    }
}
```

- [ ] **Step 6: Add the minimal domain model**

```swift
struct Product: Identifiable, Equatable, Sendable {
    let id: String
    let title: String
    let handle: String
    let tags: Set<String>
    let imageURL: URL?
    let variant: ProductVariant
}

struct ProductVariant: Equatable, Sendable {
    let id: String
    let title: String
    let price: Decimal
    let currencyCode: String
    let availableForSale: Bool
}
```

- [ ] **Step 7: Add strongly validated app configuration**

`AppConfiguration` must throw a clear startup/configuration error when `SHOPIFY_DOMAIN`, `SHOPIFY_API_VERSION`, or `SHOPIFY_STOREFRONT_TOKEN` is absent rather than silently making invalid requests.

- [ ] **Step 8: Run the iOS tests**

Run the same `xcodebuild ... test` command. Expected: PASS.

- [ ] **Step 9: Commit**

```bash
git add ios .gitignore
git commit -m "feat: scaffold iOS app and product action policy"
```

---

### Task 3: Scaffold the Native Android App and Match Product Action Semantics

**Files:**
- Create: `android/settings.gradle.kts`
- Create: `android/build.gradle.kts`
- Create: `android/gradle.properties`
- Create: `android/gradle/libs.versions.toml`
- Create: `android/gradle/wrapper/gradle-wrapper.properties`
- Create: `android/app/build.gradle.kts`
- Create: `android/app/src/main/AndroidManifest.xml`
- Create: `android/app/src/main/java/com/autosportscarcare/app/AutoSportsApplication.kt`
- Create: `android/app/src/main/java/com/autosportscarcare/app/MainActivity.kt`
- Create: `android/app/src/main/java/com/autosportscarcare/app/config/AppConfig.kt`
- Create: `android/app/src/main/java/com/autosportscarcare/app/commerce/model/Product.kt`
- Create: `android/app/src/main/java/com/autosportscarcare/app/commerce/policy/ProductAction.kt`
- Create: `android/app/src/main/java/com/autosportscarcare/app/commerce/policy/ProductActionPolicy.kt`
- Create: `android/app/src/test/java/com/autosportscarcare/app/commerce/policy/ProductActionPolicyTest.kt`

**Interfaces:**
- Produces: `enum class ProductAction { BUY, QUOTE, UNAVAILABLE }`
- Produces: `ProductActionPolicy.resolve(price: BigDecimal, availableForSale: Boolean, tags: Set<String>): ProductAction`
- Produces compile-time `BuildConfig.SHOPIFY_DOMAIN`, `SHOPIFY_API_VERSION`, and `SHOPIFY_STOREFRONT_TOKEN`.

- [ ] **Step 1: Pin Android toolchain versions**

Use:

```text
AGP 9.3.1
Gradle 9.5.0
Kotlin 2.3.21
Compose BOM 2026.08.00
compileSdk 37
targetSdk 36
minSdk 23
JDK 17
```

Do not use dynamic dependency versions.

- [ ] **Step 2: Read Shopify settings from Gradle properties/environment**

In `android/app/build.gradle.kts`, derive the values from Gradle properties first and environment variables second. The default shop domain may be `zucrmy-sr.myshopify.com`; the Storefront token must have no committed default.

The generated `BuildConfig` values must be named exactly:

```text
SHOPIFY_DOMAIN
SHOPIFY_API_VERSION
SHOPIFY_STOREFRONT_TOKEN
```

- [ ] **Step 3: Write failing Android policy tests**

```kotlin
class ProductActionPolicyTest {
    @Test
    fun positiveAvailableProductIsBuyable() {
        assertEquals(
            ProductAction.BUY,
            ProductActionPolicy.resolve(
                price = BigDecimal("75.00"),
                availableForSale = true,
                tags = emptySet()
            )
        )
    }

    @Test
    fun zeroPriceRoutesToQuote() {
        assertEquals(
            ProductAction.QUOTE,
            ProductActionPolicy.resolve(BigDecimal.ZERO, true, emptySet())
        )
    }

    @Test
    fun quoteOnlyTagOverridesPositivePrice() {
        assertEquals(
            ProductAction.QUOTE,
            ProductActionPolicy.resolve(
                BigDecimal("350.00"),
                true,
                setOf("APP_QUOTE_ONLY")
            )
        )
    }

    @Test
    fun soldOutPositivePriceIsUnavailable() {
        assertEquals(
            ProductAction.UNAVAILABLE,
            ProductActionPolicy.resolve(BigDecimal("65.00"), false, emptySet())
        )
    }
}
```

- [ ] **Step 4: Run the tests and verify failure**

```bash
cd android
./gradlew :app:testDebugUnitTest --tests '*ProductActionPolicyTest'
```

Expected: FAIL because the policy types do not exist.

- [ ] **Step 5: Implement the Android policy**

```kotlin
enum class ProductAction { BUY, QUOTE, UNAVAILABLE }

object ProductActionPolicy {
    private const val QUOTE_ONLY_TAG = "APP_QUOTE_ONLY"

    fun resolve(
        price: BigDecimal,
        availableForSale: Boolean,
        tags: Set<String>
    ): ProductAction = when {
        QUOTE_ONLY_TAG in tags || price <= BigDecimal.ZERO -> ProductAction.QUOTE
        !availableForSale -> ProductAction.UNAVAILABLE
        else -> ProductAction.BUY
    }
}
```

- [ ] **Step 6: Add the Android product domain model**

```kotlin
data class Product(
    val id: String,
    val title: String,
    val handle: String,
    val tags: Set<String>,
    val imageUrl: String?,
    val variant: ProductVariant
)

data class ProductVariant(
    val id: String,
    val title: String,
    val price: BigDecimal,
    val currencyCode: String,
    val availableForSale: Boolean
)
```

- [ ] **Step 7: Run Android unit tests**

```bash
cd android
./gradlew :app:testDebugUnitTest
```

Expected: PASS.

- [ ] **Step 8: Commit**

```bash
git add android
git commit -m "feat: scaffold Android app and product action policy"
```

---

### Task 4: Implement the iOS Shopify Storefront API Client

**Files:**
- Create: `ios/AutoSportsCarCare/Commerce/Storefront/StorefrontClient.swift`
- Create: `ios/AutoSportsCarCare/Commerce/Storefront/StorefrontDTO.swift`
- Create: `ios/AutoSportsCarCare/Commerce/Storefront/StorefrontRepository.swift`
- Create: `ios/AutoSportsCarCareTests/StorefrontClientTests.swift`

**Interfaces:**
- Produces: `protocol StorefrontLoading { func products(first: Int) async throws -> [Product] }`
- Produces: `StorefrontClient.products(first:)` using `POST https://<domain>/api/2026-07/graphql.json`.
- Consumes: `AppConfiguration` and the domain models from Task 2.

- [ ] **Step 1: Write the failing request-construction test**

Use a custom `URLProtocol` test double. Assert that a `products(first: 20)` request:

```text
POSTs to https://zucrmy-sr.myshopify.com/api/2026-07/graphql.json
sets Content-Type: application/json
sets X-Shopify-Storefront-Access-Token
contains variables.first = 20
```

- [ ] **Step 2: Write the failing response-mapping test**

Fixture response must contain one product with:

```json
{
  "id": "gid://shopify/Product/1",
  "title": "Sample Product",
  "handle": "sample-product",
  "tags": ["APP_QUOTE_ONLY"],
  "featuredImage": {"url": "https://cdn.shopify.com/sample.jpg", "altText": "Sample Product"},
  "variants": {
    "nodes": [{
      "id": "gid://shopify/ProductVariant/1",
      "title": "Default",
      "availableForSale": true,
      "price": {"amount": "75.00", "currencyCode": "AED"}
    }]
  }
}
```

Assert exact mapping to the `Product` domain model.

- [ ] **Step 3: Run tests and verify failure**

```bash
cd ios
xcodegen generate
xcodebuild -project AutoSportsCarCare.xcodeproj \
  -scheme AutoSportsCarCare \
  -destination 'platform=iOS Simulator,name=iPhone 16 Pro' \
  test
```

Expected: FAIL because Storefront types are not implemented.

- [ ] **Step 4: Implement the GraphQL query**

The request must query only fields needed by this slice:

```graphql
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
```

- [ ] **Step 5: Implement strict HTTP and GraphQL error handling**

Define errors for invalid URL/configuration, non-2xx HTTP response, GraphQL `errors`, missing usable variant, invalid decimal price, and decoding failure. Never return an empty list when Shopify actually returned an error.

- [ ] **Step 6: Run Storefront client tests**

Expected: PASS.

- [ ] **Step 7: Commit**

```bash
git add ios/AutoSportsCarCare/Commerce/Storefront ios/AutoSportsCarCareTests/StorefrontClientTests.swift
git commit -m "feat: add iOS Shopify Storefront client"
```

---

### Task 5: Implement the Android Shopify Storefront API Client

**Files:**
- Create: `android/app/src/main/java/com/autosportscarcare/app/commerce/storefront/StorefrontApi.kt`
- Create: `android/app/src/main/java/com/autosportscarcare/app/commerce/storefront/StorefrontDto.kt`
- Create: `android/app/src/main/java/com/autosportscarcare/app/commerce/storefront/StorefrontRepository.kt`
- Create: `android/app/src/test/java/com/autosportscarcare/app/commerce/storefront/StorefrontRepositoryTest.kt`

**Interfaces:**
- Produces: `interface StorefrontRepository { suspend fun products(first: Int = 20): List<Product> }`
- Consumes: Android `Product` models and `AppConfig` from Task 3.

- [ ] **Step 1: Add Retrofit/OkHttp and JSON serialization dependencies with pinned versions through the version catalog**

Do not add dependency-injection frameworks in this slice.

- [ ] **Step 2: Write the failing MockWebServer request test**

Assert exact request properties:

```text
POST /api/2026-07/graphql.json
Content-Type: application/json
X-Shopify-Storefront-Access-Token: <configured token>
variables.first = 20
```

- [ ] **Step 3: Write the failing domain-mapping test**

Use the same semantic fixture as Task 4 and assert exact `Product` mapping including `BigDecimal("75.00")`, `AED`, tags, and availability.

- [ ] **Step 4: Run tests and verify failure**

```bash
cd android
./gradlew :app:testDebugUnitTest --tests '*StorefrontRepositoryTest'
```

- [ ] **Step 5: Implement DTOs, request body, API interface, and repository**

The GraphQL query must be byte-for-byte semantically equivalent to the iOS query and request the same fields.

- [ ] **Step 6: Reject GraphQL errors and malformed prices explicitly**

Do not convert bad data to `0.00`, because doing so would incorrectly route the product to quotation mode and hide a data failure.

- [ ] **Step 7: Run Android Storefront tests**

Expected: PASS.

- [ ] **Step 8: Commit**

```bash
git add android/app/src/main/java/com/autosportscarcare/app/commerce/storefront \
        android/app/src/test/java/com/autosportscarcare/app/commerce/storefront
git commit -m "feat: add Android Shopify Storefront client"
```

---

### Task 6: Build the iOS Catalogue State Machine and Native UI

**Files:**
- Create: `ios/AutoSportsCarCare/Catalogue/CatalogueViewModel.swift`
- Create: `ios/AutoSportsCarCare/Catalogue/CatalogueView.swift`
- Create: `ios/AutoSportsCarCare/Catalogue/ProductRowView.swift`
- Create: `ios/AutoSportsCarCareTests/CatalogueViewModelTests.swift`
- Modify: `ios/AutoSportsCarCare/App/AutoSportsCarCareApp.swift`

**Interfaces:**
- Produces: `CatalogueViewModel.State = idle | loading | loaded([Product]) | empty | failed(message: String)`
- Produces: `CatalogueViewModel.load() async`
- Produces action labels exactly: `Add to Cart`, `Request Quotation`, `Unavailable`.
- Does not execute cart or quote submission in this slice.

- [ ] **Step 1: Write failing view-model tests**

Test these exact cases:

```text
repository returns products -> loaded(products)
repository returns [] -> empty
repository throws -> failed(non-empty safe message)
load begins -> loading
```

Use an in-memory `StorefrontLoading` fake; no network in view-model tests.

- [ ] **Step 2: Run and verify failure**

Run the iOS test command from Task 4.

- [ ] **Step 3: Implement `@MainActor @Observable` CatalogueViewModel**

The view model must own only UI state and call the repository; Shopify networking stays out of SwiftUI views.

- [ ] **Step 4: Implement ProductRowView action resolution**

Compute the action from `ProductActionPolicy` and show:

```swift
switch action {
case .buy:
    Button("Add to Cart") { onBuy() }
case .quote:
    Button("Request Quotation") { onQuote() }
case .unavailable:
    Button("Unavailable") { }
        .disabled(true)
}
```

For this slice, `onBuy` and `onQuote` route to non-transactional informational destinations or no-op callbacks supplied by the parent; they must not claim a cart item or quotation was created.

- [ ] **Step 5: Implement explicit loading, empty, and failure screens**

Failure state includes a `Retry` button that calls `load()` again. Do not use indefinite loading after an error.

- [ ] **Step 6: Keep brand treatment neutral until the original logo asset is available**

Use text title `AUTO SPORTS CAR CARE`; do not generate or substitute a logo.

- [ ] **Step 7: Run all iOS tests**

Expected: PASS.

- [ ] **Step 8: Commit**

```bash
git add ios/AutoSportsCarCare/Catalogue ios/AutoSportsCarCare/App ios/AutoSportsCarCareTests/CatalogueViewModelTests.swift
git commit -m "feat: add iOS Shopify catalogue screen"
```

---

### Task 7: Build the Android Catalogue State Machine and Native Compose UI

**Files:**
- Create: `android/app/src/main/java/com/autosportscarcare/app/catalogue/CatalogueViewModel.kt`
- Create: `android/app/src/main/java/com/autosportscarcare/app/catalogue/CatalogueScreen.kt`
- Create: `android/app/src/test/java/com/autosportscarcare/app/catalogue/CatalogueViewModelTest.kt`
- Modify: `android/app/src/main/java/com/autosportscarcare/app/MainActivity.kt`

**Interfaces:**
- Produces sealed UI state: `Loading`, `Loaded`, `Empty`, `Failed`.
- Produces action labels exactly matching iOS.
- Consumes `StorefrontRepository` and `ProductActionPolicy`.

- [ ] **Step 1: Write failing coroutine view-model tests**

Test loaded, empty, and error transitions with a fake repository. Use `runTest` and a deterministic test dispatcher.

- [ ] **Step 2: Run tests and verify failure**

```bash
cd android
./gradlew :app:testDebugUnitTest --tests '*CatalogueViewModelTest'
```

- [ ] **Step 3: Implement CatalogueViewModel**

Expose immutable state through `StateFlow<CatalogueUiState>`; repository calls run from `viewModelScope`.

- [ ] **Step 4: Implement CatalogueScreen in Compose**

Required states:

```text
Loading -> CircularProgressIndicator
Empty -> clear no-products message
Failed -> safe error message + Retry button
Loaded -> LazyColumn of product rows
```

- [ ] **Step 5: Implement product action controls**

Exact labels:

```text
BUY -> Add to Cart
QUOTE -> Request Quotation
UNAVAILABLE -> Unavailable (disabled)
```

As on iOS, buttons must not claim transactional completion in this slice.

- [ ] **Step 6: Keep branding text-only**

Use `AUTO SPORTS CAR CARE` text heading only. Do not create a replacement logo.

- [ ] **Step 7: Run all Android unit tests**

```bash
cd android
./gradlew :app:testDebugUnitTest
```

Expected: PASS.

- [ ] **Step 8: Commit**

```bash
git add android/app/src/main/java/com/autosportscarcare/app/catalogue \
        android/app/src/main/java/com/autosportscarcare/app/MainActivity.kt \
        android/app/src/test/java/com/autosportscarcare/app/catalogue
git commit -m "feat: add Android Shopify catalogue screen"
```

---

### Task 8: Add CI and Configuration Safety Gates

**Files:**
- Create: `.github/workflows/backend-ci.yml`
- Create: `.github/workflows/android-ci.yml`
- Create: `.github/workflows/ios-ci.yml`
- Modify: `.gitignore`

**Interfaces:**
- Produces required automated verification for backend, Android, and iOS.
- Consumes repository secrets `SHOPIFY_STOREFRONT_TOKEN` only for an optional live smoke test; unit tests must not need real credentials.

- [ ] **Step 1: Add backend CI**

On pull requests and pushes to `main`, use Python 3.12 and run:

```bash
python -m pip install -e 'backend[test]'
cd backend && pytest -v
```

- [ ] **Step 2: Add Android CI**

Use JDK 17 and run:

```bash
cd android
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

Do not require a Shopify token for unit tests or debug compilation.

- [ ] **Step 3: Add iOS CI**

Use a macOS runner, install XcodeGen, generate the project, create `ios/Config/Secrets.xcconfig` from a harmless test token value, and run unit tests against an available iOS 17+ simulator.

- [ ] **Step 4: Add a secret-scan safety assertion**

CI must fail if committed source contains strings matching Shopify Admin token prefixes or obvious private-key material. Keep this as a narrow repository grep/check, not a third-party security platform dependency in this slice.

- [ ] **Step 5: Run all three workflows or their local equivalents**

Expected: backend tests PASS, Android tests/build PASS, iOS tests PASS.

- [ ] **Step 6: Commit**

```bash
git add .github .gitignore
git commit -m "ci: verify backend iOS and Android foundations"
```

---

### Task 9: Document Local Setup and Verify the Slice Against the Spec

**Files:**
- Create: `README.md`
- Create: `docs/development/mobile-environments.md`
- Modify: `docs/superpowers/plans/2026-08-23-mobile-foundation-catalogue-action-slice.md` only to check completed boxes during execution.

**Interfaces:**
- Produces one reproducible setup path for backend, iOS, and Android.
- Documents the exact boundary between this slice and later plans.

- [ ] **Step 1: Document required configuration**

README must state:

```text
SHOPIFY_DOMAIN=zucrmy-sr.myshopify.com
SHOPIFY_API_VERSION=2026-07
SHOPIFY_STOREFRONT_TOKEN=<provided through local/CI configuration; never committed>
```

It must explain that `APP_QUOTE_ONLY` is an internal Shopify product tag controlling quote-only mobile behavior.

- [ ] **Step 2: Document local verification commands**

```bash
cd backend && pytest -v
cd android && ./gradlew :app:testDebugUnitTest :app:assembleDebug
cd ios && xcodegen generate && xcodebuild -project AutoSportsCarCare.xcodeproj -scheme AutoSportsCarCare -destination 'platform=iOS Simulator,name=iPhone 16 Pro' test
```

- [ ] **Step 3: Run the acceptance matrix**

Verify these behaviors on both native clients using fixtures and, when a Storefront token is available, against the connected store:

```text
price > 0 + available + no APP_QUOTE_ONLY -> Add to Cart
price = 0 -> Request Quotation
APP_QUOTE_ONLY + positive price -> Request Quotation
positive price + unavailable -> Unavailable
network failure -> visible failure state + Retry
empty Shopify result -> visible empty state
```

- [ ] **Step 4: Confirm no out-of-scope transaction exists**

Search the codebase and verify this slice contains no checkout payment implementation, customer OAuth, quotation submission, service booking write, push registration, or Admin API credential.

- [ ] **Step 5: Commit**

```bash
git add README.md docs/development docs/superpowers/plans/2026-08-23-mobile-foundation-catalogue-action-slice.md
git commit -m "docs: document mobile foundation development workflow"
```

---

## Slice Completion Criteria

This implementation plan is complete only when all of the following are true:

1. Backend tests prove the canonical Buy / Quote / Unavailable policy.
2. iOS and Android implement the same policy semantics.
3. Both clients can decode and map live Shopify Storefront product data from API version `2026-07` when configured with a valid Storefront token.
4. Both clients show explicit loading, empty, loaded, and failure states.
5. Both clients display the correct action label without creating false transactions.
6. `APP_QUOTE_ONLY` overrides a positive price.
7. A sold-out positive-price item is `Unavailable`, not `Request Quotation`, unless quote precedence applies because price is non-positive or `APP_QUOTE_ONLY` is present.
8. No Shopify Admin token, database credential, generated substitute logo, invented product data, checkout code, customer auth, quotation submission, or booking write is added.
9. Backend, Android, and iOS CI gates are green.
10. The repository is ready for the next independent plan: cart + Checkout Kit and quotation-request submission/authentication.

## Follow-On Plans After This Slice

These are separate plans/spec-execution units, not extra work hidden inside this plan:

1. Shopify cart + Checkout Kit purchase flow.
2. Customer Account API OAuth/PKCE and secure token storage.
3. FastAPI authenticated product quotation requests and history.
4. Saved vehicles + services + booking workflow.
5. Internal admin web panel for booking/quotation review.
6. Push notifications, observability, staging/production deployment, TestFlight, and Google Play release validation.
