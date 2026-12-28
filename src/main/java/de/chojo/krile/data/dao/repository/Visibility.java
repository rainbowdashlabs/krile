/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.dao.repository;

/**
 * Who finds and imports a repository.
 */
public enum Visibility {
    /**
     * Listed in discovery and importable by everyone, once it has a description and a language.
     */
    PUBLIC,
    /**
     * Not listed, but importable by everyone who has its identifier or link.
     */
    UNLISTED,
    /**
     * Not listed, its page visible to its owners only, importable only into guilds where an owner is an administrator.
     */
    PRIVATE;

    /**
     * The visibility a {@code public} flag of a {@code krile.yml} stands for.
     *
     * @param listed the flag
     * @return {@link #PUBLIC} when it is set, {@link #UNLISTED} otherwise
     */
    public static Visibility ofPublicFlag(boolean listed) {
        return listed ? PUBLIC : UNLISTED;
    }
}
