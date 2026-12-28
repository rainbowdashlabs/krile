/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api;

import de.chojo.krile.service.Refusal;
import de.chojo.krile.service.RefusalCode;
import de.chojo.logutil.marker.LogNotify;
import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import io.javalin.http.HttpResponseException;
import io.javalin.validation.ValidationException;
import org.slf4j.Logger;
import tools.jackson.core.exc.StreamReadException;
import tools.jackson.databind.exc.MismatchedInputException;

import static org.slf4j.LoggerFactory.getLogger;

/**
 * Turns every failure of a route into an {@link ApiError} body.
 * <p>
 * A {@link Refusal} keeps its status and code. Javalin's own responses map to the code of their status, so an unknown
 * path and anything a caller may not see are both {@link RefusalCode#NOT_FOUND}; any other client error keeps its
 * status with the code {@link RefusalCode#BAD_REQUEST}. A body that cannot be read is a bad request too. Anything
 * unexpected, a response that cannot be written included, is logged and answered with {@link RefusalCode#INTERNAL},
 * without details.
 */
public final class ApiErrors {
    private static final Logger log = getLogger(ApiErrors.class);

    private ApiErrors() {}

    /**
     * Registers the error handling.
     *
     * @param routes the routes of the server
     */
    public static void register(RoutesConfig routes) {
        routes.exception(
                Refusal.class, (refusal, ctx) -> answer(ctx, refusal.code().status(), ApiError.of(refusal)));
        routes.exception(HttpResponseException.class, (exception, ctx) -> {
            RefusalCode code = codeOf(exception.getStatus());
            answer(ctx, code == RefusalCode.BAD_REQUEST ? exception.getStatus() : code.status(), ApiError.of(code));
        });
        routes.exception(ValidationException.class, (exception, ctx) -> badRequest(ctx));
        routes.exception(StreamReadException.class, (exception, ctx) -> badRequest(ctx));
        routes.exception(MismatchedInputException.class, (exception, ctx) -> badRequest(ctx));
        routes.exception(Exception.class, (exception, ctx) -> {
            log.error(LogNotify.NOTIFY_ADMIN, "Unhandled exception on {} {}", ctx.method(), ctx.path(), exception);
            answer(ctx, RefusalCode.INTERNAL.status(), ApiError.of(RefusalCode.INTERNAL));
        });
    }

    private static RefusalCode codeOf(int status) {
        return switch (status) {
            case 401 -> RefusalCode.UNAUTHORIZED;
            case 403, 404 -> RefusalCode.NOT_FOUND;
            default -> status >= 500 ? RefusalCode.INTERNAL : RefusalCode.BAD_REQUEST;
        };
    }

    private static void badRequest(Context ctx) {
        answer(ctx, RefusalCode.BAD_REQUEST.status(), ApiError.of(RefusalCode.BAD_REQUEST));
    }

    private static void answer(Context ctx, int status, ApiError error) {
        ctx.status(status).json(error);
    }
}
