// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.

package com.multiclouddb.conformance;

import com.multiclouddb.api.Capability;
import com.multiclouddb.api.MulticloudDbClient;
import com.multiclouddb.api.MulticloudDbClientConfig;
import com.multiclouddb.provider.cosmos.CosmosCapabilities;
import com.multiclouddb.provider.cosmos.CosmosProviderClient;
import com.multiclouddb.provider.dynamo.DynamoCapabilities;
import com.multiclouddb.provider.dynamo.DynamoProviderClient;
import com.multiclouddb.provider.spanner.SpannerCapabilities;
import com.multiclouddb.provider.spanner.SpannerProviderClient;
import com.multiclouddb.spi.MulticloudDbProviderClient;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ChangeFeedReleaseBoundaryTest {

    @Test
    void noClientOrConfigurationEntryPointExposesChangeFeed() {
        Set<String> deferredMethods = Set.of(
                "listCursors", "readChanges", "changeFeed",
                "changeFeedCursorSerialization", "encodeChangeFeedCursor", "decodeChangeFeedCursor");
        for (Class<?> type : List.of(
                MulticloudDbClient.class, MulticloudDbClientConfig.class,
                MulticloudDbClientConfig.Builder.class, MulticloudDbProviderClient.class,
                CosmosProviderClient.class, DynamoProviderClient.class, SpannerProviderClient.class)) {
            assertFalse(Arrays.stream(type.getMethods())
                            .anyMatch(method -> deferredMethods.contains(method.getName())),
                    () -> type.getName() + " must not expose the deferred change-feed API");
        }
    }

    @Test
    void changeFeedTypesAreAbsentEvenOnTheClasspath() {
        for (String type : List.of(
                "ChangeFeedCursor", "ChangeFeedPage", "ChangeEvent",
                "ChangeType", "ChangeFeedConfig", "CursorExpiredException",
                "internal.CursorTokenCodec")) {
            assertThrows(ClassNotFoundException.class,
                    () -> Class.forName("com.multiclouddb.api.changefeed." + type));
        }
    }

    @Test
    void allProvidersDeclareChangeFeedAndExtendedHistoryUnsupported() {
        for (var capabilities : List.of(
                CosmosCapabilities.CAPABILITIES,
                DynamoCapabilities.CAPABILITIES,
                SpannerCapabilities.CAPABILITIES)) {
            assertFalse(capabilities.isSupported(Capability.CHANGE_FEED));
            assertFalse(capabilities.isSupported(Capability.EXTENDED_CHANGE_FEED_HISTORY));
        }
    }
}
