/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data;

import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.data.dao.repository.Visibility;
import de.chojo.krile.data.dao.repository.tags.tag.meta.CardMeta;
import de.chojo.krile.data.dao.repository.tags.tag.meta.TagType;
import de.chojo.krile.tagimport.exception.ImportException;
import de.chojo.krile.tagimport.exception.ParsingException;
import de.chojo.krile.tagimport.repo.RawRepository;
import de.chojo.krile.tagimport.tag.RawTag;
import de.chojo.krile.tagimport.tag.entities.FileEvent;
import de.chojo.krile.tagimport.tag.entities.FileMeta;
import de.chojo.krile.tagimport.tag.entities.RawAuthor;
import de.chojo.krile.tagimport.tag.entities.RawTagMeta;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;

import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Builds repositories with metadata, categories and tags the way an import stores them, for tests of browsing.
 */
public final class BrowseFixtures {
    private static final RawAuthor AUTHOR = new RawAuthor("Krile", "krile@example.com");
    private static final Instant WHEN = Instant.parse("2026-12-01T10:00:00Z");

    private BrowseFixtures() {}

    /**
     * Stores a repository that searches list: it has a description and a language and is marked public.
     *
     * @param repo       name of the repository on the platform
     * @param name       display name
     * @param language   language
     * @param categories names of its categories
     * @return the repository
     */
    public static Repository listed(String repo, String name, String language, String... categories) {
        return repository(repo, name, Visibility.PUBLIC, language, categories);
    }

    /**
     * Stores a repository that searches leave out, because it is not marked public.
     *
     * @param repo name of the repository on the platform
     * @return the repository
     */
    public static Repository unlisted(String repo) {
        return repository(repo, repo, Visibility.UNLISTED, "English");
    }

    /**
     * Stores a repository whose page only its owners see.
     *
     * @param repo name of the repository on the platform
     * @return the repository
     */
    public static Repository hidden(String repo) {
        return repository(repo, repo, Visibility.PRIVATE, "English");
    }

    /**
     * Lists a user as owner of a repository.
     *
     * @param repository the repository
     * @param userId     id of the user
     */
    public static void own(Repository repository, long userId) {
        query("INSERT INTO repository_owner(repository_id, user_id) VALUES (?, ?)")
                .single(call().bind(repository.id()).bind(userId))
                .insert();
    }

    /**
     * Links a repository to a guild with the default priority.
     *
     * @param repository the repository
     * @param guildId    id of the guild
     */
    public static void use(Repository repository, long guildId) {
        query("INSERT INTO guild_repository(guild_id, repository_id) VALUES (?, ?)")
                .single(call().bind(guildId).bind(repository.id()))
                .insert();
    }

    /**
     * Stores the tags of a repository, each with one line of text.
     *
     * @param repository the repository
     * @param tags       the tags
     */
    public static void tags(Repository repository, TagFixture... tags) {
        tags(repository, CardMeta.PLAIN, tags);
    }

    /**
     * Stores the tags of a repository, each with one line of text and the same look.
     *
     * @param repository the repository
     * @param look       how every tag looks
     * @param tags       the tags
     */
    public static void tags(Repository repository, CardMeta look, TagFixture... tags) {
        List<RawTag> raw = Arrays.stream(tags)
                .map(tag -> new RawTag(
                        new RawTagMeta(
                                tag.id(),
                                tag.name(),
                                tag.aliases(),
                                tag.categories(),
                                null,
                                TagType.TEXT,
                                true,
                                List.of(),
                                look),
                        new FileMeta(
                                tag.id() + ".md",
                                List.of(AUTHOR),
                                new FileEvent(WHEN, AUTHOR),
                                new FileEvent(WHEN, AUTHOR)),
                        tag.text()))
                .toList();
        RawRepository imported = mock(RawRepository.class);
        try {
            when(imported.tags()).thenReturn(raw);
            repository.tags().update(imported);
        } catch (ImportException | ParsingException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Records views of a tag in a guild.
     *
     * @param tagId id of the tag
     * @param guild the guild
     * @param views the views
     */
    public static void views(int tagId, long guild, int views) {
        query("INSERT INTO tag_stat(guild_id, tag_id, views) VALUES (?, ?, ?)")
                .single(call().bind(guild).bind(tagId).bind(views))
                .insert();
    }

    private static Repository repository(
            String repo, String name, Visibility visibility, String language, String... categories) {
        int id = DatabaseTest.insertRepository(repo);
        query("""
                        INSERT INTO repository_meta(repository_id, name, description, visibility, language)
                        VALUES (?, ?, 'Tags about ' || ?, ?, ?)""")
                .single(call().bind(id)
                        .bind(name)
                        .bind(name)
                        .bind(visibility.name())
                        .bind(language))
                .insert();
        query("""
                        INSERT INTO repository_data(repository_id, updated, checked, commit, branch)
                        VALUES (?, ?::TIMESTAMP, ?::TIMESTAMP, '0123456789abcdef', 'main')""")
                .single(call().bind(id).bind(WHEN.toString()).bind(WHEN.toString()))
                .insert();
        Repository repository = DatabaseTest.data().repositories().byId(id).orElseThrow();
        for (String category : categories) {
            repository
                    .meta()
                    .categories()
                    .assignCategory(DatabaseTest.data()
                            .categories()
                            .getOrCreate(category)
                            .orElseThrow());
        }
        return repository;
    }

    /**
     * A tag to store.
     *
     * @param id         id within the repository
     * @param name       name
     * @param text       text
     * @param aliases    aliases
     * @param categories names of the categories
     */
    public record TagFixture(String id, String name, String text, List<String> aliases, List<String> categories) {
        /**
         * A tag without aliases and categories.
         *
         * @param id   id within the repository
         * @param name name
         * @return the tag
         */
        public static TagFixture of(String id, String name) {
            return new TagFixture(id, name, "About " + name, List.of(), List.of());
        }
    }
}
