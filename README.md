# Click Ambassador Java SDK

The official Java client for the [Click Ambassador](https://clickambassador.com) API. Click Ambassador is a
creator-distribution marketplace: businesses run clipping campaigns (paid per verified view) and ambassador campaigns
(paid per referral outcome); creators join, publish, earn and get paid. Everything a business or a creator can do in
the dashboard is an API operation, and this SDK has a typed method for each of them.

- Java 17 or later. One dependency: Jackson. HTTP goes through `java.net.http`.
- Generated from version **1.0.0** of the API document (`openapi/openapi.json`, also `Operations.API_VERSION`).
- API reference: https://clickambassador.com/developers/api

## Install

Today, from this repository's tags through [JitPack](https://jitpack.io) (no account needed):

```kotlin
// build.gradle.kts
repositories {
    mavenCentral()
    maven("https://jitpack.io")
}
dependencies {
    implementation("com.github.clickambassador:clickambassador-java:v0.1.2")
}
```

```xml
<!-- pom.xml -->
<repositories>
  <repository><id>jitpack.io</id><url>https://jitpack.io</url></repository>
</repositories>
<dependency>
  <groupId>com.github.clickambassador</groupId>
  <artifactId>clickambassador-java</artifactId>
  <version>v0.1.2</version>
</dependency>
```

From GitHub Packages, with the real coordinates (GitHub asks for a token with `read:packages` even for public packages):

```kotlin
repositories {
    mavenCentral()
    maven("https://maven.pkg.github.com/clickambassador/clickambassador-java") {
        credentials {
            username = providers.gradleProperty("gpr.user").get()
            password = providers.gradleProperty("gpr.token").get()
        }
    }
}
dependencies {
    implementation("com.clickambassador:clickambassador-java:0.1.2")
}
```

Or take the jar from the [release page](https://github.com/clickambassador/clickambassador-java/releases) and check
where it was built:

```sh
gh attestation verify clickambassador-java-0.1.2.jar --repo clickambassador/clickambassador-java
```

From Maven Central (once published): `implementation("com.clickambassador:clickambassador-java:0.1.2")`.

## Quickstart

Create a token in the dashboard under Developers, then:

```sh
export CLICKAMBASSADOR_API_KEY=ca_org_...   # or ca_cre_...
```

### As a business (organization token, `ca_org_...`)

```java
ClickAmbassador client = ClickAmbassador.fromEnv();

Me me = client.me().get();                         // who the token is, its scopes and limits
System.out.println(me.organization().name());

for (CampaignSummary campaign : client.campaigns().listAll()) {
  System.out.println(campaign.name() + " " + campaign.spendCents() + " " + campaign.currency());
}

Campaign draft = client.campaigns().create(CampaignsCreateParams.builder()
    .name("Spring launch clips")
    .type("clipping")
    .platforms(List.of("tiktok", "instagram"))
    .currency("USD")
    .budgetCents(250_000)                          // $2,500.00
    .build());

client.campaigns().publish(draft.id(), RequestOptions.dryRun());   // would it publish? changes nothing
```

### As a creator (personal token, `ca_cre_...`)

```java
ClickAmbassador client = ClickAmbassador.fromEnv();

Page<CreatorMarketplaceCampaign> open = client.marketplace().campaigns()
    .search(MarketplaceCampaignsSearchParams.builder().availableOnly(true).build());

client.creator().campaigns().join(open.data().get(0).id());

client.creator().publications().submit(CreatorPublicationsSubmitParams.builder()
    .campaignId(open.data().get(0).id())
    .socialAccountId(client.socialAccounts().list().get(0).id())
    .url("https://www.tiktok.com/@me/video/1")
    .build());

CreatorBalance balance = client.creator().balance().get();
System.out.println(balance.availableCents());
```

### The public marketplace (no token)

```java
ClickAmbassador client = ClickAmbassador.builder().build();
for (PublicCampaignCard campaign : client.publicApi().campaigns().listAll()) {
  System.out.println(campaign.name() + " by " + campaign.orgName());
}
```

Runnable versions are in [`examples/`](examples): `./gradlew example -Pname=PublicMarketplace` (also `Business`,
`Creator`).

## How the client is shaped

Method names follow the operation ids of the API: `campaigns.program.check` is `client.campaigns().program().check(id)`,
`creator.publications.submit` is `client.creator().publications().submit(params)` and the `public.*` reads are under
`client.publicApi()`. Operations for organization tokens and for creator tokens sit on the same client; the
`creator()` prefix exists only where a name would otherwise collide, as in the API. Each method's Javadoc states its
audience, scopes and flags.

- Path parameters are method arguments. Query parameters and the JSON body are one `...Params` object with a builder.
  A field you never set is not sent; a field set to `null` is sent as `null`.
- Responses are records in `com.clickambassador.models`. A call returns the `data` of the answer: a record, a
  `List`, or a `Page` for paged lists. Where a list carries more (totals, unread counts) it returns a
  `...Response` record with those fields.
- Timestamps are ISO-8601 strings (`Instant.parse(...)` reads them). Enumerations are strings, listed in the Javadoc,
  so a value added by the API does not break a released client. Unknown response fields are ignored.
- Shapes the API declares as a union (a campaign's `terms`, for one) are `JsonNode` in responses and
  any JSON-serialisable value in input.

### Authentication and configuration

```java
ClickAmbassador client = ClickAmbassador.builder()
    .apiKey("ca_org_...")                  // default: CLICKAMBASSADOR_API_KEY
    .baseUrl("https://clickambassador.com") // default: CLICKAMBASSADOR_BASE_URL, then this
    .timeout(Duration.ofSeconds(30))       // per attempt
    .maxRetries(2)
    .build();
```

An organization token acts as one member inside one organization; a creator token acts as one creator. Each
operation needs a scope (`campaigns:read`, `campaigns:write`, ...; write includes read). `client.me().get()` tells
what a token may do. Requests are sent as `User-Agent: clickambassador-java/<version>`. The client is thread-safe;
create one and share it. Calls block; run them on your own executor or on virtual threads for concurrency.

### Errors

Every failure of the API is `{ "error": { "code", "message", "details"? } }` and becomes an exception:

| Exception | Code | Status |
| --- | --- | --- |
| `UnauthorizedException` | `unauthorized` | 401 |
| `ForbiddenException` | `forbidden` | 403 |
| `NotFoundException` | `not_found` | 404 |
| `ConflictException` | `conflict` | 409 |
| `InvalidRequestException` | `invalid` | 422 |
| `RateLimitedException` | `rate_limited` | 429 |
| `InternalServerException` | `internal` | 500 |
| `UnsupportedException` | `unsupported` | 501 |

All extend `ApiException` (`status()`, `code()`, `getMessage()`, `details()` with the field paths of an `invalid`
answer, `requestId()`, `retryAfter()`). `ApiConnectionException` means the API could not be reached. Both extend
`ClickAmbassadorException`, which is unchecked.

```java
try {
  client.campaigns().publish(id);
} catch (InvalidRequestException e) {
  e.details().forEach(d -> System.out.println(d.path() + ": " + d.message()));
} catch (ApiException e) {
  System.out.println(e.code() + " " + e.getMessage() + " " + e.requestId());
}
```

### Pagination

`list(...)` returns one page (`data()`, `pagination()`); `listAll(...)` (and `searchAll(...)`) iterates every item
and fetches the following pages as it goes, whether the list is paged by offset or by page number.

```java
Page<CampaignSummary> page = client.campaigns().list(CampaignsListParams.builder().limit(50).offset(100).build());
for (CampaignSummary campaign : client.campaigns().listAll()) { ... }
```

### Retries and idempotency

A failed attempt is repeated up to `maxRetries` times (default 2) on 429, 500, 502, 503, 504 and network errors,
with exponential backoff and jitter, waiting as long as `Retry-After` says when the API sends it. The rate limit is
600 requests a minute per token.

A retry is only made when it is safe: reads, and mutating calls that carry an `Idempotency-Key`. The client
generates a key for every mutating call, so its own retries never act twice; the API replays the first result for
24 hours. Pass your own key when a retry may come from your side, after a crash for example:

```java
client.campaigns().fund(id, params, RequestOptions.idempotencyKey("fund-" + invoiceId));
```

The same key with a different request is a `ConflictException`.

### Dry run

Operations whose `Operation.dryRun()` is true (`campaigns.publish`, `campaigns.fund`, `orders.place`,
`creator.campaigns.join`, `creator.invitations.accept`, `creator.publications.submit`, `creator.payouts.request`)
take `RequestOptions.dryRun()`: the API validates and answers as the real call would, and changes nothing. Asking
any other operation for a dry run throws `IllegalArgumentException` before anything is sent.

### Money

Amounts are integer cents (`long`) next to a currency, never floating point: `budgetCents(250_000)` is 2,500.00.
Operations that move money (`campaigns.fund`, `campaigns.refund`, `orders.place`, `orders.pay`, `orders.approve`,
`participations.activity_bonus.pay`, `creator.payouts.request`) need the `money:write` scope in addition to their
own and count against the token's optional daily spending cap; over the cap they answer `ForbiddenException`.
Give an agent a token with a cap, try the call with a dry run first where it is supported, and pass an
idempotency key you can reproduce.

### Any operation by id

```java
JsonNode answer = client.request("campaigns.get", Map.of("id", campaignId));            // the whole JSON answer
Campaign campaign = client.request(Operations.CAMPAIGNS_PUBLISH, Map.of("id", campaignId), RequestOptions.dryRun());
```

The map holds path, query and body fields together. `Operations.all()` lists every operation with its method,
path, audience, scopes and flags.

## Versioning

The SDK follows semantic versioning; while it is 0.x a minor version may change the Java API. Each release states
the API document version it was generated from. The API itself only adds: operation ids, paths and field names
are permanent. Changes are in [CHANGELOG.md](CHANGELOG.md).

## Development

```sh
python3 scripts/generate.py   # rewrites src/generated from openapi/openapi.json (Python 3, no packages)
./gradlew build               # lint (-Xlint:all -Werror), tests, jar, sources and javadoc
```

Hand-written code (transport, retries, errors, pagination) is in `src/main/java`; everything in `src/generated` is
written by the generator and replaced on each run. The tests call every operation of the vendored document against
a local mock built from its schemas; `LiveExampleTest` runs the public example against the live API and is skipped
when offline.

Workflows: `ci.yml` (generated code up to date, build and tests on Java 17, 21 and 25), `sync-spec.yml` (daily:
fetches the live API document, regenerates and opens a pull request when something changed) and `release.yml` (on a
`v*` tag: build, provenance attestation, GitHub Release, GitHub Packages).

### Publishing (for maintainers)

Tag `vX.Y.Z` after setting `version` in `gradle.properties`, `Version.VERSION` and the CHANGELOG. GitHub Packages
needs nothing. For Maven Central, once:

1. Sign in at https://central.sonatype.com and add the namespace `com.clickambassador`; verify it with the DNS TXT
   record the portal shows on clickambassador.com.
2. Generate a user token there and store it as the repository secrets `MAVEN_CENTRAL_USERNAME` and
   `MAVEN_CENTRAL_PASSWORD`.
3. Create a GPG key for support@clickambassador.com, publish its public half to `keys.openpgp.org`, and store the
   armored private key and its passphrase as `MAVEN_GPG_PRIVATE_KEY` and `MAVEN_GPG_PASSPHRASE`.

With those secrets present `release.yml` signs the artifacts and uploads them to the Central Portal; without them
it skips that step with a notice.

## Links

- Developers: https://clickambassador.com/developers
- API reference: https://clickambassador.com/developers/api
- OpenAPI document: https://clickambassador.com/api/v1/openapi.json
- For agents: https://clickambassador.com/llms.txt and the MCP server at `https://clickambassador.com/api/mcp`
- Security: [SECURITY.md](SECURITY.md) (security@clickambassador.com)
- Support: support@clickambassador.com

MIT License. Copyright Click Ambassador.
