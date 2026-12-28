/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api;

import de.chojo.krile.service.Refusal;
import de.chojo.krile.service.RefusalCode;
import io.javalin.http.Context;

/**
 * Reads the JSON bodies of requests with the mapper of the API.
 */
public final class ApiBodies {
    private ApiBodies() {}

    /**
     * Reads the body of a request.
     *
     * @param ctx  the request
     * @param type the type of the body
     * @param <T>  the type of the body
     * @return the body
     * @throws Refusal {@link RefusalCode#BAD_REQUEST} for a body of JSON {@code null}
     */
    public static <T> T read(Context ctx, Class<T> type) {
        T body = ApiService.JSON.readValue(ctx.body(), type);
        if (body == null) throw new Refusal(RefusalCode.BAD_REQUEST);
        return body;
    }
}
