/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api.auth;

import io.javalin.security.RouteRole;

/**
 * Who may call a route. Every route carries one; {@link AccessCheck} refuses a route without one. Bot owners pass every
 * check.
 */
public enum Role implements RouteRole {
    /**
     * Everyone, logged in or not.
     */
    ANYONE,
    /**
     * Every logged-in user.
     */
    USER,
    /**
     * Administrators of the guild in the {@value AccessCheck#GUILD_PARAM} path parameter, on a guild Krile is in.
     */
    GUILD_ADMIN,
    /**
     * Owners of the repository in the {@value AccessCheck#REPOSITORY_PARAM} path parameter.
     */
    REPO_OWNER,
    /**
     * The owners of this Krile instance, from {@code baseSettings.botOwner}.
     */
    BOT_OWNER
}
