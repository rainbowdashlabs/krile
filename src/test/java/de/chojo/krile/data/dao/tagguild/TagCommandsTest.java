/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.dao.tagguild;

import de.chojo.krile.data.DatabaseTest;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.data.dao.TagGuild;
import de.chojo.krile.data.dao.repository.tags.Tag;
import de.chojo.krile.data.dao.repository.tags.tag.meta.TagType;
import de.chojo.krile.tagimport.exception.ImportException;
import de.chojo.krile.tagimport.exception.ParsingException;
import de.chojo.krile.tagimport.repo.RawRepository;
import de.chojo.krile.tagimport.tag.RawTag;
import de.chojo.krile.tagimport.tag.entities.FileEvent;
import de.chojo.krile.tagimport.tag.entities.FileMeta;
import de.chojo.krile.tagimport.tag.entities.RawAuthor;
import de.chojo.krile.tagimport.tag.entities.RawTagMeta;
import net.dv8tion.jda.api.entities.Guild;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TagCommandsTest extends DatabaseTest {
    private static final RawAuthor AUTHOR = new RawAuthor("Krile", "krile@example.com");

    private static TagGuild guild(long id) {
        Guild guild = mock(Guild.class);
        when(guild.getIdLong()).thenReturn(id);
        return data().guilds().guild(guild);
    }

    private static Repository repository(String name, String... tags) throws ImportException, ParsingException {
        Repository repository =
                data().repositories().byId(insertRepository(name)).orElseThrow();
        RawRepository imported = mock(RawRepository.class);
        when(imported.tags())
                .thenReturn(List.of(tags).stream().map(TagCommandsTest::tag).toList());
        repository.tags().update(imported);
        return repository;
    }

    private static RawTag tag(String id) {
        RawTagMeta meta = new RawTagMeta(id, id, List.of(), List.of(), null, TagType.TEXT, true, List.of());
        FileEvent event = new FileEvent(Instant.now(), AUTHOR);
        return new RawTag(meta, new FileMeta(id + ".md", List.of(AUTHOR), event, event), "Text of " + id);
    }

    private static Tag tag(Repository repository, String id) {
        return repository.tags().byTagId(id).orElseThrow();
    }

    @Test
    void addsFindsAndRemovesCommands() throws ImportException, ParsingException {
        Repository repository = repository("commands", "install", "faq");
        TagGuild guild = guild(20L);
        guild.repositories().add(repository);

        assertTrue(guild.commands().add(tag(repository, "install"), "install"));
        assertFalse(guild.commands().add(tag(repository, "faq"), "install"));
        assertTrue(guild.commands().add(tag(repository, "faq"), "help"));

        assertEquals(
                List.of("help", "install"),
                guild.commands().list().stream()
                        .map(TagCommands.GuildTagCommand::name)
                        .toList());
        assertEquals("faq", guild.commands().tag("help").orElseThrow().tag());
        assertTrue(guild.commands().remove("help"));
        assertFalse(guild.commands().remove("help"));
        assertTrue(guild.commands().tag("help").isEmpty());
    }

    @Test
    void keepsCommandsPerGuild() throws ImportException, ParsingException {
        Repository repository = repository("shared", "install");
        TagGuild first = guild(21L);
        TagGuild second = guild(22L);
        first.repositories().add(repository);
        second.repositories().add(repository);

        first.commands().add(tag(repository, "install"), "install");

        assertTrue(second.commands().add(tag(repository, "install"), "install"));
        assertTrue(first.commands().remove("install"));
        assertEquals("install", second.commands().tag("install").orElseThrow().tag());
    }

    @Test
    void dropsCommandsOfRepositoriesTheGuildNoLongerUses() throws ImportException, ParsingException {
        Repository repository = repository("dropped", "install");
        TagGuild guild = guild(23L);
        guild.repositories().add(repository);
        guild.commands().add(tag(repository, "install"), "install");

        guild.repositories().byId(repository.id()).orElseThrow().unsubscribe();

        assertTrue(guild.commands().list().isEmpty());
        assertTrue(guild.commands().tag("install").isEmpty());
    }
}
