/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.dao.repository;

import de.chojo.sadu.postgresql.types.PostgreSqlTypes;
import org.intellij.lang.annotations.Language;

import java.util.List;

import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;

/**
 * The Discord users who own a repository, as listed under {@code owners} in its {@code krile.yml}.
 */
public class RepositoryOwners {
    private final Meta meta;

    public RepositoryOwners(Meta meta) {
        this.meta = meta;
    }

    /**
     * Replaces the owners.
     *
     * @param owners ids of the users who own the repository from now on
     */
    public void replace(List<Long> owners) {
        query("DELETE FROM repository_owner WHERE repository_id = ?")
                .single(call().bind(meta.repository().id()))
                .delete();
        if (owners.isEmpty()) return;
        @Language("postgresql")
        var insert = """
                INSERT INTO repository_owner(repository_id, user_id)
                SELECT ?, unnest(?::BIGINT[])
                ON CONFLICT DO NOTHING""";
        query(insert)
                .single(call().bind(meta.repository().id()).bind(owners, PostgreSqlTypes.BIGINT))
                .insert();
    }

    /**
     * Retrieves the ids of all owners.
     *
     * @return the user ids
     */
    public List<Long> all() {
        return query("SELECT user_id FROM repository_owner WHERE repository_id = ? ORDER BY user_id")
                .single(call().bind(meta.repository().id()))
                .map(row -> row.getLong("user_id"))
                .all();
    }

    /**
     * Checks whether a user owns the repository.
     *
     * @param userId id of the user
     * @return true when the user is listed as owner
     */
    public boolean contains(long userId) {
        return query("SELECT EXISTS(SELECT 1 FROM repository_owner WHERE repository_id = ? AND user_id = ?) AS owner")
                .single(call().bind(meta.repository().id()).bind(userId))
                .map(row -> row.getBoolean("owner"))
                .first()
                .orElse(false);
    }
}
