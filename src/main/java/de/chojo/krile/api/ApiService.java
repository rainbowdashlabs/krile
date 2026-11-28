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
import org.slf4j.Logger;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;
import java.util.Optional;

import static org.slf4j.LoggerFactory.getLogger;

/**
 * The HTTP API of Krile. It only runs when {@link Api#enabled()} is set.
 * <p>
 * {@code POST /api/v1/repositories/{id}/refresh} with {@code Authorization: Bearer <token>} schedules an update of a
 * repository, see {@link RefreshHandler}.
 */
@Singleton
public class ApiService {
    /**
     * Path of the refresh endpoint, with the repository id as {@code {id}}.
     */
    public static final String REFRESH_PATH = "/api/v1/repositories/{id}/refresh";

    private static final Logger log = getLogger(ApiService.class);
    private final Configuration configuration;
    private final RefreshHandler refresh;
    private Javalin javalin;

    @Inject
    public ApiService(Configuration configuration, RefreshHandler refresh) {
        this.configuration = configuration;
        this.refresh = refresh;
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
            javalin = create(refresh).start(api.host(), api.port());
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
     * @param refresh handler of refresh requests
     * @return the server
     */
    static Javalin create(RefreshHandler refresh) {
        return Javalin.create(config -> {
            config.jsonMapper(new JavalinJackson3(JsonMapper.builder().build(), false));
            config.routes.post(REFRESH_PATH, ctx -> {
                RefreshHandler.Answer answer = refresh.refresh(ctx.pathParam("id"), ctx.header("Authorization"));
                ctx.status(answer.status()).json(Map.of("status", answer.body()));
            });
        });
    }
}
