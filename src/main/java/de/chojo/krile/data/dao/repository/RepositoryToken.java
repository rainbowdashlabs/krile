/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.dao.repository;

import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.util.Tokens;
import org.intellij.lang.annotations.Language;

import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;

/**
 * The API token of a repository. While a repository on a git URL has a token and the API runs, that URL is no longer
 * polled for updates; the token is used to ask for them instead. Tokens are checked with
 * {@link de.chojo.krile.data.access.RepositoryData#tokenMatches(int, String)}.
 */
public class RepositoryToken {
    private final Repository repository;

    public RepositoryToken(Repository repository) {
        this.repository = repository;
    }

    /**
     * Creates a new token and replaces the previous one.
     *
     * @return the new token, which is not stored and cannot be shown again
     */
    public String create() {
        String token = Tokens.generate();
        @Language("postgresql")
        var upsert = """
                INSERT INTO repository_token(repository_id, token_hash) VALUES (?, ?)
                ON CONFLICT(repository_id) DO UPDATE
                    SET token_hash = excluded.token_hash,
                        created    = now() AT TIME ZONE 'UTC'""";
        query(upsert)
                .single(call().bind(repository.id()).bind(Tokens.hash(token)))
                .insert();
        return token;
    }

    /**
     * Whether the repository has a token.
     *
     * @return true when a token exists
     */
    public boolean exists() {
        return query("SELECT EXISTS(SELECT 1 FROM repository_token WHERE repository_id = ?) AS exists")
                .single(call().bind(repository.id()))
                .map(row -> row.getBoolean("exists"))
                .first()
                .orElse(false);
    }

    /**
     * Deletes the token, which turns polling for updates back on.
     *
     * @return true when a token existed
     */
    public boolean revoke() {
        return query("DELETE FROM repository_token WHERE repository_id = ?")
                .single(call().bind(repository.id()))
                .delete()
                .changed();
    }
}
