/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.access;

import de.chojo.krile.data.DatabaseTest;
import de.chojo.krile.data.access.OwnerData.OwnedRepositoryEntry;
import de.chojo.krile.data.dao.Repository;
import org.junit.jupiter.api.Test;

import java.util.List;

import static de.chojo.krile.data.BrowseFixtures.listed;
import static de.chojo.krile.data.BrowseFixtures.own;
import static de.chojo.krile.data.BrowseFixtures.use;
import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OwnerDataTest extends DatabaseTest {
    private static final long OWNER = 42L;
    private static final long GUILD = 10L;

    @Test
    void listsOnlyTheUsersRepositoriesWithAFailingOneFirst() {
        Repository docs = listed("docs", "Docs", "English");
        Repository faq = listed("faq", "FAQ", "English");
        Repository foreign = listed("foreign", "Foreign", "English");
        own(docs, OWNER);
        own(faq, OWNER);
        own(foreign, 7L);
        query("UPDATE repository_data SET status = 'krile.yml is invalid' WHERE repository_id = ?")
                .single(call().bind(faq.id()))
                .update();

        List<OwnedRepositoryEntry> owned = data().owners().owned(OWNER);

        assertEquals(
                List.of("github:krile/faq", "github:krile/docs"),
                owned.stream().map(OwnedRepositoryEntry::identifier).toList());
        assertEquals("krile.yml is invalid", owned.get(0).status());
        assertNull(owned.get(1).status());
        assertEquals("main", owned.get(1).branch());
        assertEquals("0123456789abcdef", owned.get(1).commit());
    }

    @Test
    void countsTheGuildsAndShowsTheReportGuildAndToken() {
        Repository docs = listed("docs", "Docs", "English");
        own(docs, OWNER);
        use(docs, GUILD);
        use(docs, 11L);
        query("UPDATE repository_meta SET guild_id = ? WHERE repository_id = ?")
                .single(call().bind(GUILD).bind(docs.id()))
                .update();
        query("INSERT INTO guild_settings(guild_id, report_channel) VALUES (?, 99)")
                .single(call().bind(GUILD))
                .insert();

        OwnedRepositoryEntry entry = data().owners().owned(OWNER).getFirst();
        assertEquals(2, entry.guilds());
        assertEquals(GUILD, entry.guildId());
        assertEquals(99L, entry.reportChannel());
        assertFalse(entry.token());

        docs.token().create();
        assertTrue(data().owners().owned(OWNER).getFirst().token());
    }
}
