/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.access;

import de.chojo.krile.data.DatabaseTest;
import de.chojo.krile.data.access.AdminData.AdminRepositoryEntry;
import de.chojo.krile.data.access.BrowseData.Page;
import de.chojo.krile.data.dao.Repository;
import org.junit.jupiter.api.Test;

import java.util.List;

import static de.chojo.krile.data.BrowseFixtures.TagFixture;
import static de.chojo.krile.data.BrowseFixtures.listed;
import static de.chojo.krile.data.BrowseFixtures.tags;
import static de.chojo.krile.data.BrowseFixtures.unlisted;
import static de.chojo.krile.data.BrowseFixtures.use;
import static de.chojo.krile.data.BrowseFixtures.views;
import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class AdminDataTest extends DatabaseTest {
    private static AdminData admin() {
        return data().admin();
    }

    private static List<String> identifiers(Page<AdminRepositoryEntry> page) {
        return page.entries().stream().map(AdminRepositoryEntry::identifier).toList();
    }

    @Test
    void listsEveryRepositoryFailingFirstThenTheMostUsed() {
        Repository docs = listed("docs", "Docs", "English");
        Repository faq = listed("faq", "FAQ", "English");
        Repository hidden = unlisted("hidden");
        tags(docs, TagFixture.of("install", "install"));
        use(docs, 10L);
        use(docs, 11L);
        use(faq, 10L);
        views(docs.tags().byTagId("install").orElseThrow().id(), 10L, 7);
        query("UPDATE repository_data SET status = 'broken' WHERE repository_id = ?")
                .single(call().bind(hidden.id()))
                .update();

        Page<AdminRepositoryEntry> page = admin().repositories(null, 0, 25);

        assertEquals(List.of("github:krile/hidden", "github:krile/docs", "github:krile/faq"), identifiers(page));
        assertEquals(3, page.total());
        AdminRepositoryEntry first = page.entries().getFirst();
        assertEquals("broken", first.status());
        assertFalse(first.listed());
        AdminRepositoryEntry used = page.entries().get(1);
        assertEquals(2, used.guilds());
        assertEquals(1, used.tags());
        assertEquals(7, used.views());
    }

    @Test
    void searchesByIdentifierOrNameAndPages() {
        listed("docs", "Handbook", "English");
        listed("faq", "FAQ", "English");
        listed("wiki", "Wiki", "English");

        assertEquals(List.of("github:krile/docs"), identifiers(admin().repositories("hand", 0, 25)));
        assertEquals(List.of("github:krile/faq"), identifiers(admin().repositories("krile/faq", 0, 25)));
        assertEquals(0, admin().repositories("d_cs", 0, 25).total());
        assertEquals(0, admin().repositories("d%s", 0, 25).total());

        Page<AdminRepositoryEntry> second = admin().repositories(null, 1, 2);
        assertEquals(1, second.entries().size());
        assertEquals(3, second.total());
    }

    @Test
    void sumsTheViewsOfEveryGuildAndOrdersTiesByThem() {
        Repository docs = listed("docs", "Docs", "English");
        Repository faq = listed("faq", "FAQ", "English");
        tags(docs, TagFixture.of("install", "install"));
        tags(faq, TagFixture.of("help", "help"));
        use(docs, 10L);
        use(faq, 10L);
        views(docs.tags().byTagId("install").orElseThrow().id(), 10L, 2);
        views(faq.tags().byTagId("help").orElseThrow().id(), 10L, 3);
        views(faq.tags().byTagId("help").orElseThrow().id(), 11L, 4);

        Page<AdminRepositoryEntry> page = admin().repositories(null, 0, 25);

        assertEquals(List.of("github:krile/faq", "github:krile/docs"), identifiers(page));
        assertEquals(7, page.entries().getFirst().views());
    }

    @Test
    void countsTheRepositoriesAndTheFailingOnes() {
        Repository docs = listed("docs", "Docs", "English");
        listed("faq", "FAQ", "English");
        query("UPDATE repository_data SET status = 'broken' WHERE repository_id = ?")
                .single(call().bind(docs.id()))
                .update();

        assertEquals(new AdminData.RepositoryTotals(2, 1), admin().totals());
    }
}
