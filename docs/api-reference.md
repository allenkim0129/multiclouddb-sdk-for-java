# API Reference

The Multicloud DB SDK publishes Javadoc for the public API surface.

---

## Core Package: `com.multiclouddb.api`

The `multiclouddb-api` module is the only compile-time dependency your
application needs. All types in `com.multiclouddb.api.*` are the portable
contract.

This reference describes the development Map API. Use the exact source-installed
[module versions](getting-started.md#2-add-dependencies), not older beta
dependencies with these signatures. Additional application libraries are needed
only when your own object mapping uses them.

### Key Types

| Type | Description |
|------|-------------|
| `MulticloudDbClient` | The main client interface - CRUD, query, provisioning, and capabilities |
| `MulticloudDbClientFactory` | Creates a client by discovering providers via `ServiceLoader` |
| `MulticloudDbClientConfig` | Builder-pattern configuration for provider, connection, and auth |
| `ResourceAddress` | A `(database, collection)` pair targeting a container/table |
| `MulticloudDbKey` | A `(partitionKey, sortKey)` identity for every document |
| `QueryRequest` | Query input with expression, parameters, pagination, and partition scoping |
| `QueryPage` | Query result: items, continuation token, and diagnostics |
| `OperationResponse<T>` | Non-page result plus common diagnostics; read absence has null result and `NOT_FOUND` outcome |
| `DocumentResult` | Point-read payload inside the response: mutable detached `Map<String, Object>` and optional metadata |
| `DocumentMetadata` | Write timestamps, TTL expiry, and version/ETag |
| `CapabilitySet` | Runtime introspection of supported provider capabilities |
| `MulticloudDbException` | Structured error with portable error category |
| `OperationOptions` | Per-operation timeout, TTL, and metadata controls |
| `OperationDiagnostics` | Wrapper start/end, monotonic duration, outcome, native status/domain and available resource consumption |
| `ResourceConsumption` | Observed amount with resource unit and coverage; absent is distinct from measured zero |

### Query Expression Types

| Type | Description |
|------|-------------|
| `Expression` | AST node interface for parsed query expressions |
| `ExpressionParser` | Parses portable expression strings into an AST |
| `ExpressionValidator` | Validates parameter bindings and function signatures |
| `ExpressionTranslator` | SPI - translates AST to provider-native query syntax |
| `TranslatedQuery` | Translation result: query string + bound parameters |

### Change Feed (deferred)

The `com.multiclouddb.api.changefeed` package, `listCursors` / `readChanges`,
cursor persistence and `changeFeed(...)` configuration are not included in this
release's binary, sources or Javadoc artifacts. This is a breaking removal for
older beta callers. All providers report `CHANGE_FEED` and
`EXTENDED_CHANGE_FEED_HISTORY` as unsupported. Reintroduction is deferred until
the cursor API in
[microsoft/multiclouddb-sdk-for-java#134](https://github.com/microsoft/multiclouddb-sdk-for-java/pull/134)
is ready; no runtime opt-in is available.

### Payloads and ownership

- Writes take non-null `Map<String, Object>` with the
  [supported neutral values](guide.md#supported-values-and-numeric-precision).
  Do not mutate inputs during a synchronous call; the SDK does not retain them.
  Numeric document inputs are exactly Integer/Long in inclusive
  `[-9007199254740991, 9007199254740991]`, or finite Double that is zero or has
  inclusive absolute magnitude `[1E-130, 9007199254740991]`. Invalid inputs fail
  with non-retryable `INVALID_REQUEST` before provider I/O; no coercion is applied.
- `QueryPage.items()` is `List<Map<String, Object>>`. Its list and row Maps are
  shallow read-only copies; nested containers remain mutable. Query parameter
  coercion is not the document-write validation contract.
- Direct `DocumentResult` constructors retain their supplied data.

---

## Building Javadoc Locally

Generate the full API documentation with:

```bash
mvn javadoc:javadoc -pl multiclouddb-api
```

The generated HTML is written to:

```
multiclouddb-api/target/apidocs/index.html
```

Open this file in a browser to explore the full Javadoc with cross-references
and search.

---

## SPI Package: `com.multiclouddb.spi`

Provider implementors use the SPI interfaces - application code should not
import from this package.

| Type | Description |
|------|-------------|
| `MulticloudDbProviderAdapter` | Factory SPI - creates a provider client from config |
| `MulticloudDbProviderClient` | Implementation SPI - CRUD + query + provisioning |
| `SdkUserAgent` | Builds the canonical user-agent header token |
