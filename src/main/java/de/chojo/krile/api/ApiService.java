/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.chojo.krile.api.auth.AccessCheck;
import de.chojo.krile.api.auth.KrileLogin;
import de.chojo.krile.api.auth.Role;
import de.chojo.krile.configuration.Configuration;
import de.chojo.krile.configuration.elements.Api;
import de.chojo.logutil.marker.LogNotify;
import io.javalin.Javalin;
import io.javalin.http.Context;
import io.javalin.http.Handler;
import io.javalin.json.JavalinJackson3;
import org.slf4j.Logger;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;
import java.util.Set;

import static org.slf4j.LoggerFactory.getLogger;

/**
 * The web API of Krile under {@code /api/v1}. It only runs when {@link Api#enabled()} is set.
 * <p>
 * The routes come from every bound {@link ApiRoutes} area, every failure becomes an {@link ApiError}, and the
 * committed OpenAPI description the web interface generates its types from is served at {@link #OPENAPI_PATH}.
 */
@Singleton
public class ApiService {
    /**
     * Path of the OpenAPI document.
     */
    public static final String OPENAPI_PATH = "/api/v1/openapi.json";

    /**
     * Path of the committed API description on the classpath.
     */
    public static final String DESCRIPTION_RESOURCE = "api/openapi.json";

    /**
     * The mapper of every JSON body the API reads and writes, streamed responses included.
     */
    public static final JsonMapper JSON = JsonMapper.builder().build();

    private static final Logger log = getLogger(ApiService.class);
    private final Configuration configuration;
    private final Set<ApiRoutes> areas;
    private final AccessCheck access;
    private final KrileLogin login;
    private Javalin javalin;

    @Inject
    public ApiService(Configuration configuration, Set<ApiRoutes> areas, AccessCheck access, KrileLogin login) {
        this.configuration = configuration;
        this.areas = areas;
        this.access = access;
        this.login = login;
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
            javalin = create(areas, access::check).start(api.host(), api.port());
        } catch (RuntimeException e) {
            log.error(LogNotify.NOTIFY_ADMIN, "Could not start the API on {}:{}", api.host(), api.port(), e);
            return;
        }
        Runtime.getRuntime().addShutdownHook(new Thread(this::stop, "API shutdown"));
        log.info("API listens on {}:{}", api.host(), javalin.port());
        if (login.enabled()) {
            login.start();
        } else {
            log.info(
                    "Discord login is off: it needs api.discord.clientId, clientSecret, redirectUri and an absolute api.url");
        }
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

    private static void description(Context ctx) throws IOException {
        try (InputStream description = ApiService.class.getClassLoader().getResourceAsStream(DESCRIPTION_RESOURCE)) {
            if (description == null) throw new IllegalStateException("The API description is missing from the build");
            ctx.contentType("application/json").result(description.readAllBytes());
        }
    }

    /**
     * Creates the server with its routes, without starting it.
     *
     * @param areas  the route areas
     * @param access the check that runs before every matched route, before its transaction begins
     * @return the server
     */
    public static Javalin create(Set<ApiRoutes> areas, Handler access) {
        return Javalin.create(config -> {
            config.jsonMapper(new JavalinJackson3(JSON, false));
            ApiErrors.register(config.routes);
            config.routes.beforeMatched(access);
            config.routes.beforeMatched(RequestTransaction::begin);
            config.routes.after(RequestTransaction::end);
            config.routes.get(OPENAPI_PATH, ApiService::description, Role.ANYONE);
            areas.forEach(area -> area.register(config.routes));
        });
    }
}
