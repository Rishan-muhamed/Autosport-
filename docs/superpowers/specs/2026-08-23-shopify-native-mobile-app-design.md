# AUTO SPORTS CAR CARE — Shopify Native Mobile App V1 Design

Date: 2026-08-23
Status: Approved architecture, self-reviewed, pending user review

## 1. Purpose

Build production mobile applications for AUTO SPORTS CAR CARE for Apple App Store and Google Play, using the existing Shopify store as the commerce source of truth and a custom FastAPI service for automotive-specific workflows.

The application is a hybrid commerce + enquiry platform:

- Products with a confirmed price greater than AED 0 and a mobile sales mode that allows purchase can be added to cart and purchased through Shopify checkout.
- Products with AED 0 or an explicit quotation-only mobile sales mode cannot be purchased and instead use a quotation/enquiry workflow.
- Customers can browse services and submit service booking requests.
- A submitted service request is not an automatically confirmed appointment; the business must review and confirm it.

## 2. Platforms and Native Technology

### iOS

- Swift
- SwiftUI
- Swift Concurrency (`async/await`)
- Observation-based state management
- URLSession for HTTP networking unless an implementation requirement justifies an alternative

### Android

- Kotlin
- Jetpack Compose
- Kotlin Coroutines
- Flow
- Retrofit/OkHttp for HTTP networking

The iOS and Android applications share API contracts and business rules but do not share UI code. Each application uses native navigation, lifecycle, accessibility, and platform conventions.

## 3. System Architecture

```text
                         Shopify
                            |
             +--------------+--------------+
             |              |              |
      Storefront API   Checkout layer   Customer Account API
             |              |              |
             +--------------+--------------+
                            |
                 Native Mobile Clients
                 /                    \
          iOS SwiftUI             Android Compose
                 \                    /
                  \                  /
                        FastAPI
                            |
          +-----------------+-----------------+
          |                 |                 |
     Quotations          Bookings         Enquiries
          |                 |                 |
          +-------- App data / admin --------+
```

### Architectural boundary

Shopify remains the source of truth for commerce. The custom backend does not duplicate Shopify catalogue, cart, checkout, or order ownership.

FastAPI owns only application-specific automotive workflows that Shopify does not natively represent for this product design.

## 4. Shopify-Owned Data and Responsibilities

Shopify owns:

- Products
- Collections
- Product variants
- Product media
- Confirmed product prices
- Inventory/availability used for checkout decisions
- Mobile sales-mode metadata used to distinguish buyable from quotation-only products
- Cart
- Checkout
- Customer commerce account
- Shopify order history

The mobile clients use Shopify customer-facing APIs for catalogue, cart, checkout, customer account, and order access.

No Shopify Admin API credential is embedded in either mobile application.

## 5. FastAPI-Owned Data and Responsibilities

FastAPI owns:

- Saved customer vehicles
- Service booking requests
- Product quotation requests
- Service quotation requests
- Customer enquiry notes
- App-specific request status
- Push notification device registration
- App-specific preferences that are not Shopify commerce data

The backend validates all writes server-side. Mobile clients must not be trusted to enforce price or workflow rules on their own.

For authenticated custom workflows, FastAPI must validate trusted customer identity derived from the approved Shopify customer-authentication flow or a server-issued app session mapped to that verified identity. V1 must not create a second standalone customer-password system merely for FastAPI-owned data.

## 6. V1 Navigation

Primary bottom navigation:

1. Home
2. Products
3. Services
4. Cart
5. Account

Quotations and enquiries are contextual flows rather than an additional permanent bottom tab. They are accessible from product/service screens and from the customer account area.

## 7. Product Catalogue Flow

```text
Products
  -> Collections / categories
  -> Brands
  -> Search
  -> Product details
       -> Add to Cart, when purchasable
       -> Request Quotation, when not purchasable
```

### Mobile sales mode

V1 will use one explicit Shopify product metafield as the app-facing commerce rule:

`custom.mobile_sales_mode`

Allowed values:

- `buy`
- `quote`

If the metafield is absent, the app uses the safe fallback rule below rather than assuming a product is purchasable.

### Purchasability rule

A product/variant is eligible for the purchase path only when all required conditions are satisfied:

```text
mobile_sales_mode == buy
AND confirmed price > AED 0
AND Shopify variant is available for sale
    -> purchasing path may be enabled

mobile_sales_mode == quote
OR price <= AED 0
OR product/variant is not eligible for sale
    -> purchasing disabled
    -> quotation/enquiry enabled when quotation is applicable
```

For existing products where `custom.mobile_sales_mode` has not yet been populated:

```text
price <= AED 0 -> quote
price > AED 0 -> do not expose purchase until sales mode is resolved during migration
```

This conservative migration rule prevents a non-zero draft or incorrectly configured product from becoming purchasable solely because it has a price.

The app must refresh current price, sales mode, and availability before a purchase-dependent action. Cached catalogue information may be displayed for browsing, but stale cached data must not be treated as authoritative for checkout.

## 8. Cart and Checkout

Cart is Shopify-owned.

Expected flow:

```text
Product variant
  -> Add to Shopify cart
  -> Cart review
  -> Shopify checkout URL/session
  -> Shopify checkout presentation
  -> Order completion in Shopify
```

The native apps must not recreate payment processing or store card details.

Checkout remains under Shopify's supported checkout mechanism.

## 9. Customer Authentication and Account

Customer commerce authentication uses Shopify's customer-account mechanism suitable for mobile/public clients.

The mobile apps must not contain private Shopify credentials.

Account features in V1:

- Sign in/sign out
- Customer profile display
- Shopify order history
- Saved vehicles
- Quotation/enquiry history
- Service request history
- Notification preferences supported by the app

The implementation must use secure platform credential/session storage appropriate to each OS.

Custom FastAPI account data must be keyed to the verified Shopify customer identity or an internal immutable user identifier mapped to that verified identity; matching by editable display name alone is not allowed.

## 10. Services Structure

The Services area exposes the business service catalogue to customers.

V1 service interaction:

```text
Services
  -> Service category
  -> Service detail
  -> Start service request
  -> Select or add vehicle
  -> Preferred date
  -> Customer notes
  -> Optional supporting photos when required by the service flow
  -> Submit
```

A service request is not an automatically guaranteed workshop slot.

Initial request status:

`REQUESTED`

Authorized business review can transition a request to:

- `CONFIRMED`
- `NEEDS_INFORMATION`
- `DECLINED`
- `CANCELLED`

A confirmed state must be produced by an authorized business-side action, not by the customer's device.

## 11. Quotation and Enquiry Flow

### Product quotation

```text
Product
  -> Request Quotation
  -> Variant, if applicable
  -> Quantity
  -> Customer notes
  -> Submit
  -> Quotation Request ID
  -> Business review
```

### Service quotation

```text
Service
  -> Request quotation/service assessment
  -> Vehicle details
  -> Requested work
  -> Notes/photos when appropriate
  -> Submit
  -> Request ID
  -> Business review
```

The application must not invent a price, warranty, completion time, appointment availability, or quotation result before the business has confirmed it.

Quotation workflow states for V1:

- `REQUESTED`
- `NEEDS_INFORMATION`
- `QUOTED`
- `DECLINED`
- `CANCELLED`

A `QUOTED` state means the business has supplied quotation information; it does not imply that payment, booking, or work completion has occurred.

## 12. Saved Vehicles

A customer can maintain vehicles for faster booking and quotation requests.

A saved vehicle record is app-owned rather than Shopify product/order data.

V1 fields:

- Nickname/label: optional
- Make: required
- Model: required
- Model year: required
- Registration/plate: optional
- VIN/chassis number: optional and collected only when genuinely needed
- Customer notes: optional

Vehicle fields must be validated in the backend. Sensitive vehicle identifiers must not be made mandatory for ordinary browsing or simple enquiries.

## 13. App-Specific Admin Web Panel

V1 requires a small internal web admin for custom workflows.

### Shopify Admin remains responsible for

- Products
- Product media
- Prices
- Inventory
- Shopify orders
- Commerce configuration
- Mobile sales-mode metafield values

### AUTO SPORTS CAR CARE app admin is responsible for

- Service requests
- Booking review and status
- Product quotation requests
- Service quotation requests
- Saved-vehicle context required for a request
- Enquiry notes/status
- App notification actions related to these custom workflows

The custom admin must not become a second product catalogue management system.

## 14. Offline and Error Behaviour

Every network-backed feature must have explicit user states rather than a generic indefinite spinner.

Minimum states:

- `loading`
- `loaded`
- `empty`
- `offline`
- `authenticationRequired`
- `requestFailed`

Previously loaded public catalogue data may be cached for browsing.

The following must be treated as online/current-state operations:

- Price-dependent purchase decisions
- Mobile sales-mode check before purchase
- Variant availability
- Cart mutation
- Checkout
- Authentication-sensitive customer data
- Booking submission
- Quotation submission

Failed writes must not be displayed as successfully submitted.

## 15. Security Requirements

- Never embed Shopify Admin API credentials in iOS or Android.
- Never embed database credentials in mobile applications.
- Store mobile sessions/tokens in platform-appropriate secure storage.
- Validate custom workflow authorization on FastAPI.
- Validate all request payloads server-side.
- Use TLS for all production network traffic.
- Use signed/direct upload mechanisms for customer photos rather than exposing unrestricted storage credentials.
- Do not log authentication secrets, checkout secrets, or sensitive tokens.
- Separate development, staging, and production configuration.
- Production secrets are injected through deployment configuration and are not committed to source control.
- Do not trust product price, sales mode, customer ID, booking status, or quotation status supplied only by the client when a server/Shopify source can verify it.

## 16. Push Notifications

Architecture must be notification-ready in V1.

- iOS: Apple Push Notification service (APNs)
- Android: Firebase Cloud Messaging (FCM)
- FastAPI stores app device registration needed to address notifications.

Initial useful notification events include business-confirmed changes such as booking status or quotation status.

Notification content must not falsely state that work, an appointment, a price, or a quotation is confirmed unless the backend state says so.

## 17. Environment Strategy

Minimum environments:

- Development
- Staging
- Production

Environment-specific values include API base URLs, Shopify client configuration, logging level, notification setup, and feature configuration.

The production bundle/application configuration must not accidentally point to staging services.

## 18. Testing Strategy

### Unit tests

Cover at minimum:

- Mobile sales-mode rule
- Purchasability rule
- AED 0 quotation fallback
- Product/variant mapping
- Booking state transitions
- Quotation state transitions
- Input validation
- View-model/state reducers where applicable

### API contract tests

Cover:

- Mobile-to-FastAPI contracts
- Authentication requirements
- Customer identity mapping
- Booking submission
- Quotation submission
- Saved vehicle CRUD required by V1
- Error payload compatibility

### Integration tests

Cover:

- Shopify catalogue loading
- Product metafield/sales-mode loading
- Cart creation/mutation
- Checkout handoff
- Customer account authentication
- Order history retrieval
- FastAPI custom workflows

### UI tests

Both platforms must cover critical happy paths and failure states:

- Product discovery
- Product detail
- Add to cart
- Quotation instead of purchase for AED 0
- Quotation instead of purchase for explicit `quote` sales mode
- Booking/service request submission
- Authentication-required flows
- Offline/request failure presentation

### Release validation

- iOS TestFlight validation
- Google Play Internal Testing
- Physical-device validation on supported phone classes
- Checkout validation against production-equivalent Shopify configuration before public submission

## 19. Observability and Operations

Production must include:

- Crash/error monitoring for mobile apps
- Backend structured error logging
- API health monitoring
- Request correlation identifiers for custom backend operations
- Safe operational logs that exclude secrets

Operational monitoring is required from the first public release rather than added only after failures occur.

## 20. V1 Scope

Included:

- Native iOS application
- Native Android application
- Shopify product catalogue
- Collections/categories
- Brands/search presentation based on Shopify data
- Product detail
- Explicit buy/quote product sales mode
- Confirmed-price purchase flow
- AED 0 / quotation-only enquiry flow
- Shopify cart
- Shopify checkout
- Customer account/login
- Shopify order history
- Services catalogue
- Service booking/request workflow
- Saved vehicles
- Quotation/enquiry history
- Push-ready architecture
- Internal custom-workflow admin panel
- Development/staging/production separation
- App Store and Google Play release pipelines/validation

## 21. Explicitly Out of V1

The following are intentionally deferred until the commerce and service-request foundation is stable:

- 3D Studio
- AR vehicle preview/configuration
- Advanced B2B pricing engine
- Internal accounting/invoicing platform
- Full ERP functionality
- Replacing Shopify Admin with a custom product/order admin

These can be added as later modules without changing the V1 ownership boundary.

## 22. Brand and Content Rules

The application must use the original AUTO SPORTS CAR CARE brand assets supplied/approved for production use.

Do not generate, redraw, recolour, or substitute the company logo.

Do not invent product information, prices, warranties, service promises, reviews, certifications, completion dates, availability, or business claims.

Shopify product data should remain the source for commerce product information unless an explicitly approved business rule says otherwise.

## 23. Acceptance Criteria for V1 Architecture

The architecture is acceptable when:

1. A Shopify product with `custom.mobile_sales_mode = buy`, a valid purchasable variant, availability for sale, and confirmed price greater than AED 0 can reach Shopify checkout from both native apps.
2. A product with price less than or equal to AED 0 or `custom.mobile_sales_mode = quote` cannot be purchased and instead exposes a quotation/enquiry action where applicable.
3. A product missing its migration-time sales-mode value does not become purchasable solely because it has a non-zero price.
4. Customer authentication can access account/order functions without private Shopify credentials being shipped in the app.
5. FastAPI-owned customer records map to verified customer identity rather than an editable display name.
6. A customer can submit a service request with vehicle context, and the request initially remains unconfirmed until business review.
7. Custom requests are stored/validated by FastAPI and visible to the internal admin workflow.
8. Network failures and offline states do not masquerade as successful writes.
9. Development, staging, and production configuration are separated.
10. Critical commerce and custom-service paths are covered by automated tests and release-device validation.
11. The iOS build is suitable for TestFlight/App Store submission and the Android build is suitable for Play Internal Testing/production submission.

## 24. Implementation Direction

After this specification is reviewed, implementation planning will break the work into independently testable delivery slices rather than attempting the entire platform in one change.

The first implementation slice should establish repository structure, environment configuration, API contracts, CI/test foundations, and one thin end-to-end vertical path before expanding feature breadth.
