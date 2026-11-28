/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.access;

import de.chojo.krile.data.DatabaseTest;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.data.util.CompletedRepository;
import org.junit.jupiter.api.Test;

import java.util.List;

import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RepositoryDataTest extends DatabaseTest {
    private Repository repository(String repo, Long... owners) {
        Repository repository =
                data().repositories().byId(insertRepository(repo)).orElseThrow();
        repository.meta().owners().replace(List.of(owners));
        return repository;
    }

    private List<String> managed(long user, boolean all, String value) {
        return data().repositories().completeManaged(user, all, value).stream()
                .map(CompletedRepository::identifier)
                .toList();
    }

    @Test
    void completesOnlyRepositoriesTheUserOwns() {
        repository("first", 1L);
        repository("second", 1L, 2L);
        repository("third", 2L);

        assertEquals(List.of("GitHub:krile/first", "GitHub:krile/second"), managed(1L, false, ""));
        assertEquals(List.of("GitHub:krile/second"), managed(1L, false, "sec"));
        assertTrue(managed(3L, false, "").isEmpty());
    }

    @Test
    void botOwnersCompleteEveryRepository() {
        repository("first", 1L);
        repository("second");

        assertEquals(List.of("GitHub:krile/first", "GitHub:krile/second"), managed(3L, true, ""));
    }

    @Test
    void countsTheGuildsUsingARepository() {
        Repository repository = repository("tags");
        Repository other = repository("other");
        for (long guild : new long[] {10L, 11L}) {
            query("INSERT INTO krile.guild_repository(guild_id, repository_id) VALUES (?, ?)")
                    .single(call().bind(guild).bind(repository.id()))
                    .insert();
        }

        assertEquals(2, repository.guildCount());
        assertEquals(0, other.guildCount());
    }

    @Test
    void deleteRemovesTheRepositoryWithEverythingAttached() {
        Repository repository = repository("tags", 1L);
        int id = repository.id();
        query("INSERT INTO krile.guild_repository(guild_id, repository_id) VALUES (10, ?)")
                .single(call().bind(id))
                .insert();
        query("INSERT INTO krile.repository_meta(repository_id, name) VALUES (?, 'Tags')")
                .single(call().bind(id))
                .insert();
        query("""
                        INSERT INTO krile.repository_data(repository_id, updated, checked, commit, branch)
                        VALUES (?, now(), now(), 'abc', 'main')""").single(call().bind(id)).insert();
        int tag = query(
                        "INSERT INTO krile.tag(repository_id, tag_id, tag, content) VALUES (?, 'a', 'a', '{}') RETURNING id")
                .single(call().bind(id))
                .map(row -> row.getInt("id"))
                .first()
                .orElseThrow();
        query("INSERT INTO krile.tag_alias(tag_id, alias) VALUES (?, 'b')")
                .single(call().bind(tag))
                .insert();
        query("INSERT INTO krile.tag_stat(guild_id, tag_id) VALUES (10, ?)")
                .single(call().bind(tag))
                .insert();

        repository.delete();

        assertTrue(data().repositories().byId(id).isEmpty());
        for (String table : List.of(
                "krile.guild_repository",
                "krile.repository_owner",
                "krile.repository_meta",
                "krile.repository_data",
                "krile.tag")) {
            assertEquals(0, count(table, id), table);
        }
        assertEquals(0, countTag("krile.tag_alias", tag));
        assertEquals(0, countTag("krile.tag_stat", tag));
    }

    private static int countTag(String table, int tagId) {
        return query("SELECT count(1) AS count FROM %s WHERE tag_id = ?", table)
                .single(call().bind(tagId))
                .map(row -> row.getInt("count"))
                .first()
                .orElseThrow();
    }

    private static int count(String table, int repositoryId) {
        return query("SELECT count(1) AS count FROM %s WHERE repository_id = ?", table)
                .single(call().bind(repositoryId))
                .map(row -> row.getInt("count"))
                .first()
                .orElseThrow();
    }
}
