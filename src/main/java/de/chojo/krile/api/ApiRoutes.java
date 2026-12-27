/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api;

import io.javalin.config.RoutesConfig;

/**
 * The routes of one area of the web API, such as the public pages or the routes of repository owners. Every
 * implementation is bound into the set {@link ApiService} registers.
 */
public interface ApiRoutes {
    /**
     * Registers the routes of the area.
     *
     * @param routes the routes of the server
     */
    void register(RoutesConfig routes);
}
