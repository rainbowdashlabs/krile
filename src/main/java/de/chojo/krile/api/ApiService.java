/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.chojo.krile.configuration.Configuration;
import de.chojo.krile.configuration.elements.Api;
import de.chojo.logutil.marker.LogNotify;
import io.javalin.Javalin;
import io.javalin.json.JavalinJackson3;
import io.javalin.openapi.plugin.OpenApiPlugin;
import org.slf4j.Logger;
import tools.jackson.databind.json.JsonMapper;

import java.util.Optional;
import java.util.Set;

import static org.slf4j.LoggerFactory.getLogger;

/**
 * The web API of Krile under {@code /api/v1}. It only runs when {@link Api#enabled()} is set.
 * <p>
 * The routes come from every bound {@link ApiRoutes} area, every failure is answered as an {@link ApiError}, and the
 * OpenAPI document the web interface generates its types from is served at {@link #OPENAPI_PATH}.
 */
@Singleton
public class ApiService {
    /**
     * Path of the OpenAPI document.
     */
    public static final String OPENAPI_PATH = "/api/v1/openapi.json";

    private static final Logger log = getLogger(ApiService.class);
    private final Configuration configuration;
    private final Set<ApiRoutes> areas;
    private Javalin javalin;

    @Inject
    public ApiService(Configuration configuration, Set<ApiRoutes> areas) {
        this.configuration = configuration;
        this.areas = areas;
    }

    /**
     * Starts the API when it is enabled.
     */
    public void start() {
        Api api = configuration.main().api();
        if (!api.enabled()) {
            log.info("API is disabled");
            return;
        }
        try {
            javalin = create(areas).start(api.host(), api.port());
        } catch (RuntimeException e) {
            log.error(LogNotify.NOTIFY_ADMIN, "Could not start the API on {}:{}", api.host(), api.port(), e);
            return;
        }
        Runtime.getRuntime().addShutdownHook(new Thread(this::stop, "API shutdown"));
        log.info("API listens on {}:{}", api.host(), javalin.port());
    }

    /**
     * The port the API listens on.
     *
     * @return the port, or empty when the API does not run
     */
    public Optional<Integer> port() {
        return Optional.ofNullable(javalin).map(Javalin::port);
    }

    /**
     * Stops the API if it runs.
     */
    public void stop() {
        if (javalin != null) javalin.stop();
    }

    /**
     * Creates the server with its routes, without starting it.
     *
     * @param areas the route areas
     * @return the server
     */
    static Javalin create(Set<ApiRoutes> areas) {
        return Javalin.create(config -> {
            config.jsonMapper(new JavalinJackson3(JsonMapper.builder().build(), false));
            config.registerPlugin(new OpenApiPlugin(openApi -> openApi.withDocumentationPath(OPENAPI_PATH)
                    .withDefinitionConfiguration((version, definition) -> definition.info(info -> {
                        info.title("Krile API");
                        info.version("1");
                    }))));
            ApiErrors.register(config.routes);
            areas.forEach(area -> area.register(config.routes));
        });
    }
}
