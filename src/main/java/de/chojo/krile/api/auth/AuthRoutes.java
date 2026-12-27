/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api.auth;

import com.google.inject.Inject;
import com.google.inject.Provider;
import de.chojo.krile.api.ApiError;
import de.chojo.krile.api.ApiRoutes;
import de.chojo.krile.configuration.Configuration;
import de.chojo.krile.data.dao.WebSession;
import de.chojo.krile.service.Refusal;
import de.chojo.krile.service.RefusalCode;
import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import io.javalin.http.HttpStatus;
import io.javalin.openapi.HttpMethod;
import io.javalin.openapi.OpenApi;
import io.javalin.openapi.OpenApiContent;
import io.javalin.openapi.OpenApiParam;
import io.javalin.openapi.OpenApiRequired;
import io.javalin.openapi.OpenApiResponse;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.sharding.ShardManager;

/**
 * Login and logout of the web interface. The login starts at {@value #START} and returns through {@value #CALLBACK},
 * which has to be the redirect URI of the Discord application.
 */
public class AuthRoutes implements ApiRoutes {
    /**
     * Starts a login; the query parameter {@code state} holds the frontend path to return to.
     */
    public static final String START = "/api/v1/auth/discord/start";

    /**
     * The address Discord sends users back to.
     */
    public static final String CALLBACK = "/api/v1/auth/discord/callback";

    /**
     * The logged-in user.
     */
    public static final String ME = "/api/v1/auth/me";

    /**
     * Ends the session.
     */
    public static final String LOGOUT = "/api/v1/auth/logout";

    private final KrileLogin login;
    private final Sessions sessions;
    private final Provider<ShardManager> shardManager;
    private final Configuration configuration;

    @Inject
    public AuthRoutes(
            KrileLogin login, Sessions sessions, Provider<ShardManager> shardManager, Configuration configuration) {
        this.login = login;
        this.sessions = sessions;
        this.shardManager = shardManager;
        this.configuration = configuration;
    }

    @Override
    public void register(RoutesConfig routes) {
        routes.get(START, this::start, Role.ANYONE);
        routes.get(CALLBACK, this::callback, Role.ANYONE);
        routes.get(ME, this::me, Role.USER);
        routes.post(LOGOUT, this::logout, Role.ANYONE);
    }

    @OpenApi(
            summary = "Start a Discord login",
            operationId = "startLogin",
            path = START,
            methods = HttpMethod.GET,
            tags = {"Auth"},
            queryParams = {@OpenApiParam(name = "state", description = "Frontend path to return to")},
            responses = {
                @OpenApiResponse(status = "302"),
                @OpenApiResponse(status = "503", content = @OpenApiContent(from = ApiError.class))
            })
    private void start(Context ctx) {
        requireEnabled();
        login.startDiscordLogin(ctx);
    }

    @OpenApi(
            summary = "Finish a Discord login",
            operationId = "finishLogin",
            path = CALLBACK,
            methods = HttpMethod.GET,
            tags = {"Auth"},
            responses = {@OpenApiResponse(status = "302")})
    private void callback(Context ctx) {
        requireEnabled();
        login.handleDiscordCallback(ctx);
    }

    @OpenApi(
            summary = "The logged-in user",
            operationId = "me",
            path = ME,
            methods = HttpMethod.GET,
            tags = {"Auth"},
            responses = {
                @OpenApiResponse(status = "200", content = @OpenApiContent(from = Me.class)),
                @OpenApiResponse(status = "401", content = @OpenApiContent(from = ApiError.class))
            })
    private void me(Context ctx) {
        WebSession session = sessions.current(ctx).orElseThrow(() -> new Refusal(RefusalCode.UNAUTHORIZED));
        User user = shardManager.get().retrieveUserById(session.userId()).complete();
        ctx.json(new Me(
                user.getId(),
                user.getEffectiveName(),
                user.getEffectiveAvatarUrl(),
                configuration.main().baseSettings().isOwner(session.userId())));
    }

    @OpenApi(
            summary = "End the session",
            operationId = "logout",
            path = LOGOUT,
            methods = HttpMethod.POST,
            tags = {"Auth"},
            headers = {@OpenApiParam(name = AccessCheck.CLIENT_HEADER, required = true, example = "web")},
            responses = {@OpenApiResponse(status = "204")})
    private void logout(Context ctx) {
        sessions.close(ctx);
        ctx.status(HttpStatus.NO_CONTENT);
    }

    private void requireEnabled() {
        if (!login.enabled()) throw new Refusal(RefusalCode.LOGIN_DISABLED);
    }

    /**
     * The logged-in user.
     *
     * @param id        Discord id, as a string because it exceeds the safe integers of JavaScript
     * @param name      the name shown for the user
     * @param avatarUrl address of the avatar
     * @param botOwner  whether the user owns this Krile instance
     */
    public record Me(
            @OpenApiRequired String id,
            @OpenApiRequired String name,
            @OpenApiRequired String avatarUrl,
            boolean botOwner) {}
}
