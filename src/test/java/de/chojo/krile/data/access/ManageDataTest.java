/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.access;

import de.chojo.krile.data.DatabaseTest;
import de.chojo.krile.data.access.ManageData.GuildRepositoryEntry;
import de.chojo.krile.data.access.ManageData.GuildTag;
import de.chojo.krile.data.access.ManageData.UsedTag;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.data.dao.TagGuild;
import net.dv8tion.jda.api.entities.Guild;
import org.junit.jupiter.api.Test;

import java.util.List;

import static de.chojo.krile.data.BrowseFixtures.TagFixture;
import static de.chojo.krile.data.BrowseFixtures.listed;
import static de.chojo.krile.data.BrowseFixtures.tags;
import static de.chojo.krile.data.BrowseFixtures.views;
import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ManageDataTest extends DatabaseTest {
    private static final long GUILD = 10L;
    private static final long OTHER_GUILD = 11L;

    private static ManageData manage() {
        return data().manage();
    }

    private static void link(long guild, Repository repository, int priority) {
        query("INSERT INTO guild_repository(guild_id, repository_id, priority) VALUES (?, ?, ?)")
                .single(call().bind(guild).bind(repository.id()).bind(priority))
                .insert();
    }

    private static int tagId(Repository repository, String tagId) {
        return repository.tags().byTagId(tagId).orElseThrow().id();
    }

    private static List<String> identifiers(List<GuildRepositoryEntry> entries) {
        return entries.stream().map(GuildRepositoryEntry::identifier).toList();
    }

    @Test
    void listsTheGuildsRepositoriesByPriorityWithTheirTagCount() {
        Repository docs = listed("docs", "Docs", "English");
        Repository faq = listed("faq", "FAQ", "English");
        Repository foreign = listed("foreign", "Foreign", "English");
        tags(docs, TagFixture.of("install", "install"), TagFixture.of("update", "update"));
        link(GUILD, docs, 1);
        link(GUILD, faq, 2);
        link(OTHER_GUILD, foreign, 1);

        List<GuildRepositoryEntry> entries = manage().repositories(GUILD);

        assertEquals(List.of("github:krile/faq", "github:krile/docs"), identifiers(entries));
        assertEquals(2, entries.get(1).tags());
        assertEquals("Docs", entries.get(1).name());
    }

    @Test
    void ordersTheRepositoriesAsGivenAndRefusesAnotherSet() {
        Repository docs = listed("docs", "Docs", "English");
        Repository faq = listed("faq", "FAQ", "English");
        Repository foreign = listed("foreign", "Foreign", "English");
        link(GUILD, docs, 2);
        link(GUILD, faq, 1);

        assertTrue(manage().order(GUILD, List.of(faq.id(), docs.id())));
        assertEquals(List.of("github:krile/faq", "github:krile/docs"), identifiers(manage().repositories(GUILD)));

        assertFalse(manage().order(GUILD, List.of(docs.id())));
        assertFalse(manage().order(GUILD, List.of(docs.id(), foreign.id())));
        assertFalse(manage().order(GUILD, List.of(docs.id(), docs.id())));
        assertEquals(List.of("github:krile/faq", "github:krile/docs"), identifiers(manage().repositories(GUILD)));
    }

    @Test
    void aNewlyLinkedRepositoryComesLast() {
        Repository docs = listed("docs", "Docs", "English");
        Repository faq = listed("faq", "FAQ", "English");
        Repository news = listed("news", "News", "English");
        Guild guild = mock(Guild.class);
        when(guild.getIdLong()).thenReturn(GUILD);
        TagGuild tagGuild = data().guilds().guild(guild);
        tagGuild.repositories().add(docs);
        tagGuild.repositories().add(faq);
        manage().order(GUILD, List.of(faq.id(), docs.id()));

        tagGuild.repositories().add(news);

        assertEquals(
                List.of("github:krile/faq", "github:krile/docs", "github:krile/news"),
                identifiers(manage().repositories(GUILD)));
    }

    @Test
    void reportsTheViewsOfTagsFromLinkedRepositoriesOnly() {
        Repository docs = listed("docs", "Docs", "English");
        Repository dropped = listed("dropped", "Dropped", "English");
        tags(docs, TagFixture.of("install", "install"), TagFixture.of("update", "update"));
        tags(dropped, TagFixture.of("old", "old"));
        link(GUILD, docs, 1);
        views(tagId(docs, "install"), GUILD, 3);
        views(tagId(docs, "update"), GUILD, 7);
        views(tagId(docs, "update"), OTHER_GUILD, 50);
        views(tagId(dropped, "old"), GUILD, 99);

        List<UsedTag> usage = manage().usage(GUILD, 25);

        assertEquals(
                List.of("update", "install"), usage.stream().map(UsedTag::tag).toList());
        assertEquals(7, usage.getFirst().views());
    }

    @Test
    void marksTheTagTheHigherRepositoryServesAndFindsAliases() {
        Repository docs = listed("docs", "Docs", "English");
        Repository faq = listed("faq", "FAQ", "English");
        tags(docs, new TagFixture("install", "install", "About install", List.of("setup"), List.of()));
        tags(faq, TagFixture.of("install", "install"));
        link(GUILD, docs, 1);
        link(GUILD, faq, 2);

        List<GuildTag> install = manage().tags(GUILD, "inst", 50);
        assertEquals(2, install.size());
        assertTrue(install.getFirst().served());
        assertEquals("github:krile/faq", install.getFirst().identifier());
        assertFalse(install.get(1).served());

        List<GuildTag> setup = manage().tags(GUILD, "SET", 50);
        assertEquals(List.of("setup"), setup.stream().map(GuildTag::name).toList());
        assertEquals("install", setup.getFirst().tag());
        assertTrue(setup.getFirst().served());
    }

    @Test
    void searchesForWildcardsLiterally() {
        Repository docs = listed("docs", "Docs", "English");
        tags(docs, TagFixture.of("install", "install"), TagFixture.of("100", "100%"));
        link(GUILD, docs, 1);

        assertEquals(
                List.of("100%"),
                manage().tags(GUILD, "%", 50).stream().map(GuildTag::name).toList());
        assertEquals(List.of(), manage().tags(GUILD, "_nstall", 50));
        assertEquals(2, manage().tags(GUILD, "  ", 50).size());
    }
}
