/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.dao.repository;

import de.chojo.krile.data.access.CategoryData;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.tagimport.exception.ParsingException;
import de.chojo.krile.tagimport.repo.RawRepository;
import org.intellij.lang.annotations.Language;

import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;

public class Meta {
    private final Repository repository;
    private final RepositoryCategories categories;
    private final RepositoryOwners owners;

    public Meta(Repository repository, CategoryData categories) {
        this.repository = repository;
        this.categories = new RepositoryCategories(this, categories);
        this.owners = new RepositoryOwners(this);
    }

    /**
     * Updates the repository metadata in the database.
     *
     * @param repository the RawRepository object containing the repository data
     * @throws ParsingException if there is an error in parsing the repository data
     */
    public void update(RawRepository repository) throws ParsingException {
        update(RepositorySettings.of(repository.configuration()));
    }

    /**
     * Replaces the settings of the repository, its categories and owners included.
     *
     * @param settings the settings
     */
    public void update(RepositorySettings settings) {
        @Language("postgresql")
        var insert = """
                INSERT INTO repository_meta(repository_id, name, description, visibility, language, guild_id, invite)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(repository_id)
                    DO UPDATE
                    SET name        = excluded.name,
                        description = excluded.description,
                        visibility  = excluded.visibility,
                        language    = excluded.language,
                        guild_id    = excluded.guild_id,
                        invite      = excluded.invite""";

        query(insert)
                .single(call().bind(this.repository.id())
                        .bind(settings.name())
                        .bind(settings.description())
                        .bind(settings.visibility().name())
                        .bind(settings.language())
                        .bind(settings.guild())
                        .bind(settings.invite()))
                .insert();

        categories.update(settings.categories());
        owners.replace(settings.owners());
    }

    /**
     * Retrieves the repository metadata from the database.
     *
     * @return the RepositoryMeta object containing the repository metadata
     */
    public RepositoryMeta get() {
        @Language("postgresql")
        var select = """
                SELECT name, description, visibility, language, public, guild_id, invite
                FROM repository_meta
                WHERE repository_id = ?""";

        return query(select)
                .single(call().bind(repository.id()))
                .map(row -> new RepositoryMeta(
                        row.getString("name"),
                        row.getString("description"),
                        Visibility.valueOf(row.getString("visibility")),
                        row.getBoolean("public"),
                        row.getString("language"),
                        row.getObject("guild_id", Long.class),
                        row.getString("invite")))
                .first()
                .get();
    }

    /**
     * Who finds and imports the repository, {@link Visibility#UNLISTED} while it has no metadata yet.
     *
     * @return the visibility
     */
    public Visibility visibility() {
        return query("SELECT visibility FROM repository_meta WHERE repository_id = ?")
                .single(call().bind(repository.id()))
                .map(row -> Visibility.valueOf(row.getString("visibility")))
                .first()
                .orElse(Visibility.UNLISTED);
    }

    public Repository repository() {
        return repository;
    }

    public RepositoryCategories categories() {
        return categories;
    }

    public RepositoryOwners owners() {
        return owners;
    }
}
