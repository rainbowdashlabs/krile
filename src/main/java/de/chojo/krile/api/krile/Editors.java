/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api.krile;

import com.google.inject.Inject;
import de.chojo.krile.api.publicapi.BrowseRoutes;
import de.chojo.krile.api.publicapi.OwnerDirectory;
import de.chojo.krile.data.access.AuthorData;
import de.chojo.krile.data.dao.Author;
import de.chojo.krile.service.krile.KrileTagService.Editor;

import java.util.List;

/**
 * The name a Discord user saves tags under: their Discord name, else the name they last authored a tag with, else
 * their id.
 */
public class Editors {
    private final OwnerDirectory directory;
    private final AuthorData authors;

    @Inject
    public Editors(OwnerDirectory directory, AuthorData authors) {
        this.directory = directory;
        this.authors = authors;
    }

    /**
     * The editor of a Discord user.
     *
     * @param userId the Discord id of the user
     * @return the editor
     */
    public Editor of(long userId) {
        String name = directory.owners(List.of(userId)).stream()
                .map(BrowseRoutes.Owner::name)
                .findFirst()
                .or(() -> authors.byUser(userId).map(Author::name))
                .orElse(String.valueOf(userId));
        return new Editor(userId, name);
    }
}
