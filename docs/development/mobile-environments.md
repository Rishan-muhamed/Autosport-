# Mobile Environment Configuration

## Environments

The mobile platform uses three logical environments:

| Environment | Purpose | Secrets | Store/data expectation |
| --- | --- | --- | --- |
| Development | Local engineering and unit tests | Local only | Test fixtures or developer-authorized Storefront access |
| Staging | Integration and release-candidate validation | CI/deployment secrets | Production-equivalent configuration without publishing a production release |
| Production | App Store / Google Play customer builds | Release-secret stores only | Approved live Shopify and backend endpoints |

Never hard-code production secrets in Swift, Kotlin, Gradle files, Xcode project files, or repository documentation.

## Shopify values

The foundation uses these configuration keys on both platforms:

```text
SHOPIFY_DOMAIN
SHOPIFY_API_VERSION
SHOPIFY_STOREFRONT_TOKEN
```

Current non-secret defaults:

```text
SHOPIFY_DOMAIN=zucrmy-sr.myshopify.com
SHOPIFY_API_VERSION=2026-07
```

`SHOPIFY_STOREFRONT_TOKEN` is required at runtime for live catalogue access and has no committed production value.

## iOS

`ios/Config/Base.xcconfig` contains non-secret values and optionally includes `Secrets.xcconfig`.

Local setup:

```bash
cp ios/Config/Secrets.example.xcconfig ios/Config/Secrets.xcconfig
```

`ios/Config/Secrets.xcconfig` is ignored by Git.

The generated application Info.plist exposes the three Shopify configuration values to `AppConfiguration`. Missing or blank required values produce an explicit configuration error rather than an invalid network request.

## Android

Android reads values in this order:

1. Gradle property
2. Environment variable
3. Non-secret default for domain/API version only

The Storefront token has no default. `AppConfig.fromBuildConfig()` rejects blank domain, API version, or token before a live request is created.

## Product action policy

`APP_QUOTE_ONLY` is an internal product tag. Both native clients apply identical precedence:

```text
APP_QUOTE_ONLY OR price <= 0 => quote
else unavailable from Shopify => unavailable
else => buy
```

A positive price does not override `availableForSale=false`.

## Release safety

Before a production build:

- confirm production bundle/application IDs
- confirm production API base URLs
- inject production Storefront credentials from the release secret store
- confirm no development/staging endpoint is embedded
- run unit and integration tests
- validate checkout only in the dedicated checkout implementation slice
- do not include a substitute/generated company logo; use the original approved asset only
