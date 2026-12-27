/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api.owner;

import com.google.inject.Inject;
import de.chojo.krile.api.ApiRoutes;
import de.chojo.krile.api.auth.Role;
import de.chojo.krile.service.OwnerService;
import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import io.javalin.openapi.HttpMethod;
import io.javalin.openapi.OpenApi;
import io.javalin.openapi.OpenApiContent;
import io.javalin.openapi.OpenApiParam;
import io.javalin.openapi.OpenApiRequired;
import io.javalin.openapi.OpenApiResponse;

/**
 * The endpoint a repository's CI requests updates at, authorised by the token of the repository instead of a session.
 * Its path and its {@code {"status": …}} body stay as they are, because workflows of repository owners call it.
 */
public class RefreshRoutes implements ApiRoutes {
    private final RefreshHandler refresh;

    @Inject
    public RefreshRoutes(RefreshHandler refresh) {
        this.refresh = refresh;
    }

    @Override
    public void register(RoutesConfig routes) {
        routes.post(OwnerService.REFRESH_PATH, this::refresh, Role.ANYONE);
    }

    @OpenApi(
            summary = "Request an update of a repository",
            operationId = "refreshRepository",
            path = OwnerService.REFRESH_PATH,
            methods = HttpMethod.POST,
            tags = {"Owner"},
            pathParams = {@OpenApiParam(name = "id", type = Integer.class, required = true)},
            headers = {@OpenApiParam(name = "Authorization", required = true, description = "Bearer <token>")},
            responses = {
                @OpenApiResponse(status = "202", content = @OpenApiContent(from = RefreshStatus.class)),
                @OpenApiResponse(status = "401", content = @OpenApiContent(from = RefreshStatus.class))
            })
    private void refresh(Context ctx) {
        RefreshHandler.Answer answer = refresh.refresh(ctx.pathParam("id"), ctx.header("Authorization"));
        ctx.status(answer.status()).json(new RefreshStatus(answer.body()));
    }

    /**
     * The body of a refresh response.
     *
     * @param status {@code scheduled} or {@code unauthorized}
     */
    public record RefreshStatus(@OpenApiRequired String status) {}
}
