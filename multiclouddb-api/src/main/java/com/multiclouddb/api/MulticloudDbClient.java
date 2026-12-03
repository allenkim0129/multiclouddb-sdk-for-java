// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.

package com.multiclouddb.api;

import java.util.List;
import java.util.Map;

/**
 * Portable client interface for CRUD + query operations across cloud database
 * providers.
 * <p>
 * All operations use a provider-neutral <strong>synchronous</strong> contract.
 * Provider selection is configuration-only — no code changes are required to
 * switch providers. Async APIs are out of scope for v1.
 * <p>
 * There are no code-level escape hatches. Diagnostics and provider-specific
 * opt-ins are controlled via {@link MulticloudDbClientConfig} only.
 * Completed operations expose common diagnostics through {@link OperationResponse},
 * {@link QueryPage}, {@link ChangeFeedPage}, or a typed {@link MulticloudDbException}.
 * Existing ordinary Java validation exceptions retain their behavior.
 *
 * <h2>Document values and ownership</h2>
 * The document Map passed to create, update, or upsert may contain supported
 * neutral Maps, Lists and scalar values. A null root or unsupported value is
 * rejected with {@code INVALID_REQUEST} before native I/O; empty Maps and nested
 * nulls are valid. Applications map their objects explicitly.
 * <p>
 * Numeric document inputs must be exactly Integer, Long or Double. Integers
 * must lie within [-9007199254740991, 9007199254740991], inclusive. Double must
 * be finite and zero or have absolute value within [1E-130, 9007199254740991],
 * inclusive. Negative zero is allowed without a sign-preservation guarantee.
 * The same rules apply to nested values; violations fail with non-retryable
 * {@code INVALID_REQUEST} before provider I/O without implicit conversion.
 * These write rules do not restrict query inputs or reads.
 * Existing readable documents may be rejected when written back.
 * <p>
 * Numeric input acceptance does not promise original Java subtypes or exact decimal scale.
 * Consider String representations when exact large integers or decimal precision
 * are required; this changes numeric sorting and aggregation semantics.
 * See the <a href="https://microsoft.github.io/multiclouddb-sdk-for-java/guide/#supported-values-and-numeric-precision">numeric
 * bounds, migration guidance and supported values</a> before selecting field representations.
 * <p>
 * Callers must not mutate the input Map or its nested containers during the
 * entire synchronous call, including retries. The SDK does not mutate caller
 * data or retain it after the call returns. Write validation permits at most
 * 32 nested Map/List levels below the root Map (depth zero), including empty
 * containers. Native SDKs/services enforce size limits; passing input validation
 * does not guarantee storage success.
 * Returned point-read data is detached and mutable; queries retain
 * the ownership contract of {@link QueryPage}.
 */
public interface MulticloudDbClient extends AutoCloseable {

    /**
     * Insert a new document. Fails if a document with the same key already exists.
     *
     * @param address  target database + collection
     * @param key      document key
     * @param document document payload
     * @param options  operation options (timeout, etc.)
     * @throws MulticloudDbException with category CONFLICT if the key already exists
     */
    OperationResponse<Void> create(ResourceAddress address, MulticloudDbKey key, Map<String, Object> document, OperationOptions options);

    /**
     * Insert a new document using default options. Fails if key already exists.
     */
    default OperationResponse<Void> create(ResourceAddress address, MulticloudDbKey key, Map<String, Object> document) {
        return create(address, key, document, OperationOptions.defaults());
    }

    /**
     * Read a document by key.
     *
     * @param address target database + collection
     * @param key     document key
     * @param options operation options; set {@link OperationOptions#includeMetadata()} to
     *                {@code true} to request provider write-metadata
     * @return a non-null response; result is null and outcome is NOT_FOUND on absence
     */
    OperationResponse<DocumentResult> read(ResourceAddress address, MulticloudDbKey key, OperationOptions options);

    /**
     * Read a document by key, using default options.
     */
    default OperationResponse<DocumentResult> read(ResourceAddress address, MulticloudDbKey key) {
        return read(address, key, OperationOptions.defaults());
    }

    /**
     * Update an existing document. Fails if a document with the given key does not
     * exist.
     * Cosmos and DynamoDB replace the document body; Spanner retains its existing
     * partial-update behavior for the supplied fields.
     *
     * @param address  target database + collection
     * @param key      document key
     * @param document document payload
     * @param options  operation options
     * @throws MulticloudDbException with category NOT_FOUND if the key does not exist
     */
    OperationResponse<Void> update(ResourceAddress address, MulticloudDbKey key, Map<String, Object> document, OperationOptions options);

    /**
     * Update an existing document using default options. Fails if key does not
     * exist.
     */
    default OperationResponse<Void> update(ResourceAddress address, MulticloudDbKey key, Map<String, Object> document) {
        return update(address, key, document, OperationOptions.defaults());
    }

    /**
     * Upsert (create or replace) a document identified by key.
     *
     * @param address  target database + collection
     * @param key      document key
     * @param document document payload
     * @param options  operation options (timeout, etc.)
     */
    OperationResponse<Void> upsert(ResourceAddress address, MulticloudDbKey key, Map<String, Object> document, OperationOptions options);

    /**
     * Upsert (create or replace) a document identified by key, using default
     * options.
     */
    default OperationResponse<Void> upsert(ResourceAddress address, MulticloudDbKey key, Map<String, Object> document) {
        return upsert(address, key, document, OperationOptions.defaults());
    }

    /**
     * Delete a document by key.
     * <p>
     * Idempotent: deleting a key that does not exist is a silent no-op on every
     * provider. This is the LCD across Cosmos (404 swallowed), DynamoDB
     * ({@code DeleteItem} naturally no-ops) and Spanner ({@code Mutation.delete}
     * naturally no-ops).
     * <p>
     * Callers that need to detect whether a key exists should use
     * {@link #read(ResourceAddress, MulticloudDbKey, OperationOptions)} — it
     * returns a response with null result on every provider when the key does not exist, and
     * does not mutate state. {@code update()} also throws {@code NOT_FOUND} on
     * a missing key, but it requires a document body and <strong>overwrites</strong>
     * the existing document on hit, so it is not a safe pure existence probe.
     *
     * @param address target database + collection
     * @param key     document key
     * @param options operation options
     * @throws MulticloudDbException for any provider error; a missing key is
     *         silently ignored and does not throw
     */
    OperationResponse<Void> delete(ResourceAddress address, MulticloudDbKey key, OperationOptions options);

    /**
     * Delete a document by key, using default options.
     */
    default OperationResponse<Void> delete(ResourceAddress address, MulticloudDbKey key) {
        return delete(address, key, OperationOptions.defaults());
    }

    /**
     * Execute a query and return a single page of results.
     *
     * @param address target database + collection
     * @param query   query request (expression, parameters, page size, continuation
     *                token)
     * @param options operation options
     * @return a page of results with optional continuation token
     */
    QueryPage query(ResourceAddress address, QueryRequest query, OperationOptions options);

    /**
     * Execute a query using default options.
     */
    default QueryPage query(ResourceAddress address, QueryRequest query) {
        return query(address, query, OperationOptions.defaults());
    }

    /**
     * Discover capabilities supported by the current provider.
     */
    CapabilitySet capabilities();

    /**
     * Ensure a logical database exists, creating it if it does not already exist.
     * <p>
     * This is an idempotent operation — if the database already exists the call
     * succeeds silently. Use this at application startup to guarantee the required
     * databases are in place before performing data operations.
     * <p>
     * For providers without a native database concept (e.g., DynamoDB), this is a
     * no-op.
     * <p>
     * <b>Permission note:</b> this operation uses each provider's standard
     * data-plane SDK and is subject to the caller's runtime permissions. When
     * the caller lacks sufficient permissions (e.g., Cosmos DB data-plane RBAC
     * without a control-plane role), the SDK throws a
     * {@link MulticloudDbException} with category {@code PERMISSION_DENIED}.
     * Provision the database out-of-band (portal, CLI, IaC) if needed.
     *
     * @param database the logical database name to create if absent
     * @throws MulticloudDbException with category {@code PERMISSION_DENIED} when
     *                               the caller lacks permissions, or
     *                               {@code CONFLICT} / {@code INTERNAL_ERROR} for
     *                               other failures
     */
    OperationResponse<Void> ensureDatabase(String database);

    /**
     * Ensure a container (table) exists within the given database, creating it if
     * it does not already exist.
     * <p>
     * This is an idempotent operation — if the container already exists the call
     * succeeds silently. Use this at application startup to guarantee the required
     * containers are in place before performing data operations.
     * <p>
     * Containers are always created with the SDK's standard schema conventions
     * (partition key path {@code /partitionKey}, sort key column {@code sortKey}).
     *
     * @param address the database + collection identifying the container to create
     *                if absent
     * @throws MulticloudDbException if the creation fails for a reason other than
     *                               the resource already existing
     */
    OperationResponse<Void> ensureContainer(ResourceAddress address);

    /**
     * Provision a full schema of databases and containers in a single call.
     * <p>
     * Equivalent to calling {@link #ensureDatabase} for every database key and
     * {@link #ensureContainer} for every collection, but executes both phases in
     * parallel using a bounded thread pool (max 10 threads) for efficiency.
     * <p>
     * All operations are idempotent — existing resources are left unchanged.
     * Use this at application startup to guarantee the entire required schema is
     * in place before performing data operations.
     *
     * @param schema map of database name → list of collection/table names to ensure
     * @throws MulticloudDbException if any database or container creation fails
     */
    OperationResponse<Void> provisionSchema(java.util.Map<String, java.util.List<String>> schema);

    /**
     * Get the provider ID for this client.
     */
    ProviderId providerId();
}
