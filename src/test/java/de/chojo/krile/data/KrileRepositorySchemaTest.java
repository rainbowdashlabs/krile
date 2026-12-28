/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data;

import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.data.dao.repository.RepositoryMeta;
import de.chojo.krile.data.dao.repository.Visibility;
import org.junit.jupiter.api.Test;

import java.util.List;

import static de.chojo.krile.data.BrowseFixtures.TagFixture;
import static de.chojo.krile.data.BrowseFixtures.tags;
import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KrileRepositorySchemaTest extends DatabaseTest {
    private static void checkedLongAgo(int repositoryId) {
        query("""
                        INSERT INTO repository_data(repository_id, updated, checked, commit, branch)
                        VALUES (?, (now() AT TIME ZONE 'UTC') - INTERVAL '1 day', (now() AT TIME ZONE 'UTC') - INTERVAL '1 day', 'abc', 'main')""").single(call().bind(repositoryId)).insert();
    }

    private static void meta(int repositoryId, String visibility, String description) {
        query("""
                        INSERT INTO repository_meta(repository_id, name, description, visibility, language)
                        VALUES (?, 'Tags', ?, ?, 'English')""")
                .single(call().bind(repositoryId).bind(description).bind(visibility))
                .insert();
    }

    private static boolean inserts(String statement) {
        return query(statement).single().insert().changed();
    }

    private static long count(String statement, long id) {
        return query(statement)
                .single(call().bind(id))
                .map(row -> row.getLong("count"))
                .first()
                .orElseThrow();
    }

    @Test
    void theUpdaterLeavesRepositoriesOnKrileOut() {
        int git = insertRepository("tags");
        int krile = insertKrileRepository("krile", "docs");
        checkedLongAgo(git);
        checkedLongAgo(krile);

        List<String> due = data().repositories().leastUpdated(5, 10, true);

        assertEquals(List.of("https://github.com/krile/tags.git"), due);
    }

    @Test
    void onlyAPublicAndCompleteRepositoryIsListed() {
        int listed = insertRepository("listed");
        int unlisted = insertRepository("unlisted");
        int empty = insertRepository("empty");
        meta(listed, "PUBLIC", "About tags");
        meta(unlisted, "UNLISTED", "About tags");
        meta(empty, "PUBLIC", "");

        RepositoryMeta meta =
                data().repositories().byId(listed).orElseThrow().meta().get();
        assertEquals(Visibility.PUBLIC, meta.visibility());
        assertTrue(meta.visible());
        RepositoryMeta hidden =
                data().repositories().byId(unlisted).orElseThrow().meta().get();
        assertEquals(Visibility.UNLISTED, hidden.visibility());
        assertFalse(hidden.visible());
        assertFalse(data().repositories().byId(empty).orElseThrow().meta().get().visible());
    }

    private static boolean insertsRepository(String platform, String namespace, String source, String path) {
        return query("""
                        INSERT INTO repository(url, platform, name, repo, path, source)
                        VALUES ('https://krile.example/' || ? || '/' || ?, ?, ?, 'docs', ?, ?)""")
                .single(call().bind(platform)
                        .bind(namespace)
                        .bind(platform)
                        .bind(namespace)
                        .bind(path)
                        .bind(source))
                .insert()
                .changed();
    }

    @Test
    void aRepositoryOnKrileNeedsTheKrilePlatformAValidNamespaceAndNoPath() {
        assertTrue(insertsRepository("krile", "abc", "KRILE", null), "valid");
        assertTrue(insertsRepository("krile", "a-b-c-0123456789-0123456789-0123", "KRILE", null), "32 characters");
        assertFalse(insertsRepository("krile", "ab", "KRILE", null), "too short");
        assertFalse(insertsRepository("krile", "a-b-c-0123456789-0123456789-01234", "KRILE", null), "33 characters");
        assertFalse(insertsRepository("krile", "Krile", "KRILE", null), "uppercase");
        assertFalse(insertsRepository("krile", "nopath", "KRILE", "sub"), "path");
        assertFalse(insertsRepository("github", "gitsource", "KRILE", null), "krile source on a git platform");
        assertFalse(insertsRepository("krile", "gitplatform", "GIT", null), "git source on the krile platform");
        assertTrue(insertsRepository("github", "Any_Name", "GIT", null), "git keeps its names");
    }

    @Test
    void anAuthorIsADiscordUserOrHasAMail() {
        assertTrue(inserts("INSERT INTO author(name, user_id) VALUES ('Nora', 42)"), "user");
        assertTrue(inserts("INSERT INTO author(name, mail) VALUES ('Nora', 'nora@example.com')"), "mail");
        assertFalse(inserts("INSERT INTO author(name) VALUES ('Nobody')"), "neither");
        assertFalse(inserts("INSERT INTO author(name, user_id) VALUES ('Nora again', 42)"), "same user twice");

        assertEquals(1, count("SELECT count(*) AS count FROM author WHERE user_id = ? AND mail IS NULL", 42L));
    }

    @Test
    void aRepositoryOnKrileLinksItsWebPage() {
        int id = insertKrileRepository("krile", "docs");
        meta(id, "PUBLIC", "About tags");
        Repository repository = data().repositories().byId(id).orElseThrow();
        tags(repository, TagFixture.of("set up", "set up"));
        String page = "https://krile.example/repositories/krile/krile/docs";

        assertEquals(page, repository.link());
        assertEquals(
                page + "/tags/set%20up",
                repository.tags().byTagId("set up").orElseThrow().link());
        assertEquals(page, repository.infoEmbed((key, entries) -> key).getUrl());
    }

    @Test
    void aRevisionOutlivesItsTagButNotItsRepository() {
        int id = insertKrileRepository("krile", "docs");
        Repository repository = data().repositories().byId(id).orElseThrow();
        tags(repository, TagFixture.of("install", "install"));
        int tagId = repository.tags().byTagId("install").orElseThrow().id();
        query("""
                        INSERT INTO tag_revision(tag_id, repository_id, tag_key, revision, snapshot, author_id)
                        VALUES (?, ?, 'install', 1, '{}'::JSONB, 42)""").single(call().bind(tagId).bind(id)).insert();

        query("DELETE FROM tag WHERE id = ?").single(call().bind(tagId)).delete();
        assertEquals(
                1, count("SELECT count(*) AS count FROM tag_revision WHERE repository_id = ? AND tag_id IS NULL", id));

        query("DELETE FROM repository WHERE id = ?").single(call().bind(id)).delete();
        assertEquals(0, count("SELECT count(*) AS count FROM tag_revision WHERE repository_id = ?", id));
    }
}
