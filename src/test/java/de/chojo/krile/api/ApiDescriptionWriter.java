/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api;

import de.chojo.krile.core.KrileModule;
import dev.chojo.aether.apispec.ApiDescription;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Writes the OpenAPI description of the web API from the route areas and the mapper the API uses. The frontend
 * generates its types from the written file; run {@code ./gradlew generateApiSpec} after changing a route or a body.
 */
public final class ApiDescriptionWriter {
    /**
     * The committed description, relative to the project root.
     */
    public static final Path TARGET = Path.of("src/main/resources", ApiService.DESCRIPTION_RESOURCE);

    private ApiDescriptionWriter() {}

    /**
     * Writes the description to {@link #TARGET}.
     *
     * @param args unused
     * @throws IOException when the file cannot be written
     */
    public static void main(String[] args) throws IOException {
        description().write(TARGET);
    }

    /**
     * The description of the API as the routes define it now.
     *
     * @return the description
     */
    public static ApiDescription description() {
        return ApiDescription.builder(KrileModule.ROUTES, ApiService.JSON)
                .title("Krile API")
                .version("1")
                .build();
    }
}
