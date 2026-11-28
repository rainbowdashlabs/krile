/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.chojo.krile.configuration.Configuration;
import de.chojo.krile.data.dao.Repository;

/**
 * Decides who may manage a repository: the owners listed in its {@code krile.yml} and the owners of the bot.
 */
@Singleton
public class Ownership {
    private final Configuration configuration;

    @Inject
    public Ownership(Configuration configuration) {
        this.configuration = configuration;
    }

    /**
     * Whether the user owns the bot and may therefore manage every repository.
     *
     * @param userId id of the user
     * @return true for bot owners
     */
    public boolean isBotOwner(long userId) {
        return configuration.main().baseSettings().isOwner(userId);
    }

    /**
     * Whether the user may manage the repository.
     *
     * @param repository the repository
     * @param userId     id of the user
     * @return true for owners of the repository and of the bot
     */
    public boolean mayManage(Repository repository, long userId) {
        return isBotOwner(userId) || repository.meta().owners().contains(userId);
    }
}
