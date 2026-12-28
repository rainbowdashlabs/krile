/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api;

import de.chojo.krile.core.KrileModule;
import dev.chojo.aether.apispec.ApiDescription;
import dev.chojo.aether.apispec.Operation;
import io.javalin.Javalin;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;

class ApiDescriptionTest {
    @Test
    void theCommittedDescriptionIsCurrent() throws IOException {
        assertTrue(
                ApiDescriptionWriter.description().matches(ApiDescriptionWriter.TARGET),
                "The API description is out of date; run ./gradlew generateApiSpec and commit the result.");
    }

    @Test
    void everyRegisteredRouteIsDescribedOnce() {
        Set<ApiRoutes> areas = KrileModule.ROUTES.stream()
                .map(area -> (ApiRoutes) mock(area, CALLS_REAL_METHODS))
                .collect(Collectors.toSet());
        Javalin server = ApiService.create(areas, ctx -> {});

        Set<String> registered = server.unsafe.internalRouter.allHttpHandlers().stream()
                .map(handler -> handler.endpoint)
                .filter(endpoint -> endpoint.method.isHttpMethod())
                .filter(endpoint -> !endpoint.path.equals(ApiService.OPENAPI_PATH))
                .map(endpoint -> endpoint.method.name() + " " + endpoint.path)
                .collect(Collectors.toSet());
        List<String> described = ApiDescription.operations(KrileModule.ROUTES).stream()
                .map(ApiDescriptionTest::key)
                .toList();

        assertEquals(described.size(), new HashSet<>(described).size(), "An operation is described twice");
        assertEquals(registered, new HashSet<>(described));
    }

    private static String key(Operation operation) {
        return operation.method().name().toUpperCase(Locale.ROOT) + " " + operation.path();
    }
}
