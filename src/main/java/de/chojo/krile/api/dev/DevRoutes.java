/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api.dev;

import com.google.inject.Inject;
import de.chojo.krile.api.ApiError;
import de.chojo.krile.api.ApiRoutes;
import de.chojo.krile.api.RequestTransaction;
import de.chojo.krile.api.auth.Role;
import de.chojo.krile.demo.DemoService;
import de.chojo.krile.service.Refusal;
import de.chojo.krile.service.RefusalCode;
import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import io.javalin.http.HttpStatus;
import io.javalin.openapi.HttpMethod;
import io.javalin.openapi.OpenApi;
import io.javalin.openapi.OpenApiContent;
import io.javalin.openapi.OpenApiResponse;

import java.io.IOException;

/**
 * Routes for local development, bound only in demo mode, so they do not exist on any other instance and are not part
 * of the API description.
 */
public class DevRoutes implements ApiRoutes {
    public static final String RESET = "/api/v1/dev/reset";

    private final DemoService demo;

    @Inject
    public DevRoutes(DemoService demo) {
        this.demo = demo;
    }

    @Override
    public void register(RoutesConfig routes) {
        routes.post(RESET, this::reset, Role.BOT_OWNER, RequestTransaction.SKIP);
    }

    @OpenApi(
            summary = "Deletes the demo data and seeds it again",
            operationId = "devReset",
            path = RESET,
            methods = HttpMethod.POST,
            tags = {"Dev"},
            responses = {
                @OpenApiResponse(status = "204"),
                @OpenApiResponse(status = "404", content = @OpenApiContent(from = ApiError.class))
            })
    private void reset(Context ctx) {
        try {
            demo.seed();
        } catch (IOException e) {
            throw new Refusal(RefusalCode.INTERNAL, null, e);
        }
        ctx.status(HttpStatus.NO_CONTENT);
    }
}
