/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service.krile;

import de.chojo.krile.data.dao.Category;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.data.dao.repository.RepositoryMeta;
import de.chojo.krile.data.dao.repository.Visibility;
import de.chojo.krile.util.Lists;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * The settings of a repository on Krile as the web interface edits them. Ids of Discord users and guilds travel as
 * text, because they do not fit into a number of JavaScript.
 *
 * @param name        the display name
 * @param description the description
 * @param visibility  who may find the repository
 * @param language    the language of its tags
 * @param guild       the id of the guild of its community
 * @param invite      the {@code https} invite link of that community
 * @param categories  the names of its categories, at most 25
 * @param owners      the ids of the users who own it, at least one and at most 25
 */
public record KrileRepositorySettings(
        @Nullable String name,
        @Nullable String description,
        Visibility visibility,
        @Nullable String language,
        @Nullable String guild,
        @Nullable String invite,
        List<String> categories,
        List<String> owners) {
    public KrileRepositorySettings {
        categories = Lists.copyKeepingNulls(categories);
        owners = Lists.copyKeepingNulls(owners);
    }

    /**
     * The settings a repository has now.
     *
     * @param repository the repository
     * @return the settings
     */
    public static KrileRepositorySettings of(Repository repository) {
        RepositoryMeta meta = repository.meta().get();
        Long guild = meta.guild();
        return new KrileRepositorySettings(
                meta.name(),
                meta.description(),
                meta.visibility(),
                meta.language(),
                guild == null ? null : String.valueOf(guild),
                meta.invite(),
                repository.meta().categories().all().stream()
                        .map(Category::name)
                        .toList(),
                repository.meta().owners().all().stream().map(String::valueOf).toList());
    }
}
