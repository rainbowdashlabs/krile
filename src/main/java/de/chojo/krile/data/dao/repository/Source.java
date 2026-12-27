/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.dao.repository;

/**
 * Where the tags of a repository come from.
 */
public enum Source {
    /**
     * A git repository that Krile clones and checks for changes.
     */
    GIT,
    /**
     * A repository that lives on Krile and is edited in the web interface. It is always current, so the updater
     * leaves it out.
     */
    KRILE;

    /**
     * The platform of every repository that lives on Krile, the first part of its identifier.
     */
    public static final String KRILE_PLATFORM = "krile";
}
