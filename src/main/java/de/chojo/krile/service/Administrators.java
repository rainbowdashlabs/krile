/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service;

import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.exceptions.ErrorResponseException;

/**
 * Whether Discord users administrate a guild, as Discord sees it now.
 */
public final class Administrators {
    private Administrators() {}

    /**
     * Whether a user is a member of the guild with the Administrator permission, which its owner always has. JDA
     * reads the member from its cache when it holds them; any other user costs a call to Discord.
     *
     * @param guild  the guild
     * @param userId the Discord id of the user
     * @return true when the user administrates the guild, false when they are no member or lack the permission
     */
    public static boolean isAdministrator(Guild guild, long userId) {
        try {
            return guild.retrieveMemberById(userId).complete().hasPermission(Permission.ADMINISTRATOR);
        } catch (ErrorResponseException e) {
            return false;
        }
    }
}
