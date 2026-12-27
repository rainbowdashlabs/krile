/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.dao.tagguild;

import de.chojo.krile.data.DatabaseTest;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.data.dao.TagGuild;
import net.dv8tion.jda.api.entities.Guild;
import org.junit.jupiter.api.Test;

import java.util.List;

import static de.chojo.krile.data.BrowseFixtures.TagFixture;
import static de.chojo.krile.data.BrowseFixtures.listed;
import static de.chojo.krile.data.BrowseFixtures.tags;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TagLookupTest extends DatabaseTest {
    private static final long GUILD = 10L;

    @Test
    void aNameHeldTwiceServesTheTagOfTheHigherRepository() {
        Repository docs = listed("docs", "Docs", "English");
        Repository faq = listed("faq", "FAQ", "English");
        tags(docs, TagFixture.of("install", "install"));
        tags(faq, TagFixture.of("install", "install"));
        Guild guild = mock(Guild.class);
        when(guild.getIdLong()).thenReturn(GUILD);
        TagGuild tagGuild = data().guilds().guild(guild);
        tagGuild.repositories().add(docs);
        tagGuild.repositories().add(faq);

        assertEquals(
                docs.id(),
                tagGuild.tags().getByName("install").orElseThrow().repository().id());

        data().manage().order(GUILD, List.of(faq.id(), docs.id()));

        assertEquals(
                faq.id(),
                tagGuild.tags().getByName("install").orElseThrow().repository().id());
    }
}
