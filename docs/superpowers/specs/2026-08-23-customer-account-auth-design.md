# AUTO SPORTS CAR CARE — Customer Account & Authentication Design

Date: 2026-08-23
Status: Approved design sections; written-spec review pending
Parent spec: `docs/superpowers/specs/2026-08-23-shopify-native-mobile-app-design.md`

## 1. Purpose

Add production customer authentication and account identity to the native iOS and Android applications after the Shopify catalogue/cart/checkout foundation.

This subsystem establishes the identity boundary required by later V1 features:

- Product quotation submission and history
- Saved vehicles
- Service booking/request submission and history
- Customer-specific ASCC app data
- Shopify customer profile and order history
- Authenticated buyer context for Shopify checkout where supported

The application remains browseable without login. Authentication is required only when a feature needs durable customer identity.

## 2. Locked Product Decision

### Guest access remains available for

- Home
- Product catalogue
- Product details
- Services catalogue
- Public service details
- Cart
- Ordinary Shopify checkout

### Shopify customer sign-in is required for

- Request Quotation submission
- Service Booking / Service Request submission
- Saved Vehicles
- Quotation history
- Service request / booking history
- Shopify order history
- Account/profile functions

A customer is not forced to create or use an account merely to browse products or complete an ordinary Shopify purchase when Shopify permits guest checkout.

## 3. Architecture

```text
Native iOS / Android
        |
        | guest browsing
        +------------------------------> Shopify Storefront / Checkout
        |
        | protected customer action
        v
Shopify Customer Account OAuth 2.0 + PKCE
        |
        | verified Shopify customer session
        +------------------------------> Customer Account API
        |                                  - profile
        |                                  - orders
        |
        v
POST /auth/exchange
        |
        | FastAPI verifies Shopify session
        | and derives immutable Shopify Customer GID
        v
ASCC customer mapping
        |
        v
ASCC short-lived API session
        |
        +--> Quotes
        +--> Saved Vehicles
        +--> Service Requests / Bookings
```

Shopify owns customer commerce identity, profile, addresses, and orders. FastAPI owns only ASCC-specific customer records and maps them to the verified Shopify customer identity.

No second ASCC username/password system is introduced.

## 4. Shopify Customer Account Client Type

The native applications are OAuth public clients. They cannot keep a client secret confidential and therefore must use OAuth 2.0 Authorization Code flow with PKCE.

Required protections:

- PKCE using `S256`
- Cryptographically random `state`
- OIDC `nonce`
- Exact redirect URI matching
- System authentication browser/session rather than an embedded credential form
- No Shopify client secret shipped in either app

The expected authorization scopes for this V1 slice are:

```text
openid email customer-account-api:full
```

The implementation must request no broader scope than the approved Customer Account API integration requires.

## 5. Shopify Endpoint Discovery

Authentication and customer API hosts must not be hardcoded.

Before authentication, the app retrieves:

```text
GET https://<storefront-domain>/.well-known/openid-configuration
```

and obtains at minimum:

- `authorization_endpoint`
- `token_endpoint`
- `end_session_endpoint`
- `jwks_uri`
- `issuer`

Before Customer Account GraphQL requests, the app retrieves:

```text
GET https://<storefront-domain>/.well-known/customer-account-api
```

The discovery response identifies the correct customer-account API host, including cases where Shopify uses a configured customer-account or vanity domain.

For schema reproducibility, this implementation slice targets Customer Account API `2026-07`. The discovered API host is used while the GraphQL version is kept explicitly on the approved `2026-07` contract rather than silently following a future latest schema.

Discovery data may be cached for the app session, but authentication must recover by rediscovering endpoints when cached endpoint configuration is invalid or no longer reachable.

## 6. Mobile Redirect Requirement

The mobile OAuth callback must use a Shopify-approved mobile callback URI configured in the store's Customer Account API application settings.

For mobile public clients, the callback scheme must follow Shopify's mobile authorization requirement using a universally unique custom scheme. AUTO SPORTS CAR CARE will use this deterministic pattern:

```text
shop.<shop_id>.autosportscarcare://oauth/callback
```

`<shop_id>` is not client-selected data; it is the Shopify shop identifier resolved from the connected store's Customer Account configuration / issuer during implementation. The final literal URI must be registered identically in Shopify, iOS, and Android configuration before production authentication is enabled.

A generic web callback URL or an arbitrary unregistered deep link must not be substituted for the mobile callback.

## 7. Authorization Flow

```text
Protected action requested
        |
        v
Generate state + nonce + PKCE verifier
        |
        v
Discover authorization endpoint
        |
        v
Open Shopify authorization in system browser session
        |
        v
Customer authenticates with Shopify
        |
        v
App receives authorization code callback
        |
        +--> verify returned state
        |
        v
Exchange authorization code at discovered token endpoint
        |
        +--> include code_verifier
        |
        v
Receive Shopify access_token + refresh_token + id_token + expires_in
        |
        +--> validate expected nonce from id_token
        |
        v
Query Customer Account API / exchange identity with FastAPI
```

If `state`, redirect URI, nonce, or PKCE verification fails, authentication fails closed.

## 8. Shopify Token Lifecycle

The current Customer Account API token response includes:

- `access_token`
- `refresh_token`
- `id_token`
- `expires_in`

The mobile client stores authentication material only in platform-secure credential storage.

When the Shopify access token expires, the app first uses the Shopify refresh token against the discovered token endpoint. A confidential-client Authorization header is not used by the public mobile client.

If refresh fails because the session/refresh credential is invalid, revoked, or otherwise requires reauthentication, the app starts a new interactive authorization flow.

`prompt=none` can be used only as an optional silent OIDC session check/re-authorization mechanism when useful; it is not the primary token-renewal mechanism for this design because Shopify supplies a refresh token to the public client flow.

No Shopify access, refresh, or ID token is written to normal application logs, analytics events, crash breadcrumbs, or unencrypted preferences.

## 9. Platform Authentication Integration

### iOS

Use a system authentication session appropriate for OAuth/OIDC, such as `ASWebAuthenticationSession`.

Sensitive Shopify credentials and ASCC session credentials are stored in Keychain.

### Android

Use the system browser / Custom Tabs compatible OAuth authorization flow rather than an embedded WebView login form.

Sensitive Shopify credentials and ASCC session credentials are stored through Android platform-secure, Keystore-backed storage.

Both platforms implement the same authentication state model and backend contract while using native platform lifecycle APIs.

## 10. FastAPI Identity Exchange

FastAPI exposes:

```text
POST /auth/exchange
POST /auth/refresh
POST /auth/logout
GET  /me
```

### `POST /auth/exchange`

Purpose: convert a valid Shopify-authenticated customer session into a scoped ASCC API session.

The request carries the Shopify Customer Account access token in the HTTPS `Authorization: Bearer <token>` header. It must never be put in a URL/query parameter.

FastAPI verifies the token by calling the discovered/pinned Shopify Customer Account GraphQL endpoint and reading the authenticated `customer.id`. It derives the customer identity from Shopify itself.

FastAPI must not trust a `customer_id`, email address, display name, or customer GID supplied independently by the phone as identity proof.

The server resolves:

```text
Shopify authenticated session
        |
        v
Customer Account API
        |
        v
customer.id (immutable Shopify Customer GID)
        |
        v
ASCC customer mapping
```

Shopify tokens received for exchange are treated as transient verification material and are not copied into business records or session database rows.

## 11. ASCC Customer Mapping

Minimum internal record:

```text
ASCCCustomer
- id: UUID primary key
- shopify_customer_gid: string UNIQUE NOT NULL
- created_at
- updated_at
```

The immutable Shopify Customer GID is the external identity key.

The backend must not map ownership by:

- customer display name
- editable email alone
- phone number alone
- device identifier
- client-supplied customer UUID

Repeated exchange for the same Shopify customer must resolve to the same ASCC customer mapping. Different Shopify customer GIDs must never resolve to the same ASCC customer record.

Shopify profile/address/order data remains Shopify-owned and is not duplicated into the ASCC customer table as a second authority.

## 12. ASCC Session Model

After successful Shopify identity verification, FastAPI issues its own scoped session for FastAPI-owned data.

V1 locks the session representation as follows:

```text
ASCC access token
- signed JWT
- algorithm: HS256
- signing key: dedicated random 256-bit server secret
- lifetime: 15 minutes
- claims: sub=<ASCC customer UUID>, sid=<session UUID>, iss, aud, iat, exp

ASCC refresh credential
- opaque 32-byte cryptographically random value encoded URL-safe
- rotating
- maximum session lifetime: 30 days
- raw credential stored only on the device in secure credential storage
- server stores SHA-256(refresh credential) plus session metadata, never the raw value
```

The access JWT signing key is generated as a production secret and is never committed to Git or shipped to either mobile app. FastAPI accepts only `HS256` for these ASCC access JWTs and rejects tokens advertising any other algorithm.

Minimum server-side session metadata:

```text
ASCCSession
- id: UUID primary key
- customer_id: UUID foreign key
- refresh_hash: bytes/string UNIQUE
- created_at
- expires_at
- last_rotated_at
- revoked_at: nullable
```

Every successful ASCC refresh rotates the refresh credential. The replaced credential becomes invalid.

If reuse of an already-rotated refresh credential is detected, the affected session chain is revoked rather than accepted.

The 30-day limit is a maximum ASCC app-session lifetime, not proof that a Shopify session is still active forever. When the ASCC session expires or is revoked, the client must establish trusted Shopify identity again before creating a new ASCC session.

## 13. Backend Authorization Rule

Customer-owned FastAPI endpoints derive the customer from the verified ASCC session.

Future routes follow this pattern:

```text
Authorization: Bearer <ASCC access token>

GET  /quotes
POST /quotes
GET  /vehicles
POST /vehicles
GET  /bookings
POST /bookings
```

These endpoints do not accept a trusted ownership field such as:

```text
customer_id = <arbitrary client value>
```

The ownership path is:

```text
ASCC bearer token
    -> validated JWT/session
    -> internal ASCC customer UUID
    -> owned records
```

An authenticated customer can only read or mutate records owned by that derived identity unless a later explicitly authorized staff/admin role is introduced.

## 14. Account UX

The V1 Account screen contains:

- Profile
- Orders
- Quotations
- Saved Vehicles
- Service Requests
- Sign Out

Ownership split:

```text
Shopify Customer Account API
- Profile
- Orders

FastAPI
- Quotations
- Saved Vehicles
- Service Requests / Bookings
```

The mobile app composes these sources into one Account experience without copying Shopify order history into the FastAPI database.

## 15. Protected-Action Resume

If a guest starts a protected action, authentication interrupts the action but must not discard the safe draft context.

Example:

```text
Product -> Request Quotation
        -> authentication required
        -> Shopify sign-in
        -> success
        -> return to same quotation draft
```

The same rule applies to service request/booking and saved-vehicle actions.

Draft state may include non-sensitive fields such as:

- selected Shopify product/variant identifier
- requested quantity
- selected service identifier
- non-sensitive notes already entered

Sensitive authentication credentials must never be placed in the draft-resume payload.

If the customer cancels login, the app returns safely to the prior screen/draft without pretending the protected action was submitted.

## 16. Authentication State Model

Minimum application states:

```text
guest
authorizing
authenticated
renewing
expired
failed
signingOut
```

Failure reasons presented/handled distinctly include:

- customer cancelled login
- no network connection
- endpoint discovery failed
- OAuth state mismatch
- OAuth/PKCE token exchange rejected
- nonce validation failed
- Shopify token expired/revoked
- Customer Account API unavailable
- FastAPI identity exchange failed
- ASCC access session expired
- ASCC refresh rejected/revoked

The UI must never represent a failed exchange as an authenticated state.

## 17. Sign Out

Sign-out is a coordinated operation.

The app will:

1. Call/reach Shopify's discovered `end_session_endpoint` using the required `id_token_hint`. For mobile clients, Shopify may return a successful API response rather than a browser redirect.
2. Revoke/close the current ASCC device session through `POST /auth/logout` when network access is available.
3. Delete Shopify tokens from Keychain / Keystore-backed storage.
4. Delete ASCC session credentials from secure storage.
5. Remove cached authenticated profile/order/customer data.
6. Preserve only non-sensitive public catalogue cache and unrelated guest cart state where valid.

Local credential deletion is mandatory even if a remote logout request fails due to network loss. A failed remote revocation is recorded as a recoverable server/session condition rather than leaving raw credentials on the device.

## 18. Checkout Buyer Identity

Guest Shopify checkout remains supported.

When a customer is authenticated, the commerce layer may use Shopify's supported authenticated-buyer checkout mechanism so checkout can associate the buyer with the customer account and prefill eligible information.

The exact checkout-authentication call must follow the Checkout Kit / Storefront API capability available in the pinned production dependency at implementation time.

The app must not invent a custom payment-authentication bridge. Payment, taxes, and order creation remain Shopify-owned.

## 19. Security Requirements

Mandatory controls:

- OAuth Authorization Code + PKCE for mobile public clients
- PKCE `S256`
- `state` validation
- OIDC nonce generation and validation
- Discovered Shopify endpoints rather than hardcoded auth hosts
- Shopify-approved registered mobile callback URI
- No Shopify client secret in mobile builds
- No Shopify Admin API token in mobile builds
- No database credentials in mobile builds
- HTTPS for all production traffic
- Keychain / Keystore-backed secure credential storage
- No auth credentials in standard logs, analytics, screenshots, or crash breadcrumbs
- Server-side derivation of customer ownership
- Unique Shopify Customer GID mapping
- Short-lived ASCC access tokens
- Rotating ASCC refresh credentials
- Revocation on detected refresh reuse
- Rate limiting on authentication exchange/refresh endpoints
- Generic external authentication errors that do not leak internal token validation details

## 20. Privacy / Data-Minimization Rules

FastAPI stores only identity data needed to associate ASCC-owned records with a verified Shopify customer.

Do not duplicate full Shopify customer profiles or order histories merely for convenience.

Do not persist OAuth `state`, PKCE verifier, Shopify tokens, or ID tokens longer than necessary for their intended lifecycle.

Application analytics must use a non-secret app analytics identifier if analytics are added later; raw authentication tokens or Shopify Customer GIDs must not be used as analytics event properties by default.

## 21. Testing Requirements

The subsystem cannot merge until Backend CI, iOS CI, and Android CI pass on the same commit.

### Backend tests

- Valid Shopify customer proof -> successful `/auth/exchange`
- Invalid Shopify proof -> rejected
- Expired/revoked Shopify proof -> rejected
- Shopify API verification failure -> no ASCC identity/session issued
- Repeated exchange for one Shopify GID -> same ASCC customer
- Two different Shopify GIDs -> different ASCC customers
- Client-supplied customer identifier cannot override verified identity
- Valid ASCC access token -> `/me` succeeds
- Expired ASCC access token -> rejected
- Valid ASCC refresh -> new access + rotated refresh credentials
- Already-rotated refresh reuse -> rejected and session chain revoked
- Logout -> refresh no longer accepted
- Authentication endpoints are rate-limitable/testable

### iOS tests

- Discovery response parsing
- Authorization request includes required scopes, state, nonce, PKCE challenge
- Callback rejects state mismatch
- Token exchange sends code verifier
- Shopify token response stores credentials only through secure-store abstraction
- Refresh-token renewal path
- Failed refresh -> interactive authentication-required state
- Protected action resumes after successful login
- Cancelled login preserves safe draft state
- Sign-out clears secure authentication state
- Account routing distinguishes Shopify vs FastAPI data ownership

### Android tests

Equivalent behavioral coverage to iOS:

- discovery
- OAuth request construction
- PKCE/state/nonce
- token exchange
- secure-store abstraction
- Shopify refresh flow
- protected-action resume
- cancellation behavior
- sign-out cleanup
- source-of-truth routing

### Security regression checks

CI scans must continue to ensure mobile source/build configuration does not commit or embed:

- Shopify Admin token
- Shopify client secret
- database password/URL secret
- production signing key
- raw test/customer authentication credential

## 22. Not Included in This Authentication Slice

This subsystem establishes identity and Account/Profile/Orders access but does not yet implement the complete business workflows that consume it.

Deferred to subsequent tested slices:

- Saved Vehicle CRUD UI/API
- Product quotation submission/history
- Service request/booking submission/history
- Staff/admin workflow UI
- Push device registration/notifications
- Advanced customer preferences
- 3D/AR
- Accounting/ERP

## 23. Acceptance Criteria

This subsystem is complete when all of the following are true:

1. A guest can browse and shop without being forced to authenticate.
2. A protected ASCC action triggers Shopify customer authentication.
3. iOS and Android use a Shopify public-client OAuth + PKCE flow with registered mobile callbacks.
4. Shopify endpoints are discovered dynamically.
5. A successful token response is securely stored and renewable with the Shopify refresh token.
6. FastAPI derives the Shopify Customer GID from verified Shopify authentication rather than trusting a client-provided customer ID.
7. One Shopify Customer GID maps to exactly one internal ASCC customer.
8. FastAPI issues scoped, 15-minute HS256 access JWTs plus rotating opaque refresh credentials for ASCC-owned APIs.
9. Sign-out removes local credentials and revokes the ASCC session where possible.
10. Profile/orders stay Shopify-owned; quotes/vehicles/bookings stay FastAPI-owned.
11. A protected draft resumes after successful authentication without exposing auth credentials in draft state.
12. Backend, iOS, and Android authentication tests pass together on the same merge candidate.

## 24. Implementation Order After Spec Approval

The implementation plan should execute this subsystem in dependency order:

1. Shared authentication contracts and FastAPI identity/session model
2. Shopify discovery + OAuth/PKCE core
3. iOS secure session/authentication client
4. Android secure session/authentication client
5. FastAPI `/auth/exchange`, `/auth/refresh`, `/auth/logout`, `/me`
6. Account/Profile/Orders read path
7. Protected-action routing/resume
8. Authenticated checkout buyer context where supported by the pinned Checkout Kit versions
9. CI security checks and full cross-platform verification

Only after this authentication slice is green and merged should Saved Vehicles, Quotations, and Services/Bookings rely on the authenticated customer identity.
