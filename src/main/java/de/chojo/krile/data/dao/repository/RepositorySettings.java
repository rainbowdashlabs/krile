/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.dao.repository;

import de.chojo.krile.tagimport.repo.RepoConfig;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * The settings of a repository that its owners decide: from {@code krile.yml} for a git repository, from the web
 * interface for one on Krile.
 *
 * @param name        the display name
 * @param description the description
 * @param visibility  who may find the repository
 * @param language    the language of its tags
 * @param guild       the id of the guild of its community
 * @param invite      the invite link of that community
 * @param categories  the names of its categories
 * @param owners      the ids of the users who own it
 */
public record RepositorySettings(
        @Nullable String name,
        @Nullable String description,
        Visibility visibility,
        @Nullable String language,
        @Nullable Long guild,
        @Nullable String invite,
        List<String> categories,
        List<Long> owners) {
    /**
     * The settings a {@code krile.yml} defines.
     *
     * @param configuration the configuration
     * @return the settings
     */
    public static RepositorySettings of(RepoConfig configuration) {
        return new RepositorySettings(
                configuration.name(),
                configuration.description(),
                Visibility.ofPublicFlag(configuration.publicRepo()),
                configuration.language(),
                configuration.guild(),
                configuration.invite(),
                configuration.category(),
                configuration.owners());
    }
}
