/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.access;

import de.chojo.krile.data.DatabaseTest;
import de.chojo.krile.data.access.BrowseData.Page;
import de.chojo.krile.data.access.BrowseData.RepositorySearch;
import de.chojo.krile.data.access.BrowseData.RepositorySummary;
import de.chojo.krile.data.access.BrowseData.Suggestion;
import de.chojo.krile.data.access.BrowseData.TagSearch;
import de.chojo.krile.data.access.BrowseData.TagSummary;
import de.chojo.krile.data.dao.Repository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static de.chojo.krile.data.BrowseFixtures.TagFixture;
import static de.chojo.krile.data.BrowseFixtures.listed;
import static de.chojo.krile.data.BrowseFixtures.tags;
import static de.chojo.krile.data.BrowseFixtures.unlisted;
import static de.chojo.krile.data.BrowseFixtures.views;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BrowseDataTest extends DatabaseTest {
    private static final RepositorySearch ANY_REPOSITORY = new RepositorySearch(null, null, null, null, null);
    private static final TagSearch ANY_TAG = new TagSearch(null, null, null);

    private static BrowseData browse() {
        return data().browse();
    }

    private static int tagId(Repository repository, String tagId) {
        return repository.tags().byTagId(tagId).orElseThrow().id();
    }

    private static List<String> identifiers(List<RepositorySummary> repositories) {
        return repositories.stream().map(RepositorySummary::identifier).toList();
    }

    private static List<String> names(Page<TagSummary> tags) {
        return tags.entries().stream().map(TagSummary::tag).toList();
    }

    @Test
    void searchesListOnlyPublicRepositories() {
        listed("docs", "Docs", "English");
        unlisted("secret");

        assertEquals(
                List.of("github:krile/docs"),
                identifiers(browse().repositories(ANY_REPOSITORY, 0, 20).entries()));
        assertEquals(List.of("github:krile/docs"), identifiers(browse().popular(5)));
        assertEquals(List.of("github:krile/docs"), identifiers(browse().random(5)));
    }

    @Test
    void aRepositoryListsItsNumbersAndCategories() {
        Repository repository = listed("docs", "Docs", "English", "Minecraft", "Discord");
        tags(repository, TagFixture.of("install", "Install"), TagFixture.of("setup", "Setup"));
        views(tagId(repository, "install"), 1L, 3);
        views(tagId(repository, "install"), 2L, 4);

        RepositorySummary summary = browse().repository(repository.id()).orElseThrow();

        assertEquals("Docs", summary.name());
        assertEquals("Tags about Docs", summary.description());
        assertEquals("English", summary.language());
        assertEquals(List.of("discord", "minecraft"), summary.categories());
        assertEquals(2, summary.tags());
        assertEquals(7, summary.views());
        assertEquals(Instant.parse("2026-12-01T10:00:00Z"), summary.updated());
    }

    @Test
    void repositoriesAreFilteredAndSortedByViews() {
        Repository quiet = listed("quiet", "Quiet", "English", "Minecraft");
        Repository busy = listed("busy", "Busy", "English", "Minecraft");
        listed("german", "Deutsch", "German", "Minecraft");
        listed("other", "Other", "English", "Discord");
        tags(quiet, TagFixture.of("a", "A"));
        tags(busy, TagFixture.of("b", "B"));
        views(tagId(busy, "b"), 1L, 10);
        int minecraft = data().categories().get("Minecraft").orElseThrow().id();

        Page<RepositorySummary> found =
                browse().repositories(new RepositorySearch(minecraft, null, "english", null, null), 0, 20);

        assertEquals(List.of("github:krile/busy", "github:krile/quiet"), identifiers(found.entries()));
        assertEquals(2, found.total());
        assertEquals(
                List.of("github:krile/german"),
                identifiers(browse().repositories(new RepositorySearch(null, "deut", null, null, null), 0, 20)
                        .entries()));
        assertEquals(
                4,
                browse().repositories(new RepositorySearch(null, null, null, "github", "KRILE"), 0, 20)
                        .total());
    }

    @Test
    void searchesArePaged() {
        for (int i = 0; i < 5; i++) listed("repo" + i, "Repo " + i, "English");

        Page<RepositorySummary> second = browse().repositories(ANY_REPOSITORY, 1, 2);

        assertEquals(2, second.entries().size());
        assertEquals(1, second.page());
        assertEquals(2, second.size());
        assertEquals(5, second.total());
        assertEquals(1, browse().repositories(ANY_REPOSITORY, 2, 2).entries().size());
        assertEquals(
                BrowseData.MAX_PAGE_SIZE,
                browse().repositories(ANY_REPOSITORY, 0, 500).size());
    }

    @Test
    void searchTextIsMatchedLiterally() {
        listed("percent", "100% Tags", "English");
        listed("plain", "Plain", "English");

        assertEquals(
                List.of("github:krile/percent"),
                identifiers(browse().repositories(new RepositorySearch(null, "0%", null, null, null), 0, 20)
                        .entries()));
        assertEquals(
                0,
                browse().repositories(new RepositorySearch(null, "_lain", null, null, null), 0, 20)
                        .total());
    }

    @Test
    void tagSearchesListOnlyTagsOfPublicRepositories() {
        Repository docs = listed("docs", "Docs", "English");
        Repository secret = unlisted("secret");
        tags(docs, TagFixture.of("install", "Install"));
        tags(secret, TagFixture.of("hidden", "Install hidden"));

        Page<TagSummary> found = browse().tags(new TagSearch(null, "install", null), 0, 20);

        assertEquals(List.of("Install"), names(found));
        TagSummary install = found.entries().getFirst();
        assertEquals(docs.id(), install.repositoryId());
        assertEquals("github:krile/docs", install.identifier());
        assertEquals("Docs", install.repositoryName());
    }

    @Test
    void tagsAreFoundByAliasAndCategoryAndSortedByViews() {
        Repository docs = listed("docs", "Docs", "English");
        tags(
                docs,
                new TagFixture("install", "Install", "How to install", List.of("setup"), List.of("Guide")),
                new TagFixture("update", "Update", "How to update", List.of(), List.of("Guide")),
                TagFixture.of("faq", "FAQ"));
        views(tagId(docs, "update"), 1L, 5);
        int guide = data().categories().get("Guide").orElseThrow().id();

        assertEquals(List.of("Install"), names(browse().tags(new TagSearch(null, "setup", null), 0, 20)));
        assertEquals(List.of("Update", "Install"), names(browse().tags(new TagSearch(guide, null, null), 0, 20)));
        assertEquals(3, browse().tags(ANY_TAG, 0, 20).total());
        TagSummary install = browse().tags(new TagSearch(null, "setup", null), 0, 20)
                .entries()
                .getFirst();
        assertEquals(List.of("setup"), install.aliases());
        assertEquals(List.of("guide"), install.categories());
    }

    @Test
    void theTagsOfAnyRepositoryAreListedByName() {
        Repository secret = unlisted("secret");
        tags(secret, TagFixture.of("b", "beta"), TagFixture.of("a", "Alpha"), TagFixture.of("c", "Gamma"));

        assertEquals(
                List.of("Alpha", "beta", "Gamma"),
                browse().repositoryTags(secret.id(), null).stream()
                        .map(TagSummary::tag)
                        .toList());
        assertEquals(
                List.of("Gamma"),
                browse().repositoryTags(secret.id(), "amm").stream()
                        .map(TagSummary::tag)
                        .toList());
    }

    @Test
    void suggestionsComeFromPublicRepositoriesOnly() {
        Repository docs = listed("docs", "Docs", "English", "Minecraft");
        unlisted("secret")
                .meta()
                .categories()
                .assignCategory(data().categories().getOrCreate("Hidden").orElseThrow());
        tags(docs, new TagFixture("install", "Install", "Text", List.of(), List.of("Guide")));

        assertEquals(List.of("minecraft"), browse().suggestions(Suggestion.REPOSITORY_CATEGORY, ""));
        assertEquals(List.of("guide"), browse().suggestions(Suggestion.TAG_CATEGORY, "gui"));
        assertEquals(List.of("English"), browse().suggestions(Suggestion.LANGUAGE, "eng"));
        assertEquals(List.of("github"), browse().suggestions(Suggestion.PLATFORM, ""));
        assertEquals(List.of("krile"), browse().suggestions(Suggestion.USER, "kri"));
        assertTrue(browse().suggestions(Suggestion.LANGUAGE, "german").isEmpty());
    }

    @Test
    void viewsAreSummedOverGuilds() {
        Repository docs = listed("docs", "Docs", "English");
        tags(docs, TagFixture.of("install", "Install"), TagFixture.of("faq", "FAQ"));
        views(tagId(docs, "install"), 1L, 2);
        views(tagId(docs, "install"), 2L, 3);
        views(tagId(docs, "faq"), 1L, 1);

        assertEquals(5, browse().tagViews(tagId(docs, "install")));
        assertEquals(6, browse().repositoryViews(docs.id()));
        assertEquals(0, browse().tagViews(-1));
    }
}
