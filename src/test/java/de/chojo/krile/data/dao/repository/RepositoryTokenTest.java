/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.dao.repository;

import de.chojo.krile.data.DatabaseTest;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.util.Tokens;
import org.junit.jupiter.api.Test;

import java.util.List;

import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RepositoryTokenTest extends DatabaseTest {
    private static final String URL = "https://github.com/krile/tags.git";

    private Repository repository(String repo) {
        return data().repositories().byId(insertRepository(repo)).orElseThrow();
    }

    private boolean matches(Repository repository, String token) {
        return data().repositories().tokenMatches(repository.id(), token);
    }

    @Test
    void createdTokenMatches() {
        Repository repository = repository("tags");

        String value = repository.token().create();

        assertTrue(repository.token().exists());
        assertTrue(matches(repository, value));
        assertFalse(matches(repository, Tokens.generate()));
    }

    @Test
    void onlyTheHashIsStored() {
        Repository repository = repository("tags");

        String value = repository.token().create();

        byte[] stored = query("SELECT token_hash FROM repository_token WHERE repository_id = ?")
                .single(call().bind(repository.id()))
                .map(row -> row.getBytes("token_hash"))
                .first()
                .orElseThrow();
        assertArrayEquals(Tokens.hash(value), stored);
    }

    @Test
    void creatingAgainReplacesTheToken() {
        Repository repository = repository("tags");
        String old = repository.token().create();

        String current = repository.token().create();

        assertFalse(matches(repository, old));
        assertTrue(matches(repository, current));
    }

    @Test
    void tokensBelongToTheirRepository() {
        Repository first = repository("first");
        Repository second = repository("second");

        String value = first.token().create();

        assertFalse(matches(second, value));
        assertFalse(second.token().exists());
    }

    @Test
    void revokeDeletesTheToken() {
        Repository repository = repository("tags");
        String value = repository.token().create();

        assertTrue(repository.token().revoke());

        assertFalse(repository.token().exists());
        assertFalse(matches(repository, value));
        assertFalse(repository.token().revoke());
    }

    @Test
    void urlsWithATokenAreNotPolled() {
        Repository root = repository("tags");
        int sub = query("""
                        INSERT INTO repository(url, platform, name, repo, path)
                        VALUES (?, 'GitHub', 'krile', 'tags', 'sub') RETURNING id""")
                .single(call().bind(URL))
                .map(row -> row.getInt("id"))
                .first()
                .orElseThrow();
        for (int id : new int[] {root.id(), sub}) {
            query("""
                            INSERT INTO repository_data(repository_id, updated, checked, commit, branch)
                            VALUES (?, (now() AT TIME ZONE 'UTC') - INTERVAL '2 hours', (now() AT TIME ZONE 'UTC') - INTERVAL '2 hours', 'abc', 'main')""").single(call().bind(id)).insert();
        }
        assertEquals(List.of(URL), data().repositories().leastUpdated(60, 10, false));

        data().repositories().byId(sub).orElseThrow().token().create();
        assertTrue(data().repositories().leastUpdated(60, 10, false).isEmpty());
        assertEquals(List.of(URL), data().repositories().leastUpdated(60, 10, true));

        data().repositories().byId(sub).orElseThrow().token().revoke();
        assertEquals(List.of(URL), data().repositories().leastUpdated(60, 10, false));
    }
}
