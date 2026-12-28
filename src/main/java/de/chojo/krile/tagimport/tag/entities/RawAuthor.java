/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.tagimport.tag.entities;

import org.eclipse.jgit.lib.PersonIdent;
import org.jspecify.annotations.Nullable;

/**
 * The author of a tag before it is stored: a git author with name and mail, or a Discord user who saved a tag on
 * Krile, with the name of that save.
 *
 * @param name   the name
 * @param mail   the mail of a git author, null for a Discord user
 * @param userId the id of a Discord user, null for a git author
 */
public record RawAuthor(
        String name, @Nullable String mail, @Nullable Long userId) {
    public RawAuthor(String name, String mail) {
        this(name, mail, null);
    }

    public static RawAuthor of(PersonIdent authorIdent) {
        return new RawAuthor(authorIdent.getName(), authorIdent.getEmailAddress());
    }

    /**
     * A Discord user who saved a tag on Krile.
     *
     * @param userId the id of the user
     * @param name   the name of the user at this save
     * @return the author
     */
    public static RawAuthor user(long userId, String name) {
        return new RawAuthor(name, null, userId);
    }
}
