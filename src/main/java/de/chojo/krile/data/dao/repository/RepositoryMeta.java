/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.dao.repository;

import org.jetbrains.annotations.Nullable;

/**
 * Metadata of a repository from its {@code krile.yml}.
 *
 * @param name        display name
 * @param description description
 * @param publicRepo  whether the repository asks to be public
 * @param visible     whether the repository is public and complete enough to be listed
 * @param language    language of the tags
 * @param guild       id of the Discord guild responsible for the repository, or null
 * @param invite      invite link to that guild, or null
 */
public record RepositoryMeta(
        String name,
        String description,
        boolean publicRepo,
        boolean visible,
        String language,
        @Nullable Long guild,
        @Nullable String invite) {}
